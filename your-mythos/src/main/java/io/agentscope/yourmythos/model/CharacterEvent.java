package io.agentscope.yourmythos.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * 角色重大事件
 */
@Entity
@Table(name = "character_events")
public class CharacterEvent {
    
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private String id;
    
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "character_id", nullable = false, foreignKey = @ForeignKey(ConstraintMode.NO_CONSTRAINT))
    private NovelCharacter character;
    
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "novel_id", nullable = false, foreignKey = @ForeignKey(ConstraintMode.NO_CONSTRAINT))
    private Novel novel;
    
    @Column(nullable = false)
    private String title; // 事件标题
    
    @Column(columnDefinition = "TEXT", nullable = false)
    private String description; // 事件描述
    
    @Column(name = "event_time")
    private String eventTime; // 事件发生时间（小说内时间线）
    
    @Column(name = "event_type")
    private String eventType; // 事件类型：BIRTH, DEATH, MEETING, CONFLICT, ACHIEVEMENT等
    
    @Column(name = "related_characters")
    private String relatedCharacters; // 相关角色ID列表（逗号分隔）
    
    @Column(name = "related_chapters")
    private String relatedChapters; // 相关章节ID列表（逗号分隔）
    
    @Column(name = "importance_level")
    private Integer importanceLevel; // 重要性等级（1-10）
    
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
    
    public NovelCharacter getCharacter() {
        return character;
    }
    
    public void setCharacter(NovelCharacter character) {
        this.character = character;
    }
    
    public Novel getNovel() {
        return novel;
    }
    
    public void setNovel(Novel novel) {
        this.novel = novel;
    }
    
    public String getTitle() {
        return title;
    }
    
    public void setTitle(String title) {
        this.title = title;
    }
    
    public String getDescription() {
        return description;
    }
    
    public void setDescription(String description) {
        this.description = description;
    }
    
    public String getEventTime() {
        return eventTime;
    }
    
    public void setEventTime(String eventTime) {
        this.eventTime = eventTime;
    }
    
    public String getEventType() {
        return eventType;
    }
    
    public void setEventType(String eventType) {
        this.eventType = eventType;
    }
    
    public String getRelatedCharacters() {
        return relatedCharacters;
    }
    
    public void setRelatedCharacters(String relatedCharacters) {
        this.relatedCharacters = relatedCharacters;
    }
    
    public String getRelatedChapters() {
        return relatedChapters;
    }
    
    public void setRelatedChapters(String relatedChapters) {
        this.relatedChapters = relatedChapters;
    }
    
    public Integer getImportanceLevel() {
        return importanceLevel;
    }
    
    public void setImportanceLevel(Integer importanceLevel) {
        this.importanceLevel = importanceLevel;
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
