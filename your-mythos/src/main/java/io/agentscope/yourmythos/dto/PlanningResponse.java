package io.agentscope.yourmythos.dto;

import java.util.HashMap;
import java.util.Map;

/**
 * DTO for planning information response.
 * Contains thinking, reasoning, and system information separate from content generation.
 */
public class PlanningResponse {

    private String planningInfo;  // Accumulated planning/thinking information
    private String lastEventType; // Last event type (REASONING, TOOL_RESULT, etc.)
    private Long lastUpdateTime;  // Timestamp of last update
    private Map<String, Object> metadata; // Additional metadata

    public PlanningResponse() {
        this.metadata = new HashMap<>();
    }

    public String getPlanningInfo() {
        return planningInfo;
    }

    public void setPlanningInfo(String planningInfo) {
        this.planningInfo = planningInfo;
    }

    public String getLastEventType() {
        return lastEventType;
    }

    public void setLastEventType(String lastEventType) {
        this.lastEventType = lastEventType;
    }

    public Long getLastUpdateTime() {
        return lastUpdateTime;
    }

    public void setLastUpdateTime(Long lastUpdateTime) {
        this.lastUpdateTime = lastUpdateTime;
    }

    public Map<String, Object> getMetadata() {
        return metadata;
    }

    public void setMetadata(Map<String, Object> metadata) {
        this.metadata = metadata;
    }
}
