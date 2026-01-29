package io.agentscope.yourmythos.web.novel;

import java.time.Instant;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * A structured SSE event payload with visibility control.
 *
 * <p>Events can target multiple windows (INTERACTION, PLANNING, CONTENT).
 * STORAGE visibility is always included for persistence.
 */
public class NovelEvent {

    private final NovelEventType type;
    private final Map<String, Object> data;
    private final long timestamp;
    private final Set<NovelEventVisibility> visibility;

    public NovelEvent(NovelEventType type, Map<String, Object> data, Set<NovelEventVisibility> visibility) {
        this.type = type;
        this.data = data;
        this.timestamp = Instant.now().toEpochMilli();
        // Always include STORAGE for persistence
        this.visibility = visibility != null 
            ? EnumSet.copyOf(visibility) 
            : EnumSet.of(NovelEventVisibility.STORAGE);
        this.visibility.add(NovelEventVisibility.STORAGE);
    }

    public NovelEvent(NovelEventType type, Map<String, Object> data) {
        this(type, data, EnumSet.of(NovelEventVisibility.STORAGE));
    }

    public NovelEventType getType() {
        return type;
    }

    public Map<String, Object> getData() {
        return data;
    }

    public long getTimestamp() {
        return timestamp;
    }

    public Set<NovelEventVisibility> getVisibility() {
        return visibility;
    }

    public boolean isVisibleIn(NovelEventVisibility target) {
        return visibility.contains(target) || visibility.contains(NovelEventVisibility.STORAGE);
    }

    public static NovelEvent systemMessage(String message) {
        return new NovelEvent(
                NovelEventType.SYSTEM_MESSAGE,
                Map.of("message", message),
                EnumSet.of(NovelEventVisibility.STORAGE, NovelEventVisibility.INTERACTION));
    }

    public static NovelEvent phaseChange(String phase) {
        return new NovelEvent(
                NovelEventType.PHASE_CHANGE,
                Map.of("phase", phase),
                EnumSet.of(NovelEventVisibility.STORAGE, NovelEventVisibility.INTERACTION));
    }

    public static NovelEvent contentDraft(int chapterNumber, String title, String text) {
        Map<String, Object> data = new HashMap<>();
        data.put("chapterNumber", chapterNumber);
        data.put("title", title != null ? title : "");
        data.put("text", text != null ? text : "");
        return new NovelEvent(
                NovelEventType.CONTENT_DRAFT,
                data,
                EnumSet.of(NovelEventVisibility.STORAGE, NovelEventVisibility.CONTENT));
    }

    public static NovelEvent contentConfirmed(int chapterNumber, String title, String text) {
        Map<String, Object> data = new HashMap<>();
        data.put("chapterNumber", chapterNumber);
        data.put("title", title != null ? title : "");
        data.put("text", text != null ? text : "");
        return new NovelEvent(
                NovelEventType.CONTENT_CONFIRMED,
                data,
                EnumSet.of(NovelEventVisibility.STORAGE, NovelEventVisibility.CONTENT));
    }

    public static NovelEvent inputRequired(String inputType, String prompt, Object options) {
        Map<String, Object> data = new HashMap<>();
        data.put("inputType", inputType);
        data.put("prompt", prompt);
        data.put("options", options);
        return new NovelEvent(
                NovelEventType.INPUT_REQUIRED,
                data,
                EnumSet.of(NovelEventVisibility.STORAGE, NovelEventVisibility.INTERACTION));
    }

    public static NovelEvent userInputReceived(String inputType, String content) {
        return new NovelEvent(
                NovelEventType.USER_INPUT_RECEIVED,
                Map.of("inputType", inputType, "content", content),
                EnumSet.of(NovelEventVisibility.STORAGE, NovelEventVisibility.INTERACTION));
    }

    public static NovelEvent planChange(Object planData) {
        Map<String, Object> data = new HashMap<>();
        data.put("plan", planData);
        return new NovelEvent(
                NovelEventType.PLAN_CHANGE,
                data,
                EnumSet.of(NovelEventVisibility.STORAGE, NovelEventVisibility.PLANNING));
    }

    public static NovelEvent extractionResult(Map<String, Object> result) {
        return new NovelEvent(
                NovelEventType.EXTRACTION_RESULT,
                result,
                EnumSet.of(NovelEventVisibility.STORAGE, NovelEventVisibility.INTERACTION));
    }

    public static NovelEvent summary(String summary) {
        return new NovelEvent(
                NovelEventType.SUMMARY,
                Map.of("summary", summary),
                EnumSet.of(NovelEventVisibility.STORAGE, NovelEventVisibility.INTERACTION));
    }

    public static NovelEvent suggestions(Object nextPlotSuggestions) {
        return new NovelEvent(
                NovelEventType.SUGGESTIONS,
                Map.of("nextPlotSuggestions", nextPlotSuggestions),
                EnumSet.of(NovelEventVisibility.STORAGE, NovelEventVisibility.INTERACTION));
    }

    public static NovelEvent error(String message) {
        return new NovelEvent(
                NovelEventType.ERROR,
                Map.of("message", message),
                EnumSet.of(NovelEventVisibility.STORAGE, NovelEventVisibility.INTERACTION));
    }
}

