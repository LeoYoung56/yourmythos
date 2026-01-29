package io.agentscope.yourmythos.web.controller;

import io.agentscope.yourmythos.dto.PlanResponse;
import io.agentscope.yourmythos.service.PlanningService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.Map;

/**
 * Controller for planning information API (deprecated).
 *
 * <p>This controller is kept for backward compatibility but is being phased out.
 * New novel writing flow integrates planning events into the main SSE stream via
 * {@link io.agentscope.yourmythos.web.novel.NovelWebController}.
 *
 * <p>Planning events are now emitted as {@code PLAN_CHANGE} events in the main novel stream.
 */
@RestController
@RequestMapping("/api/novels")
@Deprecated
public class PlanningController {

    @Autowired
    private PlanningService planningService;

    /**
     * SSE stream for planning state changes for a specific novel.
     */
    @GetMapping(path = "/{novelId}/planning/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<PlanResponse> getPlanningStream(@PathVariable String novelId) {
        return planningService.getPlanningStream(novelId);
    }

    /**
     * Get current planning state for a novel.
     */
    @GetMapping(value = "/{novelId}/planning", produces = MediaType.APPLICATION_JSON_VALUE)
    public PlanResponse getCurrentPlan(@PathVariable String novelId) {
        PlanResponse plan = planningService.getCurrentPlan(novelId);
        return plan != null ? plan : new PlanResponse();
    }

    /**
     * Update plan info (name, description, expectedOutcome).
     */
    @PutMapping(value = "/{novelId}/planning", produces = MediaType.APPLICATION_JSON_VALUE)
    public Mono<String> updatePlanInfo(@PathVariable String novelId, @RequestBody Map<String, String> request) {
        String name = request.get("name");
        String description = request.get("description");
        String expectedOutcome = request.get("expectedOutcome");
        return planningService.updatePlanInfo(novelId, name, description, expectedOutcome);
    }

    /**
     * Revise a subtask at the specified index.
     */
    @PutMapping(value = "/{novelId}/planning/subtasks/{index}", produces = MediaType.APPLICATION_JSON_VALUE)
    public Mono<String> reviseSubtask(@PathVariable String novelId, @PathVariable int index, @RequestBody Map<String, Object> request) {
        String name = (String) request.get("name");
        String description = (String) request.get("description");
        String detailedContent = (String) request.get("detailed_content");
        Object wordCountObj = request.get("expected_word_count");
        Integer expectedWordCount = null;
        if (wordCountObj != null) {
            if (wordCountObj instanceof Number) {
                expectedWordCount = ((Number) wordCountObj).intValue();
            } else if (wordCountObj instanceof String) {
                try {
                    expectedWordCount = Integer.parseInt((String) wordCountObj);
                } catch (NumberFormatException e) {
                    // Ignore invalid number
                }
            }
        }
        return planningService.reviseSubtask(novelId, index, name, description, detailedContent, expectedWordCount);
    }

    /**
     * Execute a single subtask at the specified index.
     */
    @PostMapping(value = "/{novelId}/planning/subtasks/{index}/execute", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<String> executeSubtask(@PathVariable String novelId, @PathVariable int index, @RequestBody Map<String, Object> request) {
        String sessionId = (String) request.get("sessionId");
        return planningService.executeSubtask(novelId, index, sessionId);
    }
}
