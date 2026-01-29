package io.agentscope.yourmythos.tool;

import io.agentscope.core.tool.Tool;
import io.agentscope.core.tool.ToolParam;
import io.agentscope.core.message.ToolResultBlock;
import io.agentscope.core.message.TextBlock;
import io.agentscope.yourmythos.model.KnowledgeGraphNode;
import io.agentscope.yourmythos.model.KnowledgeGraphRelationship;
import io.agentscope.yourmythos.service.KnowledgeGraphService;
import reactor.core.publisher.Mono;

import java.util.List;

/**
 * 知识图谱工具
 * 提供知识图谱的查询和管理功能
 */
public class KnowledgeGraphTools {
    
    private final KnowledgeGraphService knowledgeGraphService;
    private final String novelId;
    
    public KnowledgeGraphTools(KnowledgeGraphService knowledgeGraphService, String novelId) {
        this.knowledgeGraphService = knowledgeGraphService;
        this.novelId = novelId;
    }
    
    @Tool(name = "query_knowledge_graph", description = "查询知识图谱，查找实体节点和关系")
    public Mono<ToolResultBlock> queryKnowledgeGraph(
            @ToolParam(name = "entityName", description = "实体名称（可选，用于查找特定实体）") String entityName,
            @ToolParam(name = "nodeType", description = "节点类型（可选）：CHARACTER/LOCATION/ITEM/ORGANIZATION/EVENT/OTHER") String nodeType) {
        
        try {
            List<KnowledgeGraphNode> nodes;
            
            if (entityName != null && !entityName.isEmpty()) {
                // 根据名称查找
                var nodeOpt = knowledgeGraphService.getNovelNodes(novelId).stream()
                    .filter(n -> n.getEntityName().contains(entityName))
                    .findFirst();
                
                if (nodeOpt.isPresent()) {
                    nodes = List.of(nodeOpt.get());
                } else {
                    nodes = List.of();
                }
            } else if (nodeType != null && !nodeType.isEmpty()) {
                // 根据类型查找
                KnowledgeGraphNode.NodeType type = parseNodeType(nodeType);
                nodes = knowledgeGraphService.getNodesByType(novelId, type);
            } else {
                // 查询所有节点
                nodes = knowledgeGraphService.getNovelNodes(novelId);
            }
            
            StringBuilder result = new StringBuilder();
            result.append("知识图谱查询结果：\n\n");
            if (nodes.isEmpty()) {
                result.append("未找到匹配的实体\n");
            } else {
                result.append("找到 ").append(nodes.size()).append(" 个实体：\n\n");
                for (KnowledgeGraphNode node : nodes) {
                    result.append("- ").append(node.getEntityName())
                        .append(" (").append(node.getNodeType()).append(")\n");
                    if (node.getDescription() != null) {
                        result.append("  描述: ").append(node.getDescription()).append("\n");
                    }
                    if (node.getEntityId() != null) {
                        result.append("  关联实体ID: ").append(node.getEntityId()).append("\n");
                    }
                    
                    // 查询节点的关系
                    List<KnowledgeGraphRelationship> relationships = 
                        knowledgeGraphService.getNodeRelationships(node.getId());
                    if (!relationships.isEmpty()) {
                        result.append("  关系:\n");
                        for (KnowledgeGraphRelationship rel : relationships) {
                            String relatedName = rel.getFromNode().getId().equals(node.getId()) ?
                                rel.getToNode().getEntityName() : rel.getFromNode().getEntityName();
                            result.append("    - ").append(rel.getRelationshipType())
                                .append(" -> ").append(relatedName).append("\n");
                        }
                    }
                    result.append("\n");
                }
            }
            
            return Mono.just(ToolResultBlock.of(
                "query_knowledge_graph",
                "query_knowledge_graph",
                TextBlock.builder().text(result.toString()).build()
            ));
        } catch (Exception e) {
            return Mono.just(ToolResultBlock.of(
                "query_knowledge_graph",
                "query_knowledge_graph",
                TextBlock.builder().text("查询知识图谱失败: " + e.getMessage()).build()
            ));
        }
    }
    
    @Tool(name = "create_kg_relationship", description = "在知识图谱中创建实体之间的关系")
    public Mono<ToolResultBlock> createKgRelationship(
            @ToolParam(name = "fromEntityName", description = "源实体名称", required = true) String fromEntityName,
            @ToolParam(name = "toEntityName", description = "目标实体名称", required = true) String toEntityName,
            @ToolParam(name = "relationshipType", description = "关系类型，如：KNOWS, LOCATED_IN, OWNS, BELONGS_TO, PARTICIPATES_IN等", required = true) String relationshipType,
            @ToolParam(name = "description", description = "关系描述") String description,
            @ToolParam(name = "strength", description = "关系强度（0.0-1.0，默认：1.0）") Double strength) {
        
        try {
            KnowledgeGraphRelationship relationship = knowledgeGraphService.createOrUpdateRelationship(
                novelId, fromEntityName, toEntityName, relationshipType, description, strength
            );
            
            StringBuilder result = new StringBuilder();
            result.append("关系创建成功！\n\n");
            result.append("关系ID：").append(relationship.getId()).append("\n");
            result.append("从：").append(fromEntityName).append("\n");
            result.append("到：").append(toEntityName).append("\n");
            result.append("类型：").append(relationshipType).append("\n");
            result.append("权重：").append(relationship.getWeight()).append("\n");
            
            return Mono.just(ToolResultBlock.of(
                "create_kg_relationship",
                "create_kg_relationship",
                TextBlock.builder().text(result.toString()).build()
            ));
        } catch (Exception e) {
            return Mono.just(ToolResultBlock.of(
                "create_kg_relationship",
                "create_kg_relationship",
                TextBlock.builder().text("创建关系失败: " + e.getMessage()).build()
            ));
        }
    }
    
    private KnowledgeGraphNode.NodeType parseNodeType(String type) {
        if (type == null || type.isEmpty()) {
            return KnowledgeGraphNode.NodeType.OTHER;
        }
        try {
            return KnowledgeGraphNode.NodeType.valueOf(type.toUpperCase());
        } catch (IllegalArgumentException e) {
            return KnowledgeGraphNode.NodeType.OTHER;
        }
    }
}
