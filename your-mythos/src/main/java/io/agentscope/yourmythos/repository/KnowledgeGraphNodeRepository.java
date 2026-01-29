package io.agentscope.yourmythos.repository;

import io.agentscope.yourmythos.model.KnowledgeGraphNode;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface KnowledgeGraphNodeRepository extends JpaRepository<KnowledgeGraphNode, String> {
    List<KnowledgeGraphNode> findByNovel_Id(String novelId);
    List<KnowledgeGraphNode> findByNovel_IdAndNodeType(String novelId, KnowledgeGraphNode.NodeType nodeType);
    Optional<KnowledgeGraphNode> findByNovel_IdAndEntityName(String novelId, String entityName);
    Optional<KnowledgeGraphNode> findByNovel_IdAndEntityIdAndEntityType(String novelId, String entityId, String entityType);
    
    @Query("SELECT n FROM KnowledgeGraphNode n WHERE n.novel.id = :novelId AND n.entityName LIKE CONCAT('%', :name, '%')")
    List<KnowledgeGraphNode> findByNovelIdAndNameContaining(@Param("novelId") String novelId, @Param("name") String name);
}
