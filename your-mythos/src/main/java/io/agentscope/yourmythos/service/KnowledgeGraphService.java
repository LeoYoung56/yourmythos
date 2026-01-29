package io.agentscope.yourmythos.service;

import io.agentscope.yourmythos.model.KnowledgeGraphNode;
import io.agentscope.yourmythos.model.KnowledgeGraphRelationship;
import io.agentscope.yourmythos.model.Novel;
import io.agentscope.yourmythos.model.NovelCharacter;
import io.agentscope.yourmythos.repository.KnowledgeGraphNodeRepository;
import io.agentscope.yourmythos.repository.KnowledgeGraphRelationshipRepository;
import io.agentscope.yourmythos.repository.NovelRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

/**
 * 知识图谱服务
 * 管理实体节点和关系
 */
@Service
public class KnowledgeGraphService {
    
    @Autowired
    private KnowledgeGraphNodeRepository nodeRepository;
    
    @Autowired
    private KnowledgeGraphRelationshipRepository relationshipRepository;
    
    @Autowired
    private NovelRepository novelRepository;
    
    /**
     * 创建或获取知识图谱节点
     */
    @Transactional
    public KnowledgeGraphNode createOrGetNode(String novelId, 
                                              KnowledgeGraphNode.NodeType nodeType,
                                              String entityName,
                                              String entityId,
                                              String entityType,
                                              String description) {
        Novel novel = novelRepository.findById(novelId)
            .orElseThrow(() -> new RuntimeException("Novel not found: " + novelId));
        
        // 先尝试根据entityId查找
        if (entityId != null && entityType != null) {
            Optional<KnowledgeGraphNode> existing = nodeRepository.findByNovel_IdAndEntityIdAndEntityType(
                novelId, entityId, entityType);
            if (existing.isPresent()) {
                return existing.get();
            }
        }
        
        // 尝试根据名称查找
        Optional<KnowledgeGraphNode> existingByName = nodeRepository.findByNovel_IdAndEntityName(novelId, entityName);
        if (existingByName.isPresent()) {
            // 如果找到但entityId不同，更新entityId
            KnowledgeGraphNode node = existingByName.get();
            if (entityId != null && !entityId.equals(node.getEntityId())) {
                node.setEntityId(entityId);
                node.setEntityType(entityType);
                return nodeRepository.save(node);
            }
            return node;
        }
        
        // 创建新节点
        KnowledgeGraphNode node = new KnowledgeGraphNode();
        node.setNovel(novel);
        node.setNodeType(nodeType);
        node.setEntityName(entityName);
        node.setEntityId(entityId);
        node.setEntityType(entityType);
        node.setDescription(description);
        
        return nodeRepository.save(node);
    }
    
    /**
     * 创建或更新关系
     */
    @Transactional
    public KnowledgeGraphRelationship createOrUpdateRelationship(String novelId,
                                                                 String fromEntityName,
                                                                 String toEntityName,
                                                                 String relationshipType,
                                                                 String description,
                                                                 Double strength) {
        KnowledgeGraphNode fromNode = nodeRepository.findByNovel_IdAndEntityName(novelId, fromEntityName)
            .orElseThrow(() -> new RuntimeException("From node not found: " + fromEntityName));
        
        KnowledgeGraphNode toNode = nodeRepository.findByNovel_IdAndEntityName(novelId, toEntityName)
            .orElseThrow(() -> new RuntimeException("To node not found: " + toEntityName));
        
        // 检查关系是否已存在
        Optional<KnowledgeGraphRelationship> existing = relationshipRepository
            .findByFromNode_IdAndToNode_IdAndRelationshipType(fromNode.getId(), toNode.getId(), relationshipType);
        
        if (existing.isPresent()) {
            KnowledgeGraphRelationship rel = existing.get();
            // 增加权重
            rel.setWeight(rel.getWeight() + 1);
            if (strength != null) {
                rel.setStrength(strength);
            }
            if (description != null) {
                rel.setDescription(description);
            }
            return relationshipRepository.save(rel);
        }
        
        // 创建新关系
        KnowledgeGraphRelationship relationship = new KnowledgeGraphRelationship();
        relationship.setFromNode(fromNode);
        relationship.setToNode(toNode);
        relationship.setRelationshipType(relationshipType);
        relationship.setDescription(description);
        relationship.setStrength(strength != null ? strength : 1.0);
        relationship.setWeight(1);
        
        return relationshipRepository.save(relationship);
    }
    
    /**
     * 根据实体引用创建节点
     */
    @Transactional
    public KnowledgeGraphNode createNodeFromEntityReference(String novelId,
                                                            io.agentscope.yourmythos.model.EntityReference entityRef) {
        KnowledgeGraphNode.NodeType nodeType = convertEntityType(entityRef.getEntityType());
        
        return createOrGetNode(
            novelId,
            nodeType,
            entityRef.getMentionedName(),
            entityRef.getMatchedEntityId(),
            entityRef.getMatchedEntityType(),
            null
        );
    }
    
    /**
     * 创建实体之间的关系
     */
    @Transactional
    public void createRelationshipsFromContext(String novelId, List<io.agentscope.yourmythos.model.EntityReference> entities) {
        // 如果实体在同一上下文中出现，创建关系
        for (int i = 0; i < entities.size(); i++) {
            for (int j = i + 1; j < entities.size(); j++) {
                io.agentscope.yourmythos.model.EntityReference e1 = entities.get(i);
                io.agentscope.yourmythos.model.EntityReference e2 = entities.get(j);
                
                // 创建"共同出现"关系
                createOrUpdateRelationship(
                    novelId,
                    e1.getMentionedName(),
                    e2.getMentionedName(),
                    "CO_OCCURS_WITH",
                    "在用户输入中共同出现",
                    0.5
                );
            }
        }
    }
    
    /**
     * 转换EntityType到NodeType
     */
    private KnowledgeGraphNode.NodeType convertEntityType(io.agentscope.yourmythos.model.EntityReference.EntityType entityType) {
        switch (entityType) {
            case CHARACTER: return KnowledgeGraphNode.NodeType.CHARACTER;
            case LOCATION: return KnowledgeGraphNode.NodeType.LOCATION;
            case ITEM: return KnowledgeGraphNode.NodeType.ITEM;
            case ORGANIZATION: return KnowledgeGraphNode.NodeType.ORGANIZATION;
            case EVENT: return KnowledgeGraphNode.NodeType.EVENT;
            default: return KnowledgeGraphNode.NodeType.OTHER;
        }
    }
    
    /**
     * 查询节点的所有关系
     */
    public List<KnowledgeGraphRelationship> getNodeRelationships(String nodeId) {
        return relationshipRepository.findByNodeId(nodeId);
    }
    
    /**
     * 查询小说的所有节点
     */
    public List<KnowledgeGraphNode> getNovelNodes(String novelId) {
        return nodeRepository.findByNovel_Id(novelId);
    }
    
    /**
     * 查询特定类型的节点
     */
    public List<KnowledgeGraphNode> getNodesByType(String novelId, KnowledgeGraphNode.NodeType nodeType) {
        return nodeRepository.findByNovel_IdAndNodeType(novelId, nodeType);
    }
}
