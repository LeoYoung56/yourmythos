package io.agentscope.yourmythos.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * 知识图谱关系
 * 存储实体之间的关系
 */
@Entity
@Table(name = "knowledge_graph_relationships")
public class KnowledgeGraphRelationship {
    
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private String id;
    
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "from_node_id", nullable = false, foreignKey = @ForeignKey(ConstraintMode.NO_CONSTRAINT))
    private KnowledgeGraphNode fromNode; // 源节点
    
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "to_node_id", nullable = false, foreignKey = @ForeignKey(ConstraintMode.NO_CONSTRAINT))
    private KnowledgeGraphNode toNode; // 目标节点
    
    @Column(name = "relationship_type", nullable = false)
    private String relationshipType; // 关系类型，如：KNOWS, LOCATED_IN, OWNS, BELONGS_TO, PARTICIPATES_IN等
    
    @Column(name = "description", columnDefinition = "TEXT")
    private String description; // 关系描述
    
    @Column(name = "strength")
    private Double strength; // 关系强度（0.0-1.0）
    
    @Column(name = "weight")
    private Integer weight = 1; // 关系权重（出现次数）
    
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
    
    public KnowledgeGraphNode getFromNode() {
        return fromNode;
    }
    
    public void setFromNode(KnowledgeGraphNode fromNode) {
        this.fromNode = fromNode;
    }
    
    public KnowledgeGraphNode getToNode() {
        return toNode;
    }
    
    public void setToNode(KnowledgeGraphNode toNode) {
        this.toNode = toNode;
    }
    
    public String getRelationshipType() {
        return relationshipType;
    }
    
    public void setRelationshipType(String relationshipType) {
        this.relationshipType = relationshipType;
    }
    
    public String getDescription() {
        return description;
    }
    
    public void setDescription(String description) {
        this.description = description;
    }
    
    public Double getStrength() {
        return strength;
    }
    
    public void setStrength(Double strength) {
        this.strength = strength;
    }
    
    public Integer getWeight() {
        return weight;
    }
    
    public void setWeight(Integer weight) {
        this.weight = weight;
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
