package io.agentscope.yourmythos.tool;

import io.agentscope.core.tool.Tool;
import io.agentscope.core.tool.ToolParam;
import io.agentscope.core.message.ToolResultBlock;
import io.agentscope.core.message.TextBlock;
import io.agentscope.yourmythos.service.ChapterQualityService;
import io.agentscope.yourmythos.service.NovelThemeService;
import reactor.core.publisher.Mono;

/**
 * CriticAgent的工具集
 * 实现八要素评分系统
 */
public class CriticTools {
    
    private final ChapterQualityService qualityService;
    private final NovelThemeService themeService;
    private final String novelId;
    
    public CriticTools(ChapterQualityService qualityService, NovelThemeService themeService, String novelId) {
        this.qualityService = qualityService;
        this.themeService = themeService;
        this.novelId = novelId;
    }
    
    @Tool(name = "score_chapter_quality", description = "对章节进行八要素质量评分（0-16分），这是系统的核心壁垒")
    public Mono<ToolResultBlock> scoreChapterQuality(
            @ToolParam(name = "chapterId", description = "章节ID", required = true) String chapterId,
            @ToolParam(name = "chapterContent", description = "章节内容", required = true) String chapterContent) {
        
        try {
            var themeOpt = themeService.getThemeByNovelId(novelId);
            
            StringBuilder prompt = new StringBuilder();
            prompt.append("请对以下章节进行八要素质量评分（每个要素0-2分，总分16分）：\n\n");
            
            if (themeOpt.isPresent()) {
                prompt.append("核心母题：").append(themeOpt.get().getTheme()).append("\n");
                prompt.append("核心问题：").append(themeOpt.get().getCoreQuestion()).append("\n\n");
            }
            
            prompt.append("章节内容：\n").append(chapterContent).append("\n\n");
            
            prompt.append("评分标准（每个要素0-2分）：\n\n");
            prompt.append("1. **母题（Theme）**：是否呼应核心问题？\n");
            prompt.append("   - 0分：完全没有呼应\n");
            prompt.append("   - 1分：有轻微呼应\n");
            prompt.append("   - 2分：深刻呼应，体现母题核心\n\n");
            
            prompt.append("2. **动机（Desire）**：主角欲望是否清晰？\n");
            prompt.append("   - 0分：欲望不明确\n");
            prompt.append("   - 1分：欲望基本清晰\n");
            prompt.append("   - 2分：欲望非常清晰，驱动行动\n\n");
            
            prompt.append("3. **冲突（Conflict）**：是否存在真实阻碍？\n");
            prompt.append("   - 0分：没有冲突或冲突虚假\n");
            prompt.append("   - 1分：有基本冲突\n");
            prompt.append("   - 2分：冲突真实、激烈、有意义\n\n");
            
            prompt.append("4. **因果（Causality）**：是否由前因导致？\n");
            prompt.append("   - 0分：事件随机，无因果关系\n");
            prompt.append("   - 1分：有基本因果关系\n");
            prompt.append("   - 2分：因果链清晰，回顾起来符合情理\n\n");
            
            prompt.append("5. **弧线（Arc）**：角色是否发生变化？\n");
            prompt.append("   - 0分：角色没有变化\n");
            prompt.append("   - 1分：角色有轻微变化\n");
            prompt.append("   - 2分：角色有明显成长或转变\n\n");
            
            prompt.append("6. **节奏（Pacing）**：情绪是否有起伏？\n");
            prompt.append("   - 0分：节奏平缓，无起伏\n");
            prompt.append("   - 1分：有基本节奏变化\n");
            prompt.append("   - 2分：节奏变化明显，情绪起伏合理\n\n");
            
            prompt.append("7. **世界（World）**：是否触发规则？\n");
            prompt.append("   - 0分：世界规则未体现\n");
            prompt.append("   - 1分：世界规则有体现\n");
            prompt.append("   - 2分：世界规则成为冲突来源\n\n");
            
            prompt.append("8. **余波（Resonance）**：是否留下思考？\n");
            prompt.append("   - 0分：没有余波，读完即忘\n");
            prompt.append("   - 1分：有基本余波\n");
            prompt.append("   - 2分：深刻余波，引发思考\n\n");
            
            prompt.append("请给出每个要素的分数（0-2），并计算总分（0-16）。\n");
            prompt.append("同时提供详细的评分说明和改进建议。\n");
            prompt.append("质量等级：≤8分=文本生成，9-12分=合格小说，13-15分=好小说，16分=稀有\n");
            
            return Mono.just(ToolResultBlock.of(
                "score_chapter_quality",
                "score_chapter_quality",
                TextBlock.builder().text(prompt.toString()).build()
            ));
        } catch (Exception e) {
            return Mono.just(ToolResultBlock.of(
                "score_chapter_quality",
                "score_chapter_quality",
                TextBlock.builder().text("评分失败: " + e.getMessage()).build()
            ));
        }
    }
    
    @Tool(name = "save_quality_score", description = "保存章节质量评分结果")
    public Mono<ToolResultBlock> saveQualityScore(
            @ToolParam(name = "chapterId", description = "章节ID", required = true) String chapterId,
            @ToolParam(name = "themeScore", description = "母题分数（0-2）") Integer themeScore,
            @ToolParam(name = "desireScore", description = "动机分数（0-2）") Integer desireScore,
            @ToolParam(name = "conflictScore", description = "冲突分数（0-2）") Integer conflictScore,
            @ToolParam(name = "causalityScore", description = "因果分数（0-2）") Integer causalityScore,
            @ToolParam(name = "arcScore", description = "弧线分数（0-2）") Integer arcScore,
            @ToolParam(name = "pacingScore", description = "节奏分数（0-2）") Integer pacingScore,
            @ToolParam(name = "worldScore", description = "世界分数（0-2）") Integer worldScore,
            @ToolParam(name = "resonanceScore", description = "余波分数（0-2）") Integer resonanceScore,
            @ToolParam(name = "feedback", description = "评分反馈和改进建议", required = true) String feedback) {
        
        try {
            var score = qualityService.saveScore(
                chapterId,
                themeScore, desireScore, conflictScore, causalityScore,
                arcScore, pacingScore, worldScore, resonanceScore,
                feedback
            );
            
            StringBuilder result = new StringBuilder();
            result.append("质量评分已保存！\n\n");
            result.append("总分：").append(score.getTotalScore()).append("/16\n");
            result.append("质量等级：").append(score.getQualityLevel()).append("\n\n");
            
            result.append("各要素得分：\n");
            result.append("- 母题：").append(themeScore != null ? themeScore : 0).append("/2\n");
            result.append("- 动机：").append(desireScore != null ? desireScore : 0).append("/2\n");
            result.append("- 冲突：").append(conflictScore != null ? conflictScore : 0).append("/2\n");
            result.append("- 因果：").append(causalityScore != null ? causalityScore : 0).append("/2\n");
            result.append("- 弧线：").append(arcScore != null ? arcScore : 0).append("/2\n");
            result.append("- 节奏：").append(pacingScore != null ? pacingScore : 0).append("/2\n");
            result.append("- 世界：").append(worldScore != null ? worldScore : 0).append("/2\n");
            result.append("- 余波：").append(resonanceScore != null ? resonanceScore : 0).append("/2\n\n");
            
            if (score.getTotalScore() < 12) {
                result.append("⚠️ 评分低于12分，建议进行局部重写以提高质量。\n");
            } else if (score.getTotalScore() >= 13) {
                result.append("✓ 评分优秀，达到好小说标准！\n");
            }
            
            return Mono.just(ToolResultBlock.of(
                "save_quality_score",
                "save_quality_score",
                TextBlock.builder().text(result.toString()).build()
            ));
        } catch (Exception e) {
            return Mono.just(ToolResultBlock.of(
                "save_quality_score",
                "save_quality_score",
                TextBlock.builder().text("保存评分失败: " + e.getMessage()).build()
            ));
        }
    }
    
    @Tool(name = "get_quality_score", description = "获取章节的质量评分")
    public Mono<ToolResultBlock> getQualityScore(
            @ToolParam(name = "chapterId", description = "章节ID", required = true) String chapterId) {
        
        try {
            var scoreOpt = qualityService.getScoreByChapterId(chapterId);
            if (scoreOpt.isEmpty()) {
                return Mono.just(ToolResultBlock.of(
                    "get_quality_score",
                    "get_quality_score",
                    TextBlock.builder().text("章节尚未评分，请先使用score_chapter_quality进行评分").build()
                ));
            }
            
            var score = scoreOpt.get();
            StringBuilder result = new StringBuilder();
            result.append("章节质量评分：\n\n");
            result.append("总分：").append(score.getTotalScore()).append("/16\n");
            result.append("质量等级：").append(score.getQualityLevel()).append("\n\n");
            
            result.append("各要素得分：\n");
            result.append("- 母题：").append(score.getThemeScore() != null ? score.getThemeScore() : 0).append("/2\n");
            result.append("- 动机：").append(score.getDesireScore() != null ? score.getDesireScore() : 0).append("/2\n");
            result.append("- 冲突：").append(score.getConflictScore() != null ? score.getConflictScore() : 0).append("/2\n");
            result.append("- 因果：").append(score.getCausalityScore() != null ? score.getCausalityScore() : 0).append("/2\n");
            result.append("- 弧线：").append(score.getArcScore() != null ? score.getArcScore() : 0).append("/2\n");
            result.append("- 节奏：").append(score.getPacingScore() != null ? score.getPacingScore() : 0).append("/2\n");
            result.append("- 世界：").append(score.getWorldScore() != null ? score.getWorldScore() : 0).append("/2\n");
            result.append("- 余波：").append(score.getResonanceScore() != null ? score.getResonanceScore() : 0).append("/2\n\n");
            
            if (score.getFeedback() != null) {
                result.append("反馈：\n").append(score.getFeedback()).append("\n");
            }
            
            return Mono.just(ToolResultBlock.of(
                "get_quality_score",
                "get_quality_score",
                TextBlock.builder().text(result.toString()).build()
            ));
        } catch (Exception e) {
            return Mono.just(ToolResultBlock.of(
                "get_quality_score",
                "get_quality_score",
                TextBlock.builder().text("获取评分失败: " + e.getMessage()).build()
            ));
        }
    }
}
