package io.agentscope.yourmythos.repository;

import io.agentscope.yourmythos.model.MetadataDefinition;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface MetadataDefinitionRepository extends JpaRepository<MetadataDefinition, String> {
    
    List<MetadataDefinition> findByNovel_Id(String novelId);
    
    List<MetadataDefinition> findByNovel_IdAndMetadataType(String novelId, MetadataDefinition.MetadataType type);
    
    Optional<MetadataDefinition> findByNovel_IdAndMetadataKey(String novelId, String metadataKey);
    
    List<MetadataDefinition> findByNovel_IdAndIsLockedTrue(String novelId);
}
