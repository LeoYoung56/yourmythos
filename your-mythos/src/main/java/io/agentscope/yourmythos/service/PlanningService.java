package io.agentscope.yourmythos.service;

import io.agentscope.core.plan.PlanNotebook;
import io.agentscope.yourmythos.dto.PlanResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.publisher.Sinks;

import java.util.concurrent.ConcurrentHashMap;

/**
 * Service for managing planning information during novel generation.
 * Uses PlanNotebook to manage structured planning with plans and subtasks.
 */
@Service
public class PlanningService {

    private static final Logger log = LoggerFactory.getLogger(PlanningService.class);

    // SSE sink for broadcasting planning changes per novel
    private final ConcurrentHashMap<String, Sinks.Many<PlanResponse>> planningSinks = new ConcurrentHashMap<>();

    // Store PlanNotebook instance per novel
    private final ConcurrentHashMap<String, PlanNotebook> planNotebooks = new ConcurrentHashMap<>();
    
    // Store recovered/fallback plan data per novel (used when PlanNotebook is empty)
    private final ConcurrentHashMap<String, PlanResponse> recoveredPlans = new ConcurrentHashMap<>();
    
    @Autowired
    @Lazy
    private GenerationService generationService;

    /**
     * Set PlanNotebook instance for a novel.
     */
    public void setPlanNotebook(String novelId, PlanNotebook planNotebook) {
        planNotebooks.put(novelId, planNotebook);
        log.debug("PlanNotebook set for novel: {}", novelId);
    }

    /**
     * Get PlanNotebook instance for a novel.
     */
    public PlanNotebook getPlanNotebook(String novelId) {
        return planNotebooks.get(novelId);
    }

    /**
     * Set recovered/fallback plan data for a novel (used when recovering from saved state).
     */
    public void setRecoveredPlan(String novelId, PlanResponse planResponse) {
        if (planResponse != null) {
            recoveredPlans.put(novelId, planResponse);
            log.debug("Recovered plan set for novel: {} - {}", novelId, planResponse.getName());
        }
    }

    /**
     * Set recovered plan from a Map (for convenience when recovering from context).
     */
    public void setRecoveredPlanFromMap(String novelId, java.util.Map<String, Object> planData) {
        if (planData != null && !planData.isEmpty()) {
            PlanResponse planResponse = new PlanResponse();
            planResponse.setName((String) planData.get("name"));
            planResponse.setDescription((String) planData.get("description"));
            planResponse.setExpectedOutcome((String) planData.get("expectedOutcome"));
            planResponse.setState((String) planData.get("state"));
            
            // Handle subtasks
            Object subtasksObj = planData.get("subtasks");
            if (subtasksObj instanceof java.util.List<?> subtasksList) {
                java.util.List<io.agentscope.yourmythos.dto.SubTaskResponse> subtaskResponses = new java.util.ArrayList<>();
                for (Object subtaskObj : subtasksList) {
                    if (subtaskObj instanceof java.util.Map<?, ?> subtaskMap) {
                        @SuppressWarnings("unchecked")
                        java.util.Map<String, Object> stMap = (java.util.Map<String, Object>) subtaskMap;
                        io.agentscope.yourmythos.dto.SubTaskResponse str = new io.agentscope.yourmythos.dto.SubTaskResponse();
                        str.setName((String) stMap.get("name"));
                        str.setDescription((String) stMap.get("description"));
                        str.setExpectedOutcome((String) stMap.get("expectedOutcome"));
                        str.setState((String) stMap.get("state"));
                        str.setOutcome((String) stMap.get("outcome"));
                        str.setDetailedContent((String) stMap.get("detailedContent"));
                        Object wordCount = stMap.get("expectedWordCount");
                        if (wordCount instanceof Number) {
                            str.setExpectedWordCount(((Number) wordCount).intValue());
                        }
                        subtaskResponses.add(str);
                    }
                }
                planResponse.setSubtasks(subtaskResponses);
            }
            
            recoveredPlans.put(novelId, planResponse);
            log.debug("Recovered plan set from map for novel: {} - {}", novelId, planResponse.getName());
        }
    }

    /**
     * Get SSE stream for planning changes for a specific novel.
     */
    public Flux<PlanResponse> getPlanningStream(String novelId) {
        Sinks.Many<PlanResponse> sink = planningSinks.computeIfAbsent(
            novelId,
            k -> Sinks.many().multicast().onBackpressureBuffer()
        );

        // Send current planning state immediately, then stream updates
        return Flux.concat(
            Mono.fromCallable(() -> {
                PlanResponse response = getCurrentPlan(novelId);
                return response != null ? response : new PlanResponse();
            }),
            sink.asFlux()
        );
    }

    /**
     * Broadcast planning change to all subscribers for a novel.
     */
    public void broadcastPlanChange(String novelId) {
        PlanResponse response = getCurrentPlan(novelId);
        // Reactor Sink doesn't allow null values, send empty PlanResponse instead
        if (response == null) {
            response = new PlanResponse();
        }
        
        Sinks.Many<PlanResponse> sink = planningSinks.get(novelId);
        if (sink != null) {
            Sinks.EmitResult result = sink.tryEmitNext(response);
            if (result.isFailure()) {
                log.warn("Failed to emit planning change for novel {}: {}", novelId, result);
            } else {
                log.debug("Plan change broadcasted for novel {}: {}", novelId, 
                    response.getName() != null ? response.getName() : "null");
            }
        }
    }

    /**
     * Get current plan state for a novel.
     * First tries PlanNotebook, then falls back to recovered plan data.
     */
    public PlanResponse getCurrentPlan(String novelId) {
        // First, try to get from PlanNotebook
        PlanNotebook planNotebook = planNotebooks.get(novelId);
        if (planNotebook != null) {
            PlanResponse fromNotebook = PlanResponse.fromPlan(planNotebook.getCurrentPlan());
            if (fromNotebook != null && fromNotebook.getName() != null) {
                return fromNotebook;
            }
        }
        
        // Fallback to recovered plan data
        PlanResponse recovered = recoveredPlans.get(novelId);
        if (recovered != null) {
            log.debug("Using recovered plan for novel: {} - {}", novelId, recovered.getName());
            return recovered;
        }
        
        return null;
    }

    /**
     * Update plan info (name, description, expectedOutcome).
     */
    public Mono<String> updatePlanInfo(String novelId, String name, String description, String expectedOutcome) {
        PlanNotebook planNotebook = planNotebooks.get(novelId);
        if (planNotebook == null) {
            return Mono.just("No plan found for novel: " + novelId);
        }
        return planNotebook.updatePlanInfo(name, description, expectedOutcome)
            .doOnSuccess(result -> broadcastPlanChange(novelId))
            .onErrorReturn("Failed to update plan info");
    }

    /**
     * Revise a subtask at the specified index.
     * 
     * @param novelId The novel ID
     * @param index The subtask index
     * @param name The subtask name (内容概括)
     * @param description The content expectation (内容预期)
     * @param detailedContent The detailed content (具体内容)
     * @param expectedWordCount The expected word count (预期字数)
     */
    public Mono<String> reviseSubtask(String novelId, int index, String name, String description, 
                                       String detailedContent, Integer expectedWordCount) {
        PlanNotebook planNotebook = planNotebooks.get(novelId);
        if (planNotebook == null) {
            return Mono.just("No plan found for novel: " + novelId);
        }
        java.util.Map<String, Object> subtaskMap = new java.util.HashMap<>();
        subtaskMap.put("name", name);
        subtaskMap.put("description", description);
        if (detailedContent != null) {
            subtaskMap.put("detailed_content", detailedContent);
        }
        if (expectedWordCount != null) {
            subtaskMap.put("expected_word_count", expectedWordCount);
        }
        return planNotebook.reviseCurrentPlan(index, "revise", subtaskMap)
            .doOnSuccess(result -> broadcastPlanChange(novelId))
            .onErrorReturn("Failed to revise subtask");
    }

    /**
     * Execute a single subtask at the specified index.
     */
    public Flux<String> executeSubtask(String novelId, int index, String sessionId) {
        PlanNotebook planNotebook = planNotebooks.get(novelId);
        if (planNotebook == null) {
            return Flux.just("data: No plan found for novel: " + novelId + "\n\n");
        }
        
        // Get the subtask
        io.agentscope.core.plan.model.Plan currentPlan = planNotebook.getCurrentPlan();
        if (currentPlan == null || currentPlan.getSubtasks() == null || index >= currentPlan.getSubtasks().size()) {
            return Flux.just("data: Invalid subtask index: " + index + "\n\n");
        }
        
        io.agentscope.core.plan.model.SubTask subtask = currentPlan.getSubtasks().get(index);
        
        // Check if previous subtasks are done
        for (int i = 0; i < index; i++) {
            io.agentscope.core.plan.model.SubTask prevSubtask = currentPlan.getSubtasks().get(i);
            io.agentscope.core.plan.model.SubTaskState prevState = prevSubtask.getState();
            if (prevState != io.agentscope.core.plan.model.SubTaskState.DONE && 
                prevState != io.agentscope.core.plan.model.SubTaskState.ABANDONED) {
                return Flux.just("data: Previous subtasks must be completed first\n\n");
            }
        }
        
        // Update subtask state to IN_PROGRESS
        planNotebook.updateSubtaskState(index, "in_progress")
            .doOnSuccess(result -> broadcastPlanChange(novelId))
            .subscribe();
        
        // Build execution message from subtask
        String executionMessage = String.format("执行任务 %d: %s\n%s", 
            index, 
            subtask.getName() != null ? subtask.getName() : "未命名任务",
            subtask.getDescription() != null ? subtask.getDescription() : "");
        
        // Delegate to GenerationService to execute the subtask
        return generationService.streamChatResponse(novelId, sessionId, executionMessage)
            .map(text -> "data: " + text + "\n\n");
    }

    /**
     * Clear planning information for a novel.
     */
    public void clearPlanning(String novelId) {
        planNotebooks.remove(novelId);
        recoveredPlans.remove(novelId);
        Sinks.Many<PlanResponse> sink = planningSinks.remove(novelId);
        if (sink != null) {
            sink.tryEmitComplete();
        }
    }
}
