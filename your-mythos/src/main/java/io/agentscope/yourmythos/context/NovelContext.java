package io.agentscope.yourmythos.context;

import java.util.HashMap;
import java.util.Map;

/**
 * In-memory novel session state (single-novel for now).
 *
 * <p>Persisted via {@link NovelContextStore} using a memory_plus_db strategy:
 * keep this object in memory during execution, snapshot critical fields to DB for recovery.
 */
public class NovelContext {

    private String novelId;

    /** Engine phase name, e.g. initMetadata/initWorldview/loopIdeation/... */
    private String phase;

    private int currentChapterNumber = 1;

    /** Latest draft (may be unconfirmed). */
    private String draftTitle;
    private String draftText;
    private boolean draftConfirmed;

    /** Simple maps for metadata/worldview; will be expanded to strong models later. */
    private Map<String, Object> metadata = new HashMap<>();
    private Map<String, Object> worldview = new HashMap<>();

    /** Extra engine bookkeeping (input type/options, etc.). */
    private Map<String, Object> runtime = new HashMap<>();

    public String getNovelId() {
        return novelId;
    }

    public void setNovelId(String novelId) {
        this.novelId = novelId;
    }

    public String getPhase() {
        return phase;
    }

    public void setPhase(String phase) {
        this.phase = phase;
    }

    public int getCurrentChapterNumber() {
        return currentChapterNumber;
    }

    public void setCurrentChapterNumber(int currentChapterNumber) {
        this.currentChapterNumber = currentChapterNumber;
    }

    public String getDraftTitle() {
        return draftTitle;
    }

    public void setDraftTitle(String draftTitle) {
        this.draftTitle = draftTitle;
    }

    public String getDraftText() {
        return draftText;
    }

    public void setDraftText(String draftText) {
        this.draftText = draftText;
    }

    public boolean isDraftConfirmed() {
        return draftConfirmed;
    }

    public void setDraftConfirmed(boolean draftConfirmed) {
        this.draftConfirmed = draftConfirmed;
    }

    public Map<String, Object> getMetadata() {
        return metadata;
    }

    public void setMetadata(Map<String, Object> metadata) {
        this.metadata = metadata != null ? metadata : new HashMap<>();
    }

    public Map<String, Object> getWorldview() {
        return worldview;
    }

    public void setWorldview(Map<String, Object> worldview) {
        this.worldview = worldview != null ? worldview : new HashMap<>();
    }

    public Map<String, Object> getRuntime() {
        return runtime;
    }

    public void setRuntime(Map<String, Object> runtime) {
        this.runtime = runtime != null ? runtime : new HashMap<>();
    }
}

