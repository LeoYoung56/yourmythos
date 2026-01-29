package io.agentscope.yourmythos.service;

import io.agentscope.yourmythos.model.ReviewFeedback;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.stream.Collectors;

/**
 * 知识指导生成服务
 * 基于规划层信息和改进意见生成知识指导，用于指导创作Agent
 */
@Service
public class KnowledgeGuidanceService {
    
    @Autowired
    private ReviewFeedbackService feedbackService;
    
    /**
     * 生成知识指导
     * 
     * @param novelId 小说ID
     * @param planningContext 规划层信息（用户选择的剧情方向、角色设定等）
     * @param categories 关注的类别（可选，如果为null则使用所有类别）
     * @return 知识指导文本
     */
    public String generateGuidance(String novelId, String planningContext, List<String> categories) {
        List<ReviewFeedback> feedbacks;
        
        if (categories != null && !categories.isEmpty()) {
            // 根据指定类别获取反馈
            feedbacks = categories.stream()
                .flatMap(category -> feedbackService.getActiveFeedbacksByCategory(novelId, category).stream())
                .collect(Collectors.toList());
        } else {
            // 获取所有活跃反馈
            feedbacks = feedbackService.getActiveFeedbacks(novelId);
        }
        
        if (feedbacks.isEmpty()) {
            return "暂无历史改进意见，请按照常规创作流程进行。";
        }
        
        StringBuilder guidance = new StringBuilder();
        guidance.append("基于历史改进意见和当前规划的知识指导：\n\n");
        
        if (planningContext != null && !planningContext.isEmpty()) {
            guidance.append("**当前规划信息**：\n").append(planningContext).append("\n\n");
        }
        
        guidance.append("**历史改进意见**（请参考以下建议进行创作）：\n\n");
        
        // 按类别分组
        var feedbacksByCategory = feedbacks.stream()
            .collect(Collectors.groupingBy(ReviewFeedback::getCategory));
        
        for (var entry : feedbacksByCategory.entrySet()) {
            String category = entry.getKey();
            List<ReviewFeedback> categoryFeedbacks = entry.getValue();
            
            guidance.append("### ").append(category).append("\n");
            
            for (ReviewFeedback feedback : categoryFeedbacks) {
                if (feedback.getIssue() != null && !feedback.getIssue().isEmpty()) {
                    guidance.append("- **问题**：").append(feedback.getIssue()).append("\n");
                }
                if (feedback.getSuggestion() != null && !feedback.getSuggestion().isEmpty()) {
                    guidance.append("  **建议**：").append(feedback.getSuggestion()).append("\n");
                }
                if (feedback.getKnowledgeGuidance() != null && !feedback.getKnowledgeGuidance().isEmpty()) {
                    guidance.append("  **指导**：").append(feedback.getKnowledgeGuidance()).append("\n");
                }
                guidance.append("\n");
            }
        }
        
        guidance.append("**创作建议**：\n");
        guidance.append("1. 参考上述改进意见，避免重复出现相同问题\n");
        guidance.append("2. 应用改进建议，提升内容质量\n");
        guidance.append("3. 遵循知识指导，确保创作符合历史反馈\n");
        
        return guidance.toString();
    }
    
    /**
     * 生成特定类别的知识指导
     */
    public String generateGuidanceByCategory(String novelId, String category, String planningContext) {
        return generateGuidance(novelId, planningContext, List.of(category));
    }
}
