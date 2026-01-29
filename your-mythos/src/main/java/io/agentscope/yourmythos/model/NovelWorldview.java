package io.agentscope.yourmythos.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

/**
 * 小说世界观
 * 整个小说的元信息，创建时定义，确认后不应随意改变
 */
@Entity
@Table(name = "novel_worldviews")
public class NovelWorldview {
    
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private String id;
    
    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "novel_id", nullable = false, unique = true)
    private Novel novel;
    
    @Column(name = "world_type", nullable = false)
    private String worldType; // 世界类型：fantasy, sci_fi, realistic, historical, etc.
    
    @Column(name = "time_period")
    private String timePeriod; // 时代背景
    
    @Column(name = "geography", columnDefinition = "TEXT")
    private String geography; // 地理设定
    
    @Column(name = "magic_system", columnDefinition = "TEXT")
    private String magicSystem; // 魔法系统（如适用）
    
    @Column(name = "technology_level", columnDefinition = "TEXT")
    private String technologyLevel; // 科技水平（如适用）
    
    @Column(name = "social_structure", columnDefinition = "TEXT")
    private String socialStructure; // 社会结构
    
    @Column(name = "culture", columnDefinition = "TEXT")
    private String culture; // 文化设定
    
    @Column(name = "history", columnDefinition = "TEXT")
    private String history; // 历史背景
    
    @Column(name = "rules", columnDefinition = "TEXT")
    private String rules; // 世界规则（不可违反的约束）
    
    @ElementCollection
    @CollectionTable(name = "worldview_metadata", joinColumns = @JoinColumn(name = "worldview_id"))
    @MapKeyColumn(name = "metadata_key")
    @Column(name = "metadata_value", columnDefinition = "TEXT")
    private Map<String, String> metadata = new HashMap<>(); // 其他元数据
    
    @Column(name = "is_locked", nullable = false)
    private Boolean isLocked = false; // 是否已锁定（确认后不应随意改变）
    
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
    
    public String getWorldType() {
        return worldType;
    }
    
    public void setWorldType(String worldType) {
        this.worldType = worldType;
    }
    
    public String getTimePeriod() {
        return timePeriod;
    }
    
    public void setTimePeriod(String timePeriod) {
        this.timePeriod = timePeriod;
    }
    
    public String getGeography() {
        return geography;
    }
    
    public void setGeography(String geography) {
        this.geography = geography;
    }
    
    public String getMagicSystem() {
        return magicSystem;
    }
    
    public void setMagicSystem(String magicSystem) {
        this.magicSystem = magicSystem;
    }
    
    public String getTechnologyLevel() {
        return technologyLevel;
    }
    
    public void setTechnologyLevel(String technologyLevel) {
        this.technologyLevel = technologyLevel;
    }
    
    public String getSocialStructure() {
        return socialStructure;
    }
    
    public void setSocialStructure(String socialStructure) {
        this.socialStructure = socialStructure;
    }
    
    public String getCulture() {
        return culture;
    }
    
    public void setCulture(String culture) {
        this.culture = culture;
    }
    
    public String getHistory() {
        return history;
    }
    
    public void setHistory(String history) {
        this.history = history;
    }
    
    public String getRules() {
        return rules;
    }
    
    public void setRules(String rules) {
        this.rules = rules;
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
