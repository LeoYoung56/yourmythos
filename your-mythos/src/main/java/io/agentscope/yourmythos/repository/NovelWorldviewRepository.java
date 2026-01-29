package io.agentscope.yourmythos.repository;

import io.agentscope.yourmythos.model.NovelWorldview;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface NovelWorldviewRepository extends JpaRepository<NovelWorldview, String> {
    
    Optional<NovelWorldview> findByNovel_Id(String novelId);
}
