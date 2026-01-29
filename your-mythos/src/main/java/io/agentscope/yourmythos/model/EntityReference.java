package io.agentscope.yourmythos.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * 实体引用
 * 记录用户输入中提及的实体（人物、地点等）及其关联
 */
@Entity
@Table(name = "entity_references")
public class EntityReference {
    
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private String id;
    
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "plot_choice_id", nullable = false, foreignKey = @ForeignKey(ConstraintMode.NO_CONSTRAINT))
    private PlotChoice plotChoice;
    
    @Column(name = "entity_type", nullable = false)
    @Enumerated(EnumType.STRING)
    private EntityType entityType; // 实体类型
    
    @Column(name = "mentioned_name", nullable = false)
    private String mentionedName; // 用户输入中提及的名称
    
    @Column(name = "matched_entity_id")
    private String matchedEntityId; // 匹配到的实体ID（如果存在）
    
    @Column(name = "matched_entity_type")
    private String matchedEntityType; // 匹配到的实体类型（CHARACTER/LOCATION等）
    
    @Column(name = "confidence")
    private Double confidence; // 匹配置信度（0.0-1.0）
    
    @Column(name = "status")
    @Enumerated(EnumType.STRING)
    private ReferenceStatus status = ReferenceStatus.PENDING; // 状态：待确认/已关联/未匹配
    
    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt = LocalDateTime.now();
    
    @Column(nullable = false)
    private LocalDateTime updatedAt = LocalDateTime.now();
    
    @PreUpdate
    public void preUpdate() {
        updatedAt = LocalDateTime.now();
    }
    
    /**
     * 实体类型
     */
    public enum EntityType {
        CHARACTER,      // 人物
        LOCATION,       // 地点
        ITEM,           // 物品
        ORGANIZATION,   // 组织
        EVENT,          // 事件
        OTHER           // 其他
    }
    
    /**
     * 引用状态
     */
    public enum ReferenceStatus {
        PENDING,    // 待确认
        MATCHED,    // 已匹配到现有实体
        UNMATCHED,  // 未匹配到现有实体
        CREATED     // 已创建新实体
    }
    
    // Getters and Setters
    public String getId() {
        return id;
    }
    
    public void setId(String id) {
        this.id = id;
    }
    
    public PlotChoice getPlotChoice() {
        return plotChoice;
    }
    
    public void setPlotChoice(PlotChoice plotChoice) {
        this.plotChoice = plotChoice;
    }
    
    public EntityType getEntityType() {
        return entityType;
    }
    
    public void setEntityType(EntityType entityType) {
        this.entityType = entityType;
    }
    
    public String getMentionedName() {
        return mentionedName;
    }
    
    public void setMentionedName(String mentionedName) {
        this.mentionedName = mentionedName;
    }
    
    public String getMatchedEntityId() {
        return matchedEntityId;
    }
    
    public void setMatchedEntityId(String matchedEntityId) {
        this.matchedEntityId = matchedEntityId;
    }
    
    public String getMatchedEntityType() {
        return matchedEntityType;
    }
    
    public void setMatchedEntityType(String matchedEntityType) {
        this.matchedEntityType = matchedEntityType;
    }
    
    public Double getConfidence() {
        return confidence;
    }
    
    public void setConfidence(Double confidence) {
        this.confidence = confidence;
    }
    
    public ReferenceStatus getStatus() {
        return status;
    }
    
    public void setStatus(ReferenceStatus status) {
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
