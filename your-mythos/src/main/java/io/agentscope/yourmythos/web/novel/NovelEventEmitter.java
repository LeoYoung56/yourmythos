package io.agentscope.yourmythos.web.novel;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Sinks;

/**
 * Emitter for novel events using Reactor Sinks with visibility control.
 *
 * <p>Pattern aligned with werewolf-hitl:
 * <ul>
 *   <li>Full history stored (STORAGE) for replay</li>
 *   <li>Window-specific streams (INTERACTION, PLANNING, CONTENT)</li>
 *   <li>Console logging for key events</li>
 *   <li>Events filtered by visibility before emitting to frontend</li>
 * </ul>
 */
public class NovelEventEmitter {

    /** Full event history (STORAGE visibility, always included). */
    private final List<NovelEvent> storageHistory;

    /** Unified stream for all events (for backward compatibility). */
    private final Sinks.Many<NovelEvent> unifiedSink;

    /** Window-specific streams. */
    private final Sinks.Many<NovelEvent> interactionSink;
    private final Sinks.Many<NovelEvent> planningSink;
    private final Sinks.Many<NovelEvent> contentSink;

    public NovelEventEmitter() {
        this.storageHistory = new ArrayList<>();
        this.unifiedSink = Sinks.many().multicast().onBackpressureBuffer();
        this.interactionSink = Sinks.many().multicast().onBackpressureBuffer();
        this.planningSink = Sinks.many().multicast().onBackpressureBuffer();
        this.contentSink = Sinks.many().multicast().onBackpressureBuffer();
    }

    /**
     * Emit an event with visibility control (aligned with werewolf-hitl pattern).
     *
     * <p>Always stores in history, logs key events, and emits to window-specific streams
     * based on visibility.
     *
     * @param event the event to emit
     */
    private void emit(NovelEvent event) {
        if (event == null) {
            return;
        }

        // Always store in full history (STORAGE)
        storageHistory.add(event);

        // Log key events to console
        printEventToConsole(event);

        // Emit to unified stream (for backward compatibility)
        unifiedSink.tryEmitNext(event);

        // Emit to window-specific streams based on visibility
        if (event.isVisibleIn(NovelEventVisibility.INTERACTION)) {
            interactionSink.tryEmitNext(event);
        }
        if (event.isVisibleIn(NovelEventVisibility.PLANNING)) {
            planningSink.tryEmitNext(event);
        }
        if (event.isVisibleIn(NovelEventVisibility.CONTENT)) {
            contentSink.tryEmitNext(event);
        }
    }

    /**
     * Print event to console for logging (aligned with werewolf-hitl pattern).
     *
     * @param event the event to print
     */
    private void printEventToConsole(NovelEvent event) {
        var data = event.getData();
        switch (event.getType()) {
            case SYSTEM_MESSAGE ->
                    System.out.println("[系统] " + data.get("message"));
            case PHASE_CHANGE ->
                    System.out.println("\n═══ 阶段切换: " + data.get("phase") + " ═══");
            case CONTENT_DRAFT -> {
                int chapter = (Integer) data.getOrDefault("chapterNumber", 0);
                String title = (String) data.getOrDefault("title", "");
                System.out.println("\n[草稿] 第" + chapter + "章: " + title);
            }
            case CONTENT_CONFIRMED -> {
                int chapter = (Integer) data.getOrDefault("chapterNumber", 0);
                String title = (String) data.getOrDefault("title", "");
                System.out.println("[确认] 第" + chapter + "章: " + title);
            }
            case INPUT_REQUIRED ->
                    System.out.println("[等待输入] " + data.get("prompt"));
            case USER_INPUT_RECEIVED ->
                    System.out.println("[用户输入] " + data.get("inputType") + ": " + data.get("content"));
            case PLAN_CHANGE ->
                    System.out.println("[规划更新] " + (data.get("plan") != null ? "计划已更新" : ""));
            case EXTRACTION_RESULT -> {
                int chars = (Integer) data.getOrDefault("createdCharacters", 0);
                int locs = (Integer) data.getOrDefault("createdLocations", 0);
                System.out.println("[实体提取] 新增人物: " + chars + ", 新增地点: " + locs);
            }
            case SUMMARY ->
                    System.out.println("[总结] " + data.get("summary"));
            case SUGGESTIONS ->
                    System.out.println("[建议] " + data.get("nextPlotSuggestions"));
            case ERROR ->
                    System.err.println("[错误] " + data.get("message"));
        }
    }

    public void emitEvent(NovelEvent event) {
        emit(event);
    }

    public void emitSystemMessage(String message) {
        emit(NovelEvent.systemMessage(message));
    }

    public void emitPhaseChange(String phase) {
        emit(NovelEvent.phaseChange(phase));
    }

    public void emitContentDraft(int chapterNumber, String title, String text) {
        emit(NovelEvent.contentDraft(chapterNumber, title, text));
    }

    public void emitContentConfirmed(int chapterNumber, String title, String text) {
        emit(NovelEvent.contentConfirmed(chapterNumber, title, text));
    }

    public void emitInputRequired(String inputType, String prompt, Object options) {
        emit(NovelEvent.inputRequired(inputType, prompt, options));
    }

    public void emitUserInputReceived(String inputType, String content) {
        emit(NovelEvent.userInputReceived(inputType, content));
    }

    public void emitPlanChange(Object planData) {
        emit(NovelEvent.planChange(planData));
    }

    public void emitExtractionResult(Map<String, Object> result) {
        emit(NovelEvent.extractionResult(result));
    }

    public void emitSummary(String summary) {
        emit(NovelEvent.summary(summary));
    }

    public void emitSuggestions(Object nextPlotSuggestions) {
        emit(NovelEvent.suggestions(nextPlotSuggestions));
    }

    public void emitError(String message) {
        emit(NovelEvent.error(message));
    }

    /**
     * Get unified stream (all events, for backward compatibility).
     */
    public Flux<NovelEvent> getStream() {
        return unifiedSink.asFlux();
    }

    /**
     * Get stream filtered for interaction window.
     */
    public Flux<NovelEvent> getInteractionStream() {
        return interactionSink.asFlux();
    }

    /**
     * Get stream filtered for planning window.
     */
    public Flux<NovelEvent> getPlanningStream() {
        return planningSink.asFlux();
    }

    /**
     * Get stream filtered for content window.
     */
    public Flux<NovelEvent> getContentStream() {
        return contentSink.asFlux();
    }

    /**
     * Get full storage history (all events with STORAGE visibility).
     */
    public List<NovelEvent> getStorageHistory() {
        return Collections.unmodifiableList(storageHistory);
    }

    /**
     * Get history filtered by window type (for replay on frontend refresh).
     *
     * @param windowType The target window (INTERACTION, PLANNING, CONTENT)
     * @return Filtered history for the specified window
     */
    public List<NovelEvent> getHistoryForWindow(NovelEventVisibility windowType) {
        return storageHistory.stream()
                .filter(event -> event.isVisibleIn(windowType))
                .collect(Collectors.toList());
    }

    /**
     * Get full history (backward compatibility).
     */
    public List<NovelEvent> getHistory() {
        return getStorageHistory();
    }

    public void complete() {
        unifiedSink.tryEmitComplete();
        interactionSink.tryEmitComplete();
        planningSink.tryEmitComplete();
        contentSink.tryEmitComplete();
    }
}

