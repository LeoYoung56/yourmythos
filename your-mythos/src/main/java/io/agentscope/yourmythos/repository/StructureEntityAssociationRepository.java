package io.agentscope.yourmythos.repository;

import io.agentscope.yourmythos.model.NarrativeStructure;
import io.agentscope.yourmythos.model.StructureEntityAssociation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface StructureEntityAssociationRepository extends JpaRepository<StructureEntityAssociation, String> {
    
    List<StructureEntityAssociation> findByNovel_Id(String novelId);
    
    List<StructureEntityAssociation> findByStructureId(String structureId);
    
    List<StructureEntityAssociation> findByStructureIdAndEntityType(String structureId, StructureEntityAssociation.EntityType entityType);
    
    List<StructureEntityAssociation> findByNovel_IdAndStructureLevel(String novelId, NarrativeStructure.StructureLevel level);
}
