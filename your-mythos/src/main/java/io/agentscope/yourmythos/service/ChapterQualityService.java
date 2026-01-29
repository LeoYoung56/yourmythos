package io.agentscope.yourmythos.service;

import io.agentscope.yourmythos.model.Chapter;
import io.agentscope.yourmythos.model.ChapterQualityScore;
import io.agentscope.yourmythos.repository.ChapterQualityScoreRepository;
import io.agentscope.yourmythos.repository.ChapterRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Service
public class ChapterQualityService {
    
    @Autowired
    private ChapterQualityScoreRepository scoreRepository;
    
    @Autowired
    private ChapterRepository chapterRepository;
    
    public Optional<ChapterQualityScore> getScoreByChapterId(String chapterId) {
        return scoreRepository.findByChapter_Id(chapterId);
    }
    
    @Transactional
    public ChapterQualityScore saveScore(String chapterId, 
                                         Integer themeScore,
                                         Integer desireScore,
                                         Integer conflictScore,
                                         Integer causalityScore,
                                         Integer arcScore,
                                         Integer pacingScore,
                                         Integer worldScore,
                                         Integer resonanceScore,
                                         String feedback) {
        Chapter chapter = chapterRepository.findById(chapterId)
            .orElseThrow(() -> new RuntimeException("Chapter not found: " + chapterId));
        
        int totalScore = (themeScore != null ? themeScore : 0) +
                        (desireScore != null ? desireScore : 0) +
                        (conflictScore != null ? conflictScore : 0) +
                        (causalityScore != null ? causalityScore : 0) +
                        (arcScore != null ? arcScore : 0) +
                        (pacingScore != null ? pacingScore : 0) +
                        (worldScore != null ? worldScore : 0) +
                        (resonanceScore != null ? resonanceScore : 0);
        
        String qualityLevel;
        if (totalScore <= 8) {
            qualityLevel = "文本生成";
        } else if (totalScore <= 12) {
            qualityLevel = "合格小说";
        } else if (totalScore <= 15) {
            qualityLevel = "好小说";
        } else {
            qualityLevel = "稀有";
        }
        
        Optional<ChapterQualityScore> existing = scoreRepository.findByChapter_Id(chapterId);
        ChapterQualityScore score;
        if (existing.isPresent()) {
            score = existing.get();
        } else {
            score = new ChapterQualityScore();
            score.setChapter(chapter);
        }
        
        score.setThemeScore(themeScore);
        score.setDesireScore(desireScore);
        score.setConflictScore(conflictScore);
        score.setCausalityScore(causalityScore);
        score.setArcScore(arcScore);
        score.setPacingScore(pacingScore);
        score.setWorldScore(worldScore);
        score.setResonanceScore(resonanceScore);
        score.setTotalScore(totalScore);
        score.setQualityLevel(qualityLevel);
        score.setFeedback(feedback);
        
        return scoreRepository.save(score);
    }
}
