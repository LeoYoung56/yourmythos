package io.agentscope.yourmythos.web.novel;

/**
 * Defines the visibility/target window of novel events.
 *
 * <p>Controls which events are sent to which frontend windows:
 * <ul>
 *   <li>STORAGE: Full event for persistence (always stored in history)</li>
 *   <li>INTERACTION: Events visible in the interaction/chat window</li>
 *   <li>PLANNING: Events visible in the planning window</li>
 *   <li>CONTENT: Events visible in the novel content window</li>
 * </ul>
 *
 * <p>An event can target multiple windows (e.g., SYSTEM_MESSAGE might be INTERACTION | PLANNING).
 */
public enum NovelEventVisibility {
    /** Full event stored in history (always included). */
    STORAGE,

    /** Event visible in interaction/chat window. */
    INTERACTION,

    /** Event visible in planning window. */
    PLANNING,

    /** Event visible in novel content window. */
    CONTENT;

    /**
     * Check if this visibility includes the given target window.
     *
     * @param target The target window to check
     * @return true if this event should be visible in the target window
     */
    public boolean isVisibleIn(NovelEventVisibility target) {
        return this == target || this == STORAGE;
    }
}
