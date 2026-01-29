package io.agentscope.yourmythos.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 幕环境
 * 幕的元信息，包括该幕的主要环境设定
 */
@Entity
@Table(name = "act_environments")
public class ActEnvironment {
    
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private String id;
    
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "novel_id", nullable = false)
    private Novel novel;
    
    @Column(name = "act_structure_id")
    private String actStructureId; // 关联的幕结构ID
    
    @Column(name = "act_name", nullable = false)
    private String actName; // 幕名称（如：第一幕）
    
    @Column(name = "act_index", nullable = false)
    private Integer actIndex; // 幕序号
    
    @Column(name = "primary_locations", columnDefinition = "TEXT")
    private String primaryLocations; // 主要地点（JSON格式或逗号分隔）
    
    @Column(name = "time_span", columnDefinition = "TEXT")
    private String timeSpan; // 时间跨度
    
    @Column(name = "atmosphere", columnDefinition = "TEXT")
    private String atmosphere; // 氛围基调
    
    @Column(name = "environment_rules", columnDefinition = "TEXT")
    private String environmentRules; // 环境规则（该幕特有的环境约束）
    
    @ElementCollection
    @CollectionTable(name = "act_environment_metadata", joinColumns = @JoinColumn(name = "act_environment_id"))
    @MapKeyColumn(name = "metadata_key")
    @Column(name = "metadata_value", columnDefinition = "TEXT")
    private Map<String, String> metadata = new HashMap<>(); // 其他元数据
    
    @Column(name = "is_locked", nullable = false)
    private Boolean isLocked = false; // 是否已锁定
    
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
    
    public String getActStructureId() {
        return actStructureId;
    }
    
    public void setActStructureId(String actStructureId) {
        this.actStructureId = actStructureId;
    }
    
    public String getActName() {
        return actName;
    }
    
    public void setActName(String actName) {
        this.actName = actName;
    }
    
    public Integer getActIndex() {
        return actIndex;
    }
    
    public void setActIndex(Integer actIndex) {
        this.actIndex = actIndex;
    }
    
    public String getPrimaryLocations() {
        return primaryLocations;
    }
    
    public void setPrimaryLocations(String primaryLocations) {
        this.primaryLocations = primaryLocations;
    }
    
    public String getTimeSpan() {
        return timeSpan;
    }
    
    public void setTimeSpan(String timeSpan) {
        this.timeSpan = timeSpan;
    }
    
    public String getAtmosphere() {
        return atmosphere;
    }
    
    public void setAtmosphere(String atmosphere) {
        this.atmosphere = atmosphere;
    }
    
    public String getEnvironmentRules() {
        return environmentRules;
    }
    
    public void setEnvironmentRules(String environmentRules) {
        this.environmentRules = environmentRules;
    }
    
    public Map<String, String> getMetadata() {
        return metadata;
    }
    
    public void setMetadata(Map<String, String> metadata) {
        this.metadata = metadata;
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
