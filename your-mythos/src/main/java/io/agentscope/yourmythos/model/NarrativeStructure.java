package io.agentscope.yourmythos.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 叙事结构规划
 * 存储从全书到词的多层级结构规划信息
 */
@Entity
@Table(name = "narrative_structures")
public class NarrativeStructure {
    
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private String id;
    
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "novel_id", nullable = false)
    private Novel novel;
    
    @Column(name = "structure_level", nullable = false)
    @Enumerated(EnumType.STRING)
    private StructureLevel structureLevel; // 结构层级
    
    @Column(name = "parent_structure_id")
    private String parentStructureId; // 父结构ID（如章节的父结构是幕）
    
    @Column(name = "structure_name", nullable = false)
    private String structureName; // 结构名称（如"第一幕"、"第1章"、"第1场"等）
    
    @Column(name = "structure_index")
    private Integer structureIndex; // 结构序号（如第1章、第2章）
    
    @Column(name = "start_position")
    private Integer startPosition; // 起始位置（章节号、段落号等）
    
    @Column(name = "end_position")
    private Integer endPosition; // 结束位置
    
    @Column(name = "goal", columnDefinition = "TEXT")
    private String goal; // 该结构的目标
    
    @Column(name = "theme", columnDefinition = "TEXT")
    private String theme; // 该结构的主题
    
    @Column(name = "planning_details", columnDefinition = "TEXT")
    private String planningDetails; // 规划详情（JSON格式，存储子结构规划）
    
    @ElementCollection
    @CollectionTable(name = "narrative_structure_metadata", joinColumns = @JoinColumn(name = "structure_id"))
    @MapKeyColumn(name = "metadata_key")
    @Column(name = "metadata_value", columnDefinition = "TEXT")
    private Map<String, String> metadata = new HashMap<>(); // 元数据（如节奏类型、POV角色等）
    
    @Column(name = "status", nullable = false)
    @Enumerated(EnumType.STRING)
    private StructureStatus status = StructureStatus.PLANNED; // 状态：已规划/进行中/已完成
    
    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt = LocalDateTime.now();
    
    @Column(nullable = false)
    private LocalDateTime updatedAt = LocalDateTime.now();
    
    @PreUpdate
    public void preUpdate() {
        updatedAt = LocalDateTime.now();
    }
    
    /**
     * 结构层级
     */
    public enum StructureLevel {
        NOVEL,      // 全书（宏观）
        ACT,        // 幕（结构）
        CHAPTER,    // 章（组织）
        SCENE,      // 场（戏剧）
        SECTION,    // 节（节奏）
        PARAGRAPH,  // 段（微观）
        SENTENCE,   // 句（微观）
        WORD        // 词（微观）
    }
    
    /**
     * 结构状态
     */
    public enum StructureStatus {
        PLANNED,    // 已规划
        IN_PROGRESS,// 进行中
        COMPLETED   // 已完成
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
    
    public StructureLevel getStructureLevel() {
        return structureLevel;
    }
    
    public void setStructureLevel(StructureLevel structureLevel) {
        this.structureLevel = structureLevel;
    }
    
    public String getParentStructureId() {
        return parentStructureId;
    }
    
    public void setParentStructureId(String parentStructureId) {
        this.parentStructureId = parentStructureId;
    }
    
    public String getStructureName() {
        return structureName;
    }
    
    public void setStructureName(String structureName) {
        this.structureName = structureName;
    }
    
    public Integer getStructureIndex() {
        return structureIndex;
    }
    
    public void setStructureIndex(Integer structureIndex) {
        this.structureIndex = structureIndex;
    }
    
    public Integer getStartPosition() {
        return startPosition;
    }
    
    public void setStartPosition(Integer startPosition) {
        this.startPosition = startPosition;
    }
    
    public Integer getEndPosition() {
        return endPosition;
    }
    
    public void setEndPosition(Integer endPosition) {
        this.endPosition = endPosition;
    }
    
    public String getGoal() {
        return goal;
    }
    
    public void setGoal(String goal) {
        this.goal = goal;
    }
    
    public String getTheme() {
        return theme;
    }
    
    public void setTheme(String theme) {
        this.theme = theme;
    }
    
    public String getPlanningDetails() {
        return planningDetails;
    }
    
    public void setPlanningDetails(String planningDetails) {
        this.planningDetails = planningDetails;
    }
    
    public Map<String, String> getMetadata() {
        return metadata;
    }
    
    public void setMetadata(Map<String, String> metadata) {
        this.metadata = metadata;
    }
    
    public StructureStatus getStatus() {
        return status;
    }
    
    public void setStatus(StructureStatus status) {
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
