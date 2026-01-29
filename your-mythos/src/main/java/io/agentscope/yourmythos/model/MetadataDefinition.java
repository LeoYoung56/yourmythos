package io.agentscope.yourmythos.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * 元信息定义
 * 记录元信息的定义过程，支持AI生成和人类输入
 */
@Entity
@Table(name = "metadata_definitions")
public class MetadataDefinition {
    
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private String id;
    
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "novel_id", nullable = false)
    private Novel novel;
    
    @Column(name = "metadata_type", nullable = false)
    @Enumerated(EnumType.STRING)
    private MetadataType metadataType; // 元信息类型
    
    @Column(name = "metadata_key", nullable = false)
    private String metadataKey; // 元信息键（如worldview.geography, act_environment.atmosphere等）
    
    @Column(name = "ai_generated_value", columnDefinition = "TEXT")
    private String aiGeneratedValue; // AI生成的值
    
    @Column(name = "human_input_value", columnDefinition = "TEXT")
    private String humanInputValue; // 人类输入的值
    
    @Column(name = "final_value", columnDefinition = "TEXT", nullable = false)
    private String finalValue; // 最终确定的值（AI生成或人类输入）
    
    @Column(name = "source", nullable = false)
    @Enumerated(EnumType.STRING)
    private ValueSource source; // 值来源
    
    @Column(name = "is_confirmed", nullable = false)
    private Boolean isConfirmed = false; // 是否已确认
    
    @Column(name = "is_locked", nullable = false)
    private Boolean isLocked = false; // 是否已锁定（确认后不应随意改变）
    
    @Column(name = "confirmed_at")
    private LocalDateTime confirmedAt; // 确认时间
    
    @Column(name = "locked_at")
    private LocalDateTime lockedAt; // 锁定时间
    
    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt = LocalDateTime.now();
    
    @Column(nullable = false)
    private LocalDateTime updatedAt = LocalDateTime.now();
    
    @PreUpdate
    public void preUpdate() {
        updatedAt = LocalDateTime.now();
    }
    
    /**
     * 元信息类型
     */
    public enum MetadataType {
        WORLDVIEW,          // 世界观（小说级）
        ACT_ENVIRONMENT,    // 幕环境（幕级）
        CHARACTER,          // 人物（各层级）
        LOCATION,           // 地点（各层级）
        STRUCTURE_PLAN      // 结构规划（各层级）
    }
    
    /**
     * 值来源
     */
    public enum ValueSource {
        AI_GENERATED,       // AI生成
        HUMAN_INPUT,       // 人类输入
        AI_SUGGESTED       // AI建议（人类可修改）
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
    
    public MetadataType getMetadataType() {
        return metadataType;
    }
    
    public void setMetadataType(MetadataType metadataType) {
        this.metadataType = metadataType;
    }
    
    public String getMetadataKey() {
        return metadataKey;
    }
    
    public void setMetadataKey(String metadataKey) {
        this.metadataKey = metadataKey;
    }
    
    public String getAiGeneratedValue() {
        return aiGeneratedValue;
    }
    
    public void setAiGeneratedValue(String aiGeneratedValue) {
        this.aiGeneratedValue = aiGeneratedValue;
    }
    
    public String getHumanInputValue() {
        return humanInputValue;
    }
    
    public void setHumanInputValue(String humanInputValue) {
        this.humanInputValue = humanInputValue;
    }
    
    public String getFinalValue() {
        return finalValue;
    }
    
    public void setFinalValue(String finalValue) {
        this.finalValue = finalValue;
    }
    
    public ValueSource getSource() {
        return source;
    }
    
    public void setSource(ValueSource source) {
        this.source = source;
    }
    
    public Boolean getIsConfirmed() {
        return isConfirmed;
    }
    
    public void setIsConfirmed(Boolean isConfirmed) {
        this.isConfirmed = isConfirmed;
        if (isConfirmed && confirmedAt == null) {
            confirmedAt = LocalDateTime.now();
        }
    }
    
    public Boolean getIsLocked() {
        return isLocked;
    }
    
    public void setIsLocked(Boolean isLocked) {
        this.isLocked = isLocked;
        if (isLocked && lockedAt == null) {
            lockedAt = LocalDateTime.now();
        }
    }
    
    public LocalDateTime getConfirmedAt() {
        return confirmedAt;
    }
    
    public void setConfirmedAt(LocalDateTime confirmedAt) {
        this.confirmedAt = confirmedAt;
    }
    
    public LocalDateTime getLockedAt() {
        return lockedAt;
    }
    
    public void setLockedAt(LocalDateTime lockedAt) {
        this.lockedAt = lockedAt;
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
