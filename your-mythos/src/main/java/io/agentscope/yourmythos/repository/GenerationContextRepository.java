package io.agentscope.yourmythos.repository;

import io.agentscope.yourmythos.model.GenerationContext;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface GenerationContextRepository extends JpaRepository<GenerationContext, String> {
    
    Optional<GenerationContext> findByNovel_Id(String novelId);
}
