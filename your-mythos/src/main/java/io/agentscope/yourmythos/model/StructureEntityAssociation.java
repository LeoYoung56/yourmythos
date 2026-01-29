package io.agentscope.yourmythos.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * 结构实体关联
 * 记录每个结构层级关联的实体（人物、地点、物品等）
 * 人物可能在每个层次都能有
 */
@Entity
@Table(name = "structure_entity_associations")
public class StructureEntityAssociation {
    
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private String id;
    
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "novel_id", nullable = false, foreignKey = @ForeignKey(ConstraintMode.NO_CONSTRAINT))
    private Novel novel;
    
    @Column(name = "structure_id", nullable = false)
    private String structureId; // 关联的结构ID
    
    @Column(name = "structure_level", nullable = false)
    @Enumerated(EnumType.STRING)
    private NarrativeStructure.StructureLevel structureLevel; // 结构层级
    
    @Column(name = "entity_type", nullable = false)
    @Enumerated(EnumType.STRING)
    private EntityType entityType; // 实体类型
    
    @Column(name = "entity_id", nullable = false)
    private String entityId; // 实体ID（如NovelCharacter.id, Location.id等）
    
    @Column(name = "entity_name", nullable = false)
    private String entityName; // 实体名称（冗余字段，便于查询）
    
    @Column(name = "association_type", nullable = false)
    private String associationType; // 关联类型：PRIMARY（主要）、SECONDARY（次要）、MENTIONED（提及）
    
    @Column(name = "description", columnDefinition = "TEXT")
    private String description; // 关联描述（在该结构中的角色）
    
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
    
    public String getStructureId() {
        return structureId;
    }
    
    public void setStructureId(String structureId) {
        this.structureId = structureId;
    }
    
    public NarrativeStructure.StructureLevel getStructureLevel() {
        return structureLevel;
    }
    
    public void setStructureLevel(NarrativeStructure.StructureLevel structureLevel) {
        this.structureLevel = structureLevel;
    }
    
    public EntityType getEntityType() {
        return entityType;
    }
    
    public void setEntityType(EntityType entityType) {
        this.entityType = entityType;
    }
    
    public String getEntityId() {
        return entityId;
    }
    
    public void setEntityId(String entityId) {
        this.entityId = entityId;
    }
    
    public String getEntityName() {
        return entityName;
    }
    
    public void setEntityName(String entityName) {
        this.entityName = entityName;
    }
    
    public String getAssociationType() {
        return associationType;
    }
    
    public void setAssociationType(String associationType) {
        this.associationType = associationType;
    }
    
    public String getDescription() {
        return description;
    }
    
    public void setDescription(String description) {
        this.description = description;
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
