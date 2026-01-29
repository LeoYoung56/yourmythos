package io.agentscope.yourmythos.dto;

import io.agentscope.core.plan.model.SubTask;

/**
 * DTO for subtask response.
 * 
 * <p>Field mapping:
 * <ul>
 *   <li>name (内容概括) - Task name/summary</li>
 *   <li>description (内容预期) - What reader should get from this subtask</li>
 *   <li>detailedContent (具体内容) - Specific execution guidance with names, ages, world settings, plot</li>
 *   <li>expectedWordCount (预期字数) - Expected word count</li>
 *   <li>expectedOutcome - Legacy field for backward compatibility</li>
 * </ul>
 */
public class SubTaskResponse {

    private int index;
    /** 内容概括 - Task name/summary. */
    private String name;
    /** 内容预期 - What reader should get from this subtask. */
    private String description;
    /** 具体内容 - Specific execution guidance with names, ages, world settings, plot. */
    private String detailedContent;
    /** 预期字数 - Expected word count. */
    private Integer expectedWordCount;
    /** Legacy field for backward compatibility. */
    private String expectedOutcome;
    private String state;
    private String outcome;
    private String createdAt;

    public SubTaskResponse() {}

    public static SubTaskResponse fromSubTask(SubTask subtask, int index) {
        SubTaskResponse response = new SubTaskResponse();
        response.setIndex(index);
        response.setName(subtask.getName());
        response.setDescription(subtask.getDescription());
        response.setDetailedContent(subtask.getDetailedContent());
        response.setExpectedWordCount(subtask.getExpectedWordCount());
        response.setExpectedOutcome(subtask.getExpectedOutcome());
        response.setState(subtask.getState().getValue());
        response.setOutcome(subtask.getOutcome());
        response.setCreatedAt(subtask.getCreatedAt());
        return response;
    }

    public int getIndex() {
        return index;
    }

    public void setIndex(int index) {
        this.index = index;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getDetailedContent() {
        return detailedContent;
    }

    public void setDetailedContent(String detailedContent) {
        this.detailedContent = detailedContent;
    }

    public Integer getExpectedWordCount() {
        return expectedWordCount;
    }

    public void setExpectedWordCount(Integer expectedWordCount) {
        this.expectedWordCount = expectedWordCount;
    }

    public String getExpectedOutcome() {
        return expectedOutcome;
    }

    public void setExpectedOutcome(String expectedOutcome) {
        this.expectedOutcome = expectedOutcome;
    }

    public String getState() {
        return state;
    }

    public void setState(String state) {
        this.state = state;
    }

    public String getOutcome() {
        return outcome;
    }

    public void setOutcome(String outcome) {
        this.outcome = outcome;
    }

    public String getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(String createdAt) {
        this.createdAt = createdAt;
    }
}
