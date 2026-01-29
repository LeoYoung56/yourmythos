package io.agentscope.yourmythos.web.novel;

/**
 * Event types for the novel writing web interface (SSE).
 *
 * <p>Keep this enum stable: frontend renders by event name.
 */
public enum NovelEventType {
    SYSTEM_MESSAGE,
    PHASE_CHANGE,
    CONTENT_DRAFT,
    CONTENT_CONFIRMED,
    INPUT_REQUIRED,
    USER_INPUT_RECEIVED,
    EXTRACTION_RESULT,
    SUMMARY,
    SUGGESTIONS,
    PLAN_CHANGE, // Planning/ideation plan updates
    ERROR
}

