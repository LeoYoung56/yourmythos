package io.agentscope.yourmythos.repository;

import io.agentscope.yourmythos.model.NarrativeStructure;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface NarrativeStructureRepository extends JpaRepository<NarrativeStructure, String> {
    
    List<NarrativeStructure> findByNovel_IdOrderByStructureLevelAscStructureIndexAsc(String novelId);
    
    List<NarrativeStructure> findByNovel_IdAndStructureLevelOrderByStructureIndexAsc(String novelId, NarrativeStructure.StructureLevel level);
    
    Optional<NarrativeStructure> findByNovel_IdAndStructureLevelAndStructureIndex(String novelId, NarrativeStructure.StructureLevel level, Integer index);
    
    List<NarrativeStructure> findByParentStructureIdOrderByStructureIndexAsc(String parentStructureId);
    
    @Query("SELECT ns FROM NarrativeStructure ns WHERE ns.novel.id = :novelId AND ns.structureLevel = :level AND ns.status = :status ORDER BY ns.structureIndex ASC")
    List<NarrativeStructure> findByNovel_IdAndStructureLevelAndStatusOrderByStructureIndexAsc(
        @Param("novelId") String novelId,
        @Param("level") NarrativeStructure.StructureLevel level,
        @Param("status") NarrativeStructure.StructureStatus status
    );
}
