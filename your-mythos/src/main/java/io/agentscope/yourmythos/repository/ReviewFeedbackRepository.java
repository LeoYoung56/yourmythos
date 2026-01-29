package io.agentscope.yourmythos.repository;

import io.agentscope.yourmythos.model.ReviewFeedback;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ReviewFeedbackRepository extends JpaRepository<ReviewFeedback, String> {
    
    /**
     * 根据小说ID查找所有反馈
     */
    List<ReviewFeedback> findByNovel_IdOrderByCreatedAtDesc(String novelId);
    
    /**
     * 根据小说ID和状态查找反馈
     */
    List<ReviewFeedback> findByNovel_IdAndStatusOrderByCreatedAtDesc(String novelId, ReviewFeedback.FeedbackStatus status);
    
    /**
     * 根据小说ID和类别查找反馈
     */
    List<ReviewFeedback> findByNovel_IdAndCategoryOrderByCreatedAtDesc(String novelId, String category);
    
    /**
     * 根据章节ID查找反馈
     */
    List<ReviewFeedback> findByChapter_IdOrderByCreatedAtDesc(String chapterId);
    
    /**
     * 根据小说ID、状态和类别查找反馈
     */
    List<ReviewFeedback> findByNovel_IdAndStatusAndCategoryOrderByCreatedAtDesc(
        String novelId, 
        ReviewFeedback.FeedbackStatus status, 
        String category
    );
}
