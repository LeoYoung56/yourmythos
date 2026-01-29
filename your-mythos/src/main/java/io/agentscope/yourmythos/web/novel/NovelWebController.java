package io.agentscope.yourmythos.web.novel;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.agentscope.yourmythos.agent.ExtractionAgent;
import io.agentscope.yourmythos.agent.IdeationAgent;
import io.agentscope.yourmythos.agent.SummaryAgent;
import io.agentscope.yourmythos.agent.WritingAgent;
import io.agentscope.yourmythos.context.NovelContextStore;
import java.util.List;
import java.util.Map;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import io.agentscope.yourmythos.context.NovelContext;
import io.agentscope.yourmythos.service.ChapterService;
import io.agentscope.yourmythos.service.CharacterService;
import io.agentscope.yourmythos.service.LocationService;
import io.agentscope.yourmythos.service.PlanningService;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

/**
 * Novel web endpoints aligned with werewolf-hitl:
 *
 * <ul>
 *   <li>POST /api/novel/start -> SSE stream</li>
 *   <li>POST /api/novel/input -> submit human input</li>
 *   <li>GET  /api/novel/replay -> event history (optional)</li>
 * </ul>
 */
@RestController
@RequestMapping("/api/novel")
@CrossOrigin(origins = "*")
public class NovelWebController {

    private final NovelContextStore contextStore;
    private final ObjectMapper objectMapper;
    private final IdeationAgent ideationAgent;
    private final WritingAgent writingAgent;
    private final ExtractionAgent extractionAgent;
    private final SummaryAgent summaryAgent;
    private final ChapterService chapterService;
    private final CharacterService characterService;
    private final LocationService locationService;
    private final PlanningService planningService;

    /** Stores the emitter of the last run for replay functionality. */
    private volatile NovelEventEmitter lastEmitter;

    /** Stores the current input handler for the running flow. */
    private volatile WebUserInput currentUserInput;

    /** Stores the current game instance for manual subtask execution. */
    private volatile NovelWritingGame currentGame;

    public NovelWebController(
            NovelContextStore contextStore,
            ObjectMapper objectMapper,
            IdeationAgent ideationAgent,
            WritingAgent writingAgent,
            ExtractionAgent extractionAgent,
            SummaryAgent summaryAgent,
            ChapterService chapterService,
            CharacterService characterService,
            LocationService locationService,
            PlanningService planningService) {
        this.contextStore = contextStore;
        this.objectMapper = objectMapper;
        this.ideationAgent = ideationAgent;
        this.writingAgent = writingAgent;
        this.extractionAgent = extractionAgent;
        this.summaryAgent = summaryAgent;
        this.chapterService = chapterService;
        this.planningService = planningService;
        this.characterService = characterService;
        this.locationService = locationService;
    }

    /**
     * Start a new novel writing flow (explicit start).
     * Only starts the game when explicitly called via POST /start.
     */
    @PostMapping(value = "/start", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<ServerSentEvent<NovelEvent>> start(
            @RequestParam(name = "novelId", defaultValue = "default") String novelId) {
        return startInternal(novelId, true);
    }

    /**
     * EventSource-friendly endpoint (GET).
     *
     * <p>By default, this endpoint does NOT start a new game. It only connects to existing stream.
     * To start a new game, use POST /start or GET /stream?start=true.
     */
    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<ServerSentEvent<NovelEvent>> stream(
            @RequestParam(name = "novelId", defaultValue = "default") String novelId,
            @RequestParam(name = "start", defaultValue = "false") boolean start) {
        // Only start new game if explicitly requested
        if (start) {
            return startInternal(novelId, true);
        }
        // Otherwise, connect to existing stream if available
        if (lastEmitter != null) {
            return lastEmitter.getStream()
                    .map(
                            event ->
                                    ServerSentEvent.<NovelEvent>builder()
                                            .event(event.getType().name().toLowerCase())
                                            .data(event)
                                            .build());
        }
        // Return empty stream if no game is running
        return Flux.empty();
    }

    private Flux<ServerSentEvent<NovelEvent>> startInternal(String novelId, boolean startGame) {
        NovelEventEmitter emitter = new NovelEventEmitter();
        WebUserInput userInput = new WebUserInput(emitter);
        NovelWritingGame game =
                new NovelWritingGame(
                        emitter,
                        userInput,
                        contextStore,
                        novelId,
                        objectMapper,
                        ideationAgent,
                        writingAgent,
                        extractionAgent,
                        summaryAgent,
                        chapterService,
                        characterService,
                        locationService,
                        planningService);

        this.lastEmitter = emitter;
        this.currentUserInput = userInput;
        this.currentGame = game;

        // Only start the game if explicitly requested
        if (startGame) {
            Mono.fromRunnable(
                            () -> {
                                try {
                                    game.start();
                                } catch (Exception e) {
                                    emitter.emitError("Novel flow error: " + e.getMessage());
                                    e.printStackTrace();
                                } finally {
                                    emitter.complete();
                                }
                            })
                    .subscribeOn(Schedulers.boundedElastic())
                    .subscribe();
        }

        return emitter.getStream()
                .map(
                        event ->
                                ServerSentEvent.<NovelEvent>builder()
                                        .event(event.getType().name().toLowerCase())
                                        .data(event)
                                        .build());
    }

    @PostMapping("/input")
    public ResponseEntity<Map<String, Object>> input(@RequestBody Map<String, String> body) {
        // If no active flow, try to restore from context
        if (currentUserInput == null) {
            String novelId = body.getOrDefault("novelId", "default");
            // Try to restore the flow from context
            try {
                NovelContext ctx = contextStore.loadOrCreate(novelId);
                // If context exists and has data, create a new flow instance
                if (ctx != null && (ctx.getMetadata() != null || ctx.getWorldview() != null)) {
                    // Create a new flow instance without starting the game
                    // This allows receiving input even if the game was previously stopped
                    NovelEventEmitter emitter = new NovelEventEmitter();
                    WebUserInput userInput = new WebUserInput(emitter);
                    NovelWritingGame game =
                            new NovelWritingGame(
                                    emitter,
                                    userInput,
                                    contextStore,
                                    novelId,
                                    objectMapper,
                                    ideationAgent,
                                    writingAgent,
                                    extractionAgent,
                                    summaryAgent,
                                    chapterService,
                                    characterService,
                                    locationService,
                                    planningService);

                    this.lastEmitter = emitter;
                    this.currentUserInput = userInput;
                    this.currentGame = game;
                    
                    // If there's a pending input type in the context, we might need to restart the game
                    // But for now, just create the instance to receive input
                } else {
                    return ResponseEntity.badRequest()
                            .body(Map.of("success", false, "error", "No active novel flow and no context to restore"));
                }
            } catch (Exception e) {
                return ResponseEntity.badRequest()
                        .body(Map.of("success", false, "error", "Failed to restore novel flow: " + e.getMessage()));
            }
        }

        String inputType = body.get("inputType");
        String content = body.get("content");
        if (inputType == null || content == null) {
            return ResponseEntity.badRequest()
                    .body(Map.of("success", false, "error", "Missing inputType or content"));
        }

        // Try to submit input
        boolean accepted = currentUserInput.submitInput(inputType, content);
        if (accepted) {
            return ResponseEntity.ok(Map.of("success", true));
        }
        
        // If input was not accepted (no pending input), the game might not be running
        // In this case, we need to restart the game so it can wait for input
        // However, we can't just restart from the beginning - we need to check if the game
        // was waiting for input when it stopped
        
        // For now, return a helpful error message suggesting the user restart the game
        // The frontend should handle restarting the game if needed
        return ResponseEntity.badRequest()
                .body(Map.of(
                        "success", false, 
                        "error", "No pending input of type: " + inputType + ". The game may need to be restarted. Please refresh the page or restart the game."));
    }

    /**
     * Get full event history (STORAGE visibility, all events).
     * If no active game, try to restore plan from context.
     */
    @GetMapping("/replay")
    public ResponseEntity<List<NovelEvent>> replay(
            @RequestParam(name = "novelId", defaultValue = "default") String novelId) {
        if (lastEmitter != null) {
            return ResponseEntity.ok(lastEmitter.getStorageHistory());
        }
        
        // If no active game, try to restore plan from context
        NovelContext ctx = contextStore.loadOrCreate(novelId);
        @SuppressWarnings("unchecked")
        Map<String, Object> currentPlan = (Map<String, Object>) ctx.getRuntime().get("currentPlan");
        if (currentPlan != null) {
            // Create a temporary event to restore the plan
            NovelEvent planEvent = NovelEvent.planChange(currentPlan);
            return ResponseEntity.ok(List.of(planEvent));
        }
        
        return ResponseEntity.ok(List.of());
    }

    /**
     * Get event history filtered by window type (for frontend refresh).
     *
     * @param windowType The target window: INTERACTION, PLANNING, or CONTENT
     * @return Filtered history for the specified window
     */
    @GetMapping("/replay/{windowType}")
    public ResponseEntity<List<NovelEvent>> replayForWindow(
            @PathVariable String windowType) {
        if (lastEmitter == null) {
            return ResponseEntity.notFound().build();
        }

        try {
            NovelEventVisibility visibility = NovelEventVisibility.valueOf(windowType.toUpperCase());
            if (visibility == NovelEventVisibility.STORAGE) {
                // STORAGE returns full history
                return ResponseEntity.ok(lastEmitter.getStorageHistory());
            }
            return ResponseEntity.ok(lastEmitter.getHistoryForWindow(visibility));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(List.of());
        }
    }

    /**
     * Get window-specific SSE stream (for separate window subscriptions).
     *
     * @param novelId The novel ID
     * @param windowType The target window: INTERACTION, PLANNING, or CONTENT
     * @return SSE stream filtered for the specified window
     */
    @GetMapping(value = "/stream/{windowType}", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<ServerSentEvent<NovelEvent>> streamForWindow(
            @RequestParam(name = "novelId", defaultValue = "default") String novelId,
            @PathVariable String windowType) {
        // For window-specific streams, we need to start the game and filter the stream
        // This is a simplified version - in production, you might want to cache emitters per novelId
        NovelEventEmitter emitter = new NovelEventEmitter();
        WebUserInput userInput = new WebUserInput(emitter);
        NovelWritingGame game =
                new NovelWritingGame(
                        emitter,
                        userInput,
                        contextStore,
                        novelId,
                        objectMapper,
                        ideationAgent,
                        writingAgent,
                        extractionAgent,
                        summaryAgent,
                        chapterService,
                        characterService,
                        locationService,
                        planningService);

        this.lastEmitter = emitter;
        this.currentUserInput = userInput;

        Mono.fromRunnable(
                        () -> {
                            try {
                                game.start();
                            } catch (Exception e) {
                                emitter.emitError("Novel flow error: " + e.getMessage());
                                e.printStackTrace();
                            } finally {
                                emitter.complete();
                            }
                        })
                .subscribeOn(Schedulers.boundedElastic())
                .subscribe();

        try {
            NovelEventVisibility visibility = NovelEventVisibility.valueOf(windowType.toUpperCase());
            Flux<NovelEvent> stream = switch (visibility) {
                case INTERACTION -> emitter.getInteractionStream();
                case PLANNING -> emitter.getPlanningStream();
                case CONTENT -> emitter.getContentStream();
                case STORAGE -> emitter.getStream(); // Full stream for storage
            };

            return stream.map(
                    event ->
                            ServerSentEvent.<NovelEvent>builder()
                                    .event(event.getType().name().toLowerCase())
                                    .data(event)
                                    .build());
        } catch (IllegalArgumentException e) {
            return Flux.error(new IllegalArgumentException("Invalid window type: " + windowType));
        }
    }

    /**
     * Execute a single subtask manually (for manual execution mode).
     *
     * @param novelId The novel ID
     * @param subtaskIndex The index of the subtask to execute
     * @return SSE stream with execution results
     */
    @PostMapping(value = "/subtasks/{subtaskIndex}/execute", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<ServerSentEvent<NovelEvent>> executeSubtask(
            @RequestParam(name = "novelId", defaultValue = "default") String novelId,
            @PathVariable int subtaskIndex) {
        if (currentGame == null) {
            return Flux.error(new IllegalStateException("No active novel flow"));
        }

        NovelEventEmitter emitter = new NovelEventEmitter();
        // Use the same emitter for consistency
        this.lastEmitter = emitter;

        Mono.fromRunnable(
                        () -> {
                            try {
                                currentGame.executeSubtaskManually(subtaskIndex, emitter);
                            } catch (Exception e) {
                                emitter.emitError("Subtask execution error: " + e.getMessage());
                                e.printStackTrace();
                            } finally {
                                emitter.complete();
                            }
                        })
                .subscribeOn(Schedulers.boundedElastic())
                .subscribe();

        return emitter.getStream()
                .map(
                        event ->
                                ServerSentEvent.<NovelEvent>builder()
                                        .event(event.getType().name().toLowerCase())
                                        .data(event)
                                        .build());
    }

    /**
     * Add a subtask at the specified index (for manual insertion).
     *
     * @param novelId The novel ID
     * @param request Request body containing index, name, description, expectedOutcome
     * @return Response with success status
     */
    @PostMapping("/subtasks")
    public ResponseEntity<Map<String, Object>> addSubtask(
            @RequestParam(name = "novelId", defaultValue = "default") String novelId,
            @RequestBody Map<String, Object> request) {
        if (currentGame == null) {
            return ResponseEntity.badRequest()
                    .body(Map.of("success", false, "error", "No active novel flow"));
        }

        try {
            int index = ((Number) request.get("index")).intValue();
            String name = (String) request.get("name");
            String description = (String) request.getOrDefault("description", "");
            String expectedOutcome = (String) request.getOrDefault("expectedOutcome", "");

            if (name == null || name.trim().isEmpty()) {
                return ResponseEntity.badRequest()
                        .body(Map.of("success", false, "error", "Subtask name is required"));
            }

            boolean success = currentGame.addSubtaskManually(index, name, description, expectedOutcome, lastEmitter);
            if (success) {
                return ResponseEntity.ok(Map.of("success", true));
            } else {
                return ResponseEntity.badRequest()
                        .body(Map.of("success", false, "error", "Failed to add subtask"));
            }
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(Map.of("success", false, "error", e.getMessage()));
        }
    }

    /**
     * Delete a subtask at the specified index (for manual deletion).
     *
     * @param novelId The novel ID
     * @param subtaskIndex The index of the subtask to delete
     * @return Response with success status
     */
    @DeleteMapping("/subtasks/{subtaskIndex}")
    public ResponseEntity<Map<String, Object>> deleteSubtask(
            @RequestParam(name = "novelId", defaultValue = "default") String novelId,
            @PathVariable int subtaskIndex) {
        if (currentGame == null) {
            return ResponseEntity.badRequest()
                    .body(Map.of("success", false, "error", "No active novel flow"));
        }

        try {
            boolean success = currentGame.deleteSubtaskManually(subtaskIndex, lastEmitter);
            if (success) {
                return ResponseEntity.ok(Map.of("success", true));
            } else {
                return ResponseEntity.badRequest()
                        .body(Map.of("success", false, "error", "Failed to delete subtask"));
            }
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(Map.of("success", false, "error", e.getMessage()));
        }
    }

    /**
     * Regenerate subtasks based on current plan info (name, description, expectedOutcome).
     *
     * @param novelId The novel ID
     * @return Response with success status
     */
    @PostMapping("/planning/regenerate-subtasks")
    public ResponseEntity<Map<String, Object>> regenerateSubtasks(
            @RequestParam(name = "novelId", defaultValue = "default") String novelId) {
        if (currentGame == null) {
            return ResponseEntity.badRequest()
                    .body(Map.of("success", false, "error", "No active novel flow"));
        }

        try {
            boolean success = currentGame.regenerateSubtasks(lastEmitter);
            if (success) {
                return ResponseEntity.ok(Map.of("success", true));
            } else {
                return ResponseEntity.badRequest()
                        .body(Map.of("success", false, "error", "Failed to regenerate subtasks"));
            }
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(Map.of("success", false, "error", e.getMessage()));
        }
    }
}

