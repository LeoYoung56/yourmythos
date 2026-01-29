package io.agentscope.yourmythos.repository;

import io.agentscope.yourmythos.model.ChapterQualityScore;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ChapterQualityScoreRepository extends JpaRepository<ChapterQualityScore, String> {
    Optional<ChapterQualityScore> findByChapter_Id(String chapterId);
    List<ChapterQualityScore> findByChapter_Novel_IdOrderByCreatedAtDesc(String novelId);
}
