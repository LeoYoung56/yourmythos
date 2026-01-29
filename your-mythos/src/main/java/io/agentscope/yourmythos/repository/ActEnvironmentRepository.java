package io.agentscope.yourmythos.repository;

import io.agentscope.yourmythos.model.ActEnvironment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ActEnvironmentRepository extends JpaRepository<ActEnvironment, String> {
    
    List<ActEnvironment> findByNovel_IdOrderByActIndexAsc(String novelId);
    
    Optional<ActEnvironment> findByNovel_IdAndActIndex(String novelId, Integer actIndex);
    
    Optional<ActEnvironment> findByActStructureId(String actStructureId);
}
