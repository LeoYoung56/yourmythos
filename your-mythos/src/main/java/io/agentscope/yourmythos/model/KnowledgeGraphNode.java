package io.agentscope.yourmythos.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

/**
 * 知识图谱节点
 * 存储实体（人物、地点、物品等）在图中的表示
 */
@Entity
@Table(name = "knowledge_graph_nodes")
public class KnowledgeGraphNode {
    
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private String id;
    
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "novel_id", nullable = false, foreignKey = @ForeignKey(ConstraintMode.NO_CONSTRAINT))
    private Novel novel;
    
    @Column(name = "node_type", nullable = false)
    @Enumerated(EnumType.STRING)
    private NodeType nodeType; // 节点类型（对应EntityReference.EntityType）
    
    @Column(name = "entity_name", nullable = false)
    private String entityName; // 实体名称
    
    @Column(name = "entity_id")
    private String entityId; // 关联的实体ID（如角色ID、地点ID等）
    
    @Column(name = "entity_type")
    private String entityType; // 关联的实体类型（CHARACTER/LOCATION等）
    
    @Column(name = "description", columnDefinition = "TEXT")
    private String description; // 节点描述
    
    @ElementCollection
    @CollectionTable(name = "kg_node_properties", joinColumns = @JoinColumn(name = "node_id"))
    @MapKeyColumn(name = "property_key")
    @Column(name = "property_value", columnDefinition = "TEXT")
    private Map<String, String> properties = new HashMap<>(); // 节点属性
    
    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt = LocalDateTime.now();
    
    @Column(nullable = false)
    private LocalDateTime updatedAt = LocalDateTime.now();
    
    @PreUpdate
    public void preUpdate() {
        updatedAt = LocalDateTime.now();
    }
    
    /**
     * 节点类型（对应EntityReference.EntityType）
     */
    public enum NodeType {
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
    
    public NodeType getNodeType() {
        return nodeType;
    }
    
    public void setNodeType(NodeType nodeType) {
        this.nodeType = nodeType;
    }
    
    public String getEntityName() {
        return entityName;
    }
    
    public void setEntityName(String entityName) {
        this.entityName = entityName;
    }
    
    public String getEntityId() {
        return entityId;
    }
    
    public void setEntityId(String entityId) {
        this.entityId = entityId;
    }
    
    public String getEntityType() {
        return entityType;
    }
    
    public void setEntityType(String entityType) {
        this.entityType = entityType;
    }
    
    public String getDescription() {
        return description;
    }
    
    public void setDescription(String description) {
        this.description = description;
    }
    
    public Map<String, String> getProperties() {
        return properties;
    }
    
    public void setProperties(Map<String, String> properties) {
        this.properties = properties;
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
