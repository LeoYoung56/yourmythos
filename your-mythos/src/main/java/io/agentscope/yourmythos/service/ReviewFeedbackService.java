package io.agentscope.yourmythos.service;

import io.agentscope.yourmythos.model.Chapter;
import io.agentscope.yourmythos.model.Novel;
import io.agentscope.yourmythos.model.ReviewFeedback;
import io.agentscope.yourmythos.repository.ChapterRepository;
import io.agentscope.yourmythos.repository.NovelRepository;
import io.agentscope.yourmythos.repository.ReviewFeedbackRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class ReviewFeedbackService {
    
    @Autowired
    private ReviewFeedbackRepository feedbackRepository;
    
    @Autowired
    private NovelRepository novelRepository;
    
    @Autowired
    private ChapterRepository chapterRepository;
    
    /**
     * 保存评审反馈
     */
    @Transactional
    public ReviewFeedback saveFeedback(String novelId,
                                      String chapterId,
                                      ReviewFeedback.FeedbackType feedbackType,
                                      String category,
                                      String issue,
                                      String suggestion,
                                      String knowledgeGuidance,
                                      String planningContext) {
        Novel novel = novelRepository.findById(novelId)
            .orElseThrow(() -> new RuntimeException("Novel not found: " + novelId));
        
        ReviewFeedback feedback = new ReviewFeedback();
        feedback.setNovel(novel);
        
        if (chapterId != null) {
            Chapter chapter = chapterRepository.findById(chapterId)
                .orElseThrow(() -> new RuntimeException("Chapter not found: " + chapterId));
            feedback.setChapter(chapter);
        }
        
        feedback.setFeedbackType(feedbackType);
        feedback.setCategory(category);
        feedback.setIssue(issue);
        feedback.setSuggestion(suggestion);
        feedback.setKnowledgeGuidance(knowledgeGuidance);
        feedback.setPlanningContext(planningContext);
        feedback.setStatus(ReviewFeedback.FeedbackStatus.ACTIVE);
        
        return feedbackRepository.save(feedback);
    }
    
    /**
     * 获取活跃的改进意见
     */
    public List<ReviewFeedback> getActiveFeedbacks(String novelId) {
        return feedbackRepository.findByNovel_IdAndStatusOrderByCreatedAtDesc(
            novelId, 
            ReviewFeedback.FeedbackStatus.ACTIVE
        );
    }
    
    /**
     * 根据类别获取活跃的改进意见
     */
    public List<ReviewFeedback> getActiveFeedbacksByCategory(String novelId, String category) {
        return feedbackRepository.findByNovel_IdAndStatusAndCategoryOrderByCreatedAtDesc(
            novelId,
            ReviewFeedback.FeedbackStatus.ACTIVE,
            category
        );
    }
    
    /**
     * 标记反馈为已应用
     */
    @Transactional
    public ReviewFeedback markAsApplied(String feedbackId) {
        ReviewFeedback feedback = feedbackRepository.findById(feedbackId)
            .orElseThrow(() -> new RuntimeException("ReviewFeedback not found: " + feedbackId));
        feedback.setStatus(ReviewFeedback.FeedbackStatus.APPLIED);
        return feedbackRepository.save(feedback);
    }
    
    /**
     * 归档反馈
     */
    @Transactional
    public ReviewFeedback archive(String feedbackId) {
        ReviewFeedback feedback = feedbackRepository.findById(feedbackId)
            .orElseThrow(() -> new RuntimeException("ReviewFeedback not found: " + feedbackId));
        feedback.setStatus(ReviewFeedback.FeedbackStatus.ARCHIVED);
        return feedbackRepository.save(feedback);
    }
}
