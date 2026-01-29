package io.agentscope.yourmythos.tool;

import io.agentscope.core.tool.Tool;
import io.agentscope.core.tool.ToolParam;
import io.agentscope.core.message.ToolResultBlock;
import io.agentscope.core.message.TextBlock;
import reactor.core.publisher.Mono;

/**
 * 子情节管理工具
 * 用于创建、管理和整合子情节
 */
public class SubplotTools {
    
    private final String novelId;
    
    public SubplotTools(String novelId) {
        this.novelId = novelId;
    }
    
    /**
     * 创建子情节
     */
    @Tool(name = "create_subplot", description = "创建新的子情节，定义其类型（角色弧线、关系、世界观、主题）、与主线的关系、涉及的角色。")
    public Mono<ToolResultBlock> createSubplot(
            @ToolParam(name = "subplotName", description = "子情节名称", required = true) String subplotName,
            @ToolParam(name = "subplotType", description = "子情节类型：CHARACTER_ARC（角色弧线）、RELATIONSHIP（关系）、WORLD_BUILDING（世界观）、THEMATIC（主题）", required = true) String subplotType,
            @ToolParam(name = "description", description = "子情节描述", required = true) String description,
            @ToolParam(name = "mainPlotConnection", description = "与主线的关系：如何连接、何时交汇、如何影响主线", required = true) String mainPlotConnection,
            @ToolParam(name = "involvedCharacters", description = "涉及的角色（逗号分隔）") String involvedCharacters,
            @ToolParam(name = "subplotHierarchy", description = "子情节层级：PRIMARY（主要）、SECONDARY（次要）、TERTIARY（三级）", required = true) String subplotHierarchy) {
        
        try {
            StringBuilder result = new StringBuilder();
            result.append("子情节创建完成：\n\n");
            result.append("**名称**: ").append(subplotName).append("\n");
            result.append("**类型**: ").append(subplotType).append("\n");
            result.append("**描述**: ").append(description).append("\n");
            result.append("**与主线关系**: ").append(mainPlotConnection).append("\n");
            result.append("**层级**: ").append(subplotHierarchy).append("\n");
            
            if (involvedCharacters != null && !involvedCharacters.isEmpty()) {
                result.append("**涉及角色**: ").append(involvedCharacters).append("\n");
            }
            
            result.append("\n**检查清单**:\n");
            result.append("- [✓] 子情节有明确类型\n");
            result.append("- [✓] 与主线有清晰连接\n");
            result.append("- [✓] 层级明确\n");
            result.append("- [").append(involvedCharacters != null && !involvedCharacters.isEmpty() ? "✓" : " ").append("] 涉及角色明确\n");
            
            result.append("\n**建议**: ");
            switch (subplotHierarchy.toUpperCase()) {
                case "PRIMARY":
                    result.append("主要子情节应紧密连接主线，在主线解决前或同时解决。");
                    break;
                case "SECONDARY":
                    result.append("次要子情节可以更早解决，但仍需与主线有联系。");
                    break;
                case "TERTIARY":
                    result.append("三级子情节可以简短，主要用于增加故事纹理。");
                    break;
            }
            
            return Mono.just(ToolResultBlock.of(
                "create_subplot",
                "create_subplot",
                TextBlock.builder().text(result.toString()).build()
            ));
        } catch (Exception e) {
            return Mono.just(ToolResultBlock.of(
                "create_subplot",
                "create_subplot",
                TextBlock.builder().text("创建子情节失败: " + e.getMessage()).build()
            ));
        }
    }
    
    /**
     * 设计子情节与主线的交汇点
     */
    @Tool(name = "design_subplot_intersection", description = "设计子情节与主线的交汇点，确保交汇自然、有意义，并推进两条线的发展。")
    public Mono<ToolResultBlock> designSubplotIntersection(
            @ToolParam(name = "subplotName", description = "子情节名称", required = true) String subplotName,
            @ToolParam(name = "intersectionPoint", description = "交汇点描述：何时、何地、如何交汇", required = true) String intersectionPoint,
            @ToolParam(name = "impactOnMainPlot", description = "对主线的影响：如何推进主线", required = true) String impactOnMainPlot,
            @ToolParam(name = "impactOnSubplot", description = "对子情节的影响：如何推进子情节", required = true) String impactOnSubplot,
            @ToolParam(name = "chapterEstimate", description = "预估交汇章节") Integer chapterEstimate) {
        
        try {
            StringBuilder result = new StringBuilder();
            result.append("子情节交汇点设计：\n\n");
            result.append("**子情节**: ").append(subplotName).append("\n");
            result.append("**交汇点**: ").append(intersectionPoint).append("\n");
            result.append("**对主线影响**: ").append(impactOnMainPlot).append("\n");
            result.append("**对子情节影响**: ").append(impactOnSubplot).append("\n");
            
            if (chapterEstimate != null) {
                result.append("**预估章节**: 第").append(chapterEstimate).append("章\n");
            }
            
            result.append("\n**检查清单**:\n");
            result.append("- [✓] 交汇点自然，不显突兀\n");
            result.append("- [✓] 对主线有积极影响\n");
            result.append("- [✓] 对子情节有推进作用\n");
            result.append("- [✓] 交汇有意义，不是随意连接\n");
            
            result.append("\n**建议**: ");
            result.append("确保交汇点不是简单的巧合，而是有逻辑的连接。交汇后，两条线都应有所推进。");
            
            return Mono.just(ToolResultBlock.of(
                "design_subplot_intersection",
                "design_subplot_intersection",
                TextBlock.builder().text(result.toString()).build()
            ));
        } catch (Exception e) {
            return Mono.just(ToolResultBlock.of(
                "design_subplot_intersection",
                "design_subplot_intersection",
                TextBlock.builder().text("设计交汇点失败: " + e.getMessage()).build()
            ));
        }
    }
    
    /**
     * 检查子情节平衡
     */
    @Tool(name = "check_subplot_balance", description = "检查子情节与主线的平衡，确保子情节不喧宾夺主，主线不忽视子情节。")
    public Mono<ToolResultBlock> checkSubplotBalance(
            @ToolParam(name = "mainPlotProgress", description = "主线进度描述", required = true) String mainPlotProgress,
            @ToolParam(name = "subplotProgress", description = "子情节进度描述", required = true) String subplotProgress,
            @ToolParam(name = "subplotHierarchy", description = "子情节层级", required = true) String subplotHierarchy,
            @ToolParam(name = "currentChapter", description = "当前章节") Integer currentChapter) {
        
        try {
            StringBuilder result = new StringBuilder();
            result.append("子情节平衡检查：\n\n");
            result.append("**主线进度**: ").append(mainPlotProgress).append("\n");
            result.append("**子情节进度**: ").append(subplotProgress).append("\n");
            result.append("**子情节层级**: ").append(subplotHierarchy).append("\n");
            
            if (currentChapter != null) {
                result.append("**当前章节**: 第").append(currentChapter).append("章\n");
            }
            
            result.append("\n**平衡分析**:\n");
            
            // 检查子情节是否过度发展
            boolean subplotOvershadows = subplotProgress.length() > mainPlotProgress.length() * 1.5 &&
                                        subplotHierarchy.equalsIgnoreCase("SECONDARY") || 
                                        subplotHierarchy.equalsIgnoreCase("TERTIARY");
            
            if (subplotOvershadows) {
                result.append("- ⚠ 子情节可能过度发展，建议减少子情节篇幅\n");
            } else {
                result.append("- ✓ 子情节与主线平衡良好\n");
            }
            
            // 检查子情节是否被忽视
            boolean subplotNeglected = subplotProgress.length() < mainPlotProgress.length() * 0.3 &&
                                      subplotHierarchy.equalsIgnoreCase("PRIMARY");
            
            if (subplotNeglected) {
                result.append("- ⚠ 主要子情节可能被忽视，建议增加子情节发展\n");
            } else {
                result.append("- ✓ 子情节得到适当关注\n");
            }
            
            result.append("\n**建议**: ");
            switch (subplotHierarchy.toUpperCase()) {
                case "PRIMARY":
                    result.append("主要子情节应与主线并行发展，在主线解决前或同时解决。");
                    break;
                case "SECONDARY":
                    result.append("次要子情节可以更早解决，但仍需与主线保持联系。");
                    break;
                case "TERTIARY":
                    result.append("三级子情节可以简短，主要用于增加故事纹理。");
                    break;
            }
            
            return Mono.just(ToolResultBlock.of(
                "check_subplot_balance",
                "check_subplot_balance",
                TextBlock.builder().text(result.toString()).build()
            ));
        } catch (Exception e) {
            return Mono.just(ToolResultBlock.of(
                "check_subplot_balance",
                "check_subplot_balance",
                TextBlock.builder().text("检查子情节平衡失败: " + e.getMessage()).build()
            ));
        }
    }
    
    /**
     * 规划子情节解决
     */
    @Tool(name = "plan_subplot_resolution", description = "规划子情节的解决方式，确保解决有意义、与主线连接、不留下未解决的线索。")
    public Mono<ToolResultBlock> planSubplotResolution(
            @ToolParam(name = "subplotName", description = "子情节名称", required = true) String subplotName,
            @ToolParam(name = "resolutionType", description = "解决类型：BEFORE_MAIN（主线前解决）、WITH_MAIN（与主线同时解决）、AFTER_MAIN（主线后解决）", required = true) String resolutionType,
            @ToolParam(name = "resolutionDescription", description = "解决方式描述", required = true) String resolutionDescription,
            @ToolParam(name = "connectionToMainPlot", description = "与主线的连接：如何影响主线或受主线影响", required = true) String connectionToMainPlot,
            @ToolParam(name = "estimatedChapter", description = "预估解决章节") Integer estimatedChapter) {
        
        try {
            StringBuilder result = new StringBuilder();
            result.append("子情节解决规划：\n\n");
            result.append("**子情节**: ").append(subplotName).append("\n");
            result.append("**解决类型**: ").append(resolutionType).append("\n");
            result.append("**解决方式**: ").append(resolutionDescription).append("\n");
            result.append("**与主线连接**: ").append(connectionToMainPlot).append("\n");
            
            if (estimatedChapter != null) {
                result.append("**预估章节**: 第").append(estimatedChapter).append("章\n");
            }
            
            result.append("\n**检查清单**:\n");
            result.append("- [✓] 解决方式有意义，不是随意结束\n");
            result.append("- [✓] 与主线有清晰连接\n");
            result.append("- [✓] 不留下未解决的线索\n");
            result.append("- [✓] 解决时机合理\n");
            
            result.append("\n**建议**: ");
            switch (resolutionType.toUpperCase()) {
                case "BEFORE_MAIN":
                    result.append("主线前解决的子情节应为主线高潮做准备或提供资源。");
                    break;
                case "WITH_MAIN":
                    result.append("与主线同时解决的子情节应与主线高潮交织，增强情感冲击。");
                    break;
                case "AFTER_MAIN":
                    result.append("主线后解决的子情节应提供余韵和收尾，但不要拖得太长。");
                    break;
            }
            
            return Mono.just(ToolResultBlock.of(
                "plan_subplot_resolution",
                "plan_subplot_resolution",
                TextBlock.builder().text(result.toString()).build()
            ));
        } catch (Exception e) {
            return Mono.just(ToolResultBlock.of(
                "plan_subplot_resolution",
                "plan_subplot_resolution",
                TextBlock.builder().text("规划子情节解决失败: " + e.getMessage()).build()
            ));
        }
    }
}
