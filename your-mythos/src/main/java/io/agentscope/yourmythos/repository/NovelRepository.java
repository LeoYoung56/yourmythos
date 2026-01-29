package io.agentscope.yourmythos.repository;

import io.agentscope.yourmythos.model.Novel;
import io.agentscope.yourmythos.model.Novel.NovelStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface NovelRepository extends JpaRepository<Novel, String> {
    List<Novel> findByStatus(NovelStatus status);
    List<Novel> findByGenre(String genre);
    List<Novel> findByStatusAndGenre(NovelStatus status, String genre);
    List<Novel> findByGenreContainingIgnoreCase(String genre); // 支持模糊查询
}
