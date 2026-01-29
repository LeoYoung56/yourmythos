package io.agentscope.yourmythos.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * 评审反馈和改进意见
 * 作为长期记忆存储，用于指导后续生成
 */
@Entity
@Table(name = "review_feedbacks")
public class ReviewFeedback {
    
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private String id;
    
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "novel_id", nullable = false)
    private Novel novel;
    
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "chapter_id")
    private Chapter chapter; // 可选，如果是对特定章节的反馈
    
    @Column(name = "feedback_type", nullable = false)
    @Enumerated(EnumType.STRING)
    private FeedbackType feedbackType; // 反馈类型
    
    @Column(name = "category", nullable = false)
    private String category; // 类别：一致性/张力/原创性/八要素/风格等
    
    @Column(name = "issue", columnDefinition = "TEXT")
    private String issue; // 发现的问题
    
    @Column(name = "suggestion", columnDefinition = "TEXT", nullable = false)
    private String suggestion; // 改进建议
    
    @Column(name = "knowledge_guidance", columnDefinition = "TEXT")
    private String knowledgeGuidance; // 知识指导，用于后续生成
    
    @Column(name = "planning_context", columnDefinition = "TEXT")
    private String planningContext; // 规划层信息，用户选择的信息
    
    @Column(name = "status", nullable = false)
    @Enumerated(EnumType.STRING)
    private FeedbackStatus status = FeedbackStatus.ACTIVE; // 状态
    
    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt = LocalDateTime.now();
    
    @Column(nullable = false)
    private LocalDateTime updatedAt = LocalDateTime.now();
    
    @PreUpdate
    public void preUpdate() {
        updatedAt = LocalDateTime.now();
    }
    
    /**
     * 反馈类型
     */
    public enum FeedbackType {
        CHAPTER_REVIEW,        // 章节评审
        GENERAL_IMPROVEMENT,   // 通用改进
        STYLE_GUIDANCE,        // 风格指导
        CONSISTENCY_ISSUE,     // 一致性问题
        QUALITY_IMPROVEMENT    // 质量改进
    }
    
    /**
     * 反馈状态
     */
    public enum FeedbackStatus {
        ACTIVE,    // 活跃（可用于指导生成）
        APPLIED,   // 已应用（已应用到生成中）
        ARCHIVED   // 已归档（不再使用）
    }
    
    // Getters and Setters
    public String getId() {
        return id;
    }
    
    public void setId(String id) {
        this.id = id;
    }
    
    public Novel getNovel() {
        return novel;
    }
    
    public void setNovel(Novel novel) {
        this.novel = novel;
    }
    
    public Chapter getChapter() {
        return chapter;
    }
    
    public void setChapter(Chapter chapter) {
        this.chapter = chapter;
    }
    
    public FeedbackType getFeedbackType() {
        return feedbackType;
    }
    
    public void setFeedbackType(FeedbackType feedbackType) {
        this.feedbackType = feedbackType;
    }
    
    public String getCategory() {
        return category;
    }
    
    public void setCategory(String category) {
        this.category = category;
    }
    
    public String getIssue() {
        return issue;
    }
    
    public void setIssue(String issue) {
        this.issue = issue;
    }
    
    public String getSuggestion() {
        return suggestion;
    }
    
    public void setSuggestion(String suggestion) {
        this.suggestion = suggestion;
    }
    
    public String getKnowledgeGuidance() {
        return knowledgeGuidance;
    }
    
    public void setKnowledgeGuidance(String knowledgeGuidance) {
        this.knowledgeGuidance = knowledgeGuidance;
    }
    
    public String getPlanningContext() {
        return planningContext;
    }
    
    public void setPlanningContext(String planningContext) {
        this.planningContext = planningContext;
    }
    
    public FeedbackStatus getStatus() {
        return status;
    }
    
    public void setStatus(FeedbackStatus status) {
        this.status = status;
    }
    
    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
    
    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
    
    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }
    
    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }
}
