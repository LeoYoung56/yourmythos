package io.agentscope.yourmythos.repository;

import io.agentscope.yourmythos.model.KnowledgeGraphRelationship;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface KnowledgeGraphRelationshipRepository extends JpaRepository<KnowledgeGraphRelationship, String> {
    List<KnowledgeGraphRelationship> findByFromNode_Id(String fromNodeId);
    List<KnowledgeGraphRelationship> findByToNode_Id(String toNodeId);
    
    @Query("SELECT r FROM KnowledgeGraphRelationship r " +
           "JOIN FETCH r.fromNode JOIN FETCH r.toNode " +
           "WHERE r.fromNode.novel.id = :novelId OR r.toNode.novel.id = :novelId")
    List<KnowledgeGraphRelationship> findByNovelId(@Param("novelId") String novelId);
    
    @Query("SELECT r FROM KnowledgeGraphRelationship r " +
           "JOIN FETCH r.fromNode JOIN FETCH r.toNode " +
           "WHERE r.fromNode.id = :nodeId OR r.toNode.id = :nodeId")
    List<KnowledgeGraphRelationship> findByNodeId(@Param("nodeId") String nodeId);
    
    Optional<KnowledgeGraphRelationship> findByFromNode_IdAndToNode_IdAndRelationshipType(
        String fromNodeId, String toNodeId, String relationshipType);
}
