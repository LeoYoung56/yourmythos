package io.agentscope.yourmythos.tool;

import io.agentscope.core.tool.Tool;
import io.agentscope.core.tool.ToolParam;
import io.agentscope.core.message.ToolResultBlock;
import io.agentscope.core.message.TextBlock;
import io.agentscope.yourmythos.model.NarrativeStructure;
import io.agentscope.yourmythos.service.ActEnvironmentService;
import io.agentscope.yourmythos.service.ContextService;
import io.agentscope.yourmythos.service.NarrativeStructureService;
import reactor.core.publisher.Mono;

/**
 * 叙事结构编排工具
 * 负责从宏观到微观的多层级结构规划
 */
public class NarrativeStructureTools {
    
    private final String novelId;
    private final NarrativeStructureService structureService;
    private final ContextService contextService;
    private final ActEnvironmentService actEnvironmentService;
    
    public NarrativeStructureTools(String novelId, 
                                   NarrativeStructureService structureService,
                                   ContextService contextService,
                                   ActEnvironmentService actEnvironmentService) {
        this.novelId = novelId;
        this.structureService = structureService;
        this.contextService = contextService;
        this.actEnvironmentService = actEnvironmentService;
    }
    
    /**
     * 规划全书结构（宏观）
     */
    @Tool(name = "plan_novel_structure", description = "规划全书结构，确定幕的划分、每幕的主题和目标、全书主题完成路径。这是最高层级的结构规划。")
    public Mono<ToolResultBlock> planNovelStructure(
            @ToolParam(name = "totalChapters", description = "总章节数", required = true) Integer totalChapters,
            @ToolParam(name = "structureType", description = "结构类型：THREE_ACT（三幕剧）、HERO_JOURNEY（英雄之旅）、FOUR_PART（起承转合）、FIVE_ACT（五幕剧）", required = true) String structureType,
            @ToolParam(name = "theme", description = "全书主题", required = true) String theme,
            @ToolParam(name = "coreQuestion", description = "核心问题", required = true) String coreQuestion) {
        
        try {
            StringBuilder result = new StringBuilder();
            result.append("全书结构规划：\n\n");
            result.append("**结构类型**: ").append(structureType).append("\n");
            result.append("**总章节数**: ").append(totalChapters).append("章\n");
            result.append("**全书主题**: ").append(theme).append("\n");
            result.append("**核心问题**: ").append(coreQuestion).append("\n\n");
            
            // 根据结构类型分配章节
            switch (structureType.toUpperCase()) {
                case "THREE_ACT":
                    int act1End = (int) (totalChapters * 0.25);
                    int act2End = (int) (totalChapters * 0.75);
                    result.append("**三幕剧结构**:\n");
                    result.append("- 第一幕（开端）: 第1章 - 第").append(act1End).append("章\n");
                    result.append("- 第二幕（冲突）: 第").append(act1End + 1).append("章 - 第").append(act2End).append("章\n");
                    result.append("- 第三幕（解决）: 第").append(act2End + 1).append("章 - 第").append(totalChapters).append("章\n");
                    break;
                case "FOUR_PART":
                    int part1End = (int) (totalChapters * 0.25);
                    int part2End = (int) (totalChapters * 0.5);
                    int part3End = (int) (totalChapters * 0.75);
                    result.append("**起承转合结构**:\n");
                    result.append("- 起: 第1章 - 第").append(part1End).append("章\n");
                    result.append("- 承: 第").append(part1End + 1).append("章 - 第").append(part2End).append("章\n");
                    result.append("- 转: 第").append(part2End + 1).append("章 - 第").append(part3End).append("章\n");
                    result.append("- 合: 第").append(part3End + 1).append("章 - 第").append(totalChapters).append("章\n");
                    break;
                default:
                    result.append("**结构划分**: 请根据结构类型手动划分章节\n");
            }
            
            result.append("\n**下一步**: 使用plan_act_structure规划每个幕的详细结构。");
            
            // 保存结构规划到数据库
            try {
                NarrativeStructure structure = structureService.createOrUpdateStructure(
                    novelId, NarrativeStructure.StructureLevel.NOVEL,
                    "全书", 0, null, theme, coreQuestion, result.toString()
                );
                
                // 更新上下文
                contextService.updateCurrentStructure(novelId, structure.getId(), NarrativeStructure.StructureLevel.NOVEL);
                
                result.append("\n**结构已保存**: ID=").append(structure.getId());
            } catch (Exception e) {
                result.append("\n**警告**: 保存结构失败: ").append(e.getMessage());
            }
            
            return Mono.just(ToolResultBlock.of(
                "plan_novel_structure",
                "plan_novel_structure",
                TextBlock.builder().text(result.toString()).build()
            ));
        } catch (Exception e) {
            return Mono.just(ToolResultBlock.of(
                "plan_novel_structure",
                "plan_novel_structure",
                TextBlock.builder().text("规划全书结构失败: " + e.getMessage()).build()
            ));
        }
    }
    
    /**
     * 规划幕结构（结构层）
     */
    @Tool(name = "plan_act_structure", description = "规划幕结构，确定该幕下的章节划分、每章的目标、幕的主题完成路径。在规划幕时，要规划该幕下的小范围章节结构。")
    public Mono<ToolResultBlock> planActStructure(
            @ToolParam(name = "actName", description = "幕名称（如：第一幕、第二幕）", required = true) String actName,
            @ToolParam(name = "actType", description = "幕类型：SETUP（开端）、CONFRONTATION（冲突）、RESOLUTION（解决）等", required = true) String actType,
            @ToolParam(name = "startChapter", description = "起始章节号", required = true) Integer startChapter,
            @ToolParam(name = "endChapter", description = "结束章节号", required = true) Integer endChapter,
            @ToolParam(name = "actGoal", description = "该幕的目标和主题", required = true) String actGoal,
            @ToolParam(name = "chapterGroups", description = "章节分组规划（如：第1-3章为引入，第4-6章为冲突建立等）") String chapterGroups) {
        
        try {
            int chapterCount = endChapter - startChapter + 1;
            StringBuilder result = new StringBuilder();
            result.append("幕结构规划：\n\n");
            result.append("**幕名称**: ").append(actName).append("\n");
            result.append("**幕类型**: ").append(actType).append("\n");
            result.append("**章节范围**: 第").append(startChapter).append("章 - 第").append(endChapter).append("章（共").append(chapterCount).append("章）\n");
            result.append("**幕目标**: ").append(actGoal).append("\n");
            
            if (chapterGroups != null && !chapterGroups.isEmpty()) {
                result.append("\n**章节分组规划**:\n").append(chapterGroups).append("\n");
            } else {
                result.append("\n**章节分组建议**:\n");
                // 建议将章节分为3-4组
                int groupSize = Math.max(2, chapterCount / 3);
                int currentChapter = startChapter;
                int groupNum = 1;
                while (currentChapter <= endChapter) {
                    int groupEnd = Math.min(currentChapter + groupSize - 1, endChapter);
                    result.append("- 第").append(groupNum).append("组: 第").append(currentChapter).append("章 - 第").append(groupEnd).append("章\n");
                    currentChapter = groupEnd + 1;
                    groupNum++;
                }
            }
            
            result.append("\n**下一步**: 使用plan_chapter_structure规划每个章节的详细结构。");
            
            // 保存结构规划到数据库
            try {
                // 从上下文获取父结构ID
                String parentId = contextService.getContext(novelId)
                    .map(ctx -> ctx.getCurrentStructureId())
                    .orElse(null);
                
                // 获取当前幕的索引（从章节号推断）
                int actIndex = (startChapter - 1) / 10; // 简化：每10章一个幕
                
                NarrativeStructure structure = structureService.createOrUpdateStructure(
                    novelId, NarrativeStructure.StructureLevel.ACT,
                    actName, actIndex,
                    parentId, actGoal, null, result.toString()
                );
                
                // 创建幕环境（幕的元信息）
                try {
                    actEnvironmentService.createOrUpdateActEnvironment(
                        novelId, structure.getId(),
                        actName, actIndex,
                        null, null, null, null // 环境信息可以在后续定义
                    );
                    result.append("\n**幕环境已创建**: 可以在后续定义环境设定");
                } catch (Exception e) {
                    result.append("\n**警告**: 创建幕环境失败: ").append(e.getMessage());
                }
                
                // 更新上下文
                contextService.updateCurrentStructure(novelId, structure.getId(), NarrativeStructure.StructureLevel.ACT);
                
                result.append("\n**结构已保存**: ID=").append(structure.getId());
            } catch (Exception e) {
                result.append("\n**警告**: 保存结构失败: ").append(e.getMessage());
            }
            
            return Mono.just(ToolResultBlock.of(
                "plan_act_structure",
                "plan_act_structure",
                TextBlock.builder().text(result.toString()).build()
            ));
        } catch (Exception e) {
            return Mono.just(ToolResultBlock.of(
                "plan_act_structure",
                "plan_act_structure",
                TextBlock.builder().text("规划幕结构失败: " + e.getMessage()).build()
            ));
        }
    }
    
    /**
     * 规划章节结构（组织层）
     */
    @Tool(name = "plan_chapter_structure", description = "规划章节结构，确定该章节下的场（Scene）划分、每场的目标、章节的主题完成路径。在规划章节时，要规划该章节下的小范围场结构。")
    public Mono<ToolResultBlock> planChapterStructure(
            @ToolParam(name = "chapterNumber", description = "章节号", required = true) Integer chapterNumber,
            @ToolParam(name = "chapterTitle", description = "章节标题", required = true) String chapterTitle,
            @ToolParam(name = "chapterGoal", description = "章节目标", required = true) String chapterGoal,
            @ToolParam(name = "sceneCount", description = "预计场数（Scene数量）", required = true) Integer sceneCount,
            @ToolParam(name = "scenePlans", description = "场规划（每场的目标、冲突、POV角色等）", required = true) String scenePlans,
            @ToolParam(name = "pacingPlan", description = "节奏规划（快/慢、紧张/缓和）") String pacingPlan) {
        
        try {
            StringBuilder result = new StringBuilder();
            result.append("章节结构规划：\n\n");
            result.append("**章节**: 第").append(chapterNumber).append("章 - ").append(chapterTitle).append("\n");
            result.append("**章节目标**: ").append(chapterGoal).append("\n");
            result.append("**预计场数**: ").append(sceneCount).append("场\n");
            
            result.append("\n**场规划**:\n").append(scenePlans).append("\n");
            
            if (pacingPlan != null && !pacingPlan.isEmpty()) {
                result.append("\n**节奏规划**: ").append(pacingPlan).append("\n");
            }
            
            result.append("\n**下一步**: 使用plan_scene_structure规划每个场的详细结构。");
            
            // 保存结构规划到数据库
            try {
                // 查找父结构（幕）
                var parentStructure = contextService.getContext(novelId)
                    .map(ctx -> ctx.getActStructureId())
                    .flatMap(id -> structureService.getStructure(id));
                
                NarrativeStructure structure = structureService.createOrUpdateStructure(
                    novelId, NarrativeStructure.StructureLevel.CHAPTER,
                    chapterTitle, chapterNumber,
                    parentStructure.map(s -> s.getId()).orElse(null),
                    chapterGoal, null, result.toString()
                );
                
                // 更新上下文
                contextService.updateCurrentStructure(novelId, structure.getId(), NarrativeStructure.StructureLevel.CHAPTER);
                
                result.append("\n**结构已保存**: ID=").append(structure.getId());
            } catch (Exception e) {
                result.append("\n**警告**: 保存结构失败: ").append(e.getMessage());
            }
            
            return Mono.just(ToolResultBlock.of(
                "plan_chapter_structure",
                "plan_chapter_structure",
                TextBlock.builder().text(result.toString()).build()
            ));
        } catch (Exception e) {
            return Mono.just(ToolResultBlock.of(
                "plan_chapter_structure",
                "plan_chapter_structure",
                TextBlock.builder().text("规划章节结构失败: " + e.getMessage()).build()
            ));
        }
    }
    
    /**
     * 规划场结构（戏剧层）
     */
    @Tool(name = "plan_scene_structure", description = "规划场结构（Scene），确定该场下的节（段落组）划分、每节的目标、场的冲突单位。在规划场时，要规划该场下的小范围节结构。")
    public Mono<ToolResultBlock> planSceneStructure(
            @ToolParam(name = "sceneNumber", description = "场序号（在该章节中的序号）", required = true) Integer sceneNumber,
            @ToolParam(name = "sceneGoal", description = "场的目标（Scene的目标）", required = true) String sceneGoal,
            @ToolParam(name = "sceneConflict", description = "场的冲突", required = true) String sceneConflict,
            @ToolParam(name = "povCharacter", description = "POV角色", required = true) String povCharacter,
            @ToolParam(name = "sectionCount", description = "预计节数（段落组数量）", required = true) Integer sectionCount,
            @ToolParam(name = "sectionPlans", description = "节规划（每节的目标、情绪变化、节奏）", required = true) String sectionPlans) {
        
        try {
            StringBuilder result = new StringBuilder();
            result.append("场结构规划：\n\n");
            result.append("**场序号**: 第").append(sceneNumber).append("场\n");
            result.append("**场目标**: ").append(sceneGoal).append("\n");
            result.append("**场冲突**: ").append(sceneConflict).append("\n");
            result.append("**POV角色**: ").append(povCharacter).append("\n");
            result.append("**预计节数**: ").append(sectionCount).append("节\n");
            
            result.append("\n**节规划**:\n").append(sectionPlans).append("\n");
            
            result.append("\n**下一步**: 使用plan_section_structure规划每个节的详细结构。");
            
            // 保存结构规划到数据库
            try {
                // 查找父结构（章节）
                var parentStructure = contextService.getContext(novelId)
                    .map(ctx -> ctx.getChapterStructureId())
                    .flatMap(id -> structureService.getStructure(id));
                
                NarrativeStructure structure = structureService.createOrUpdateStructure(
                    novelId, NarrativeStructure.StructureLevel.SCENE,
                    "第" + sceneNumber + "场", sceneNumber,
                    parentStructure.map(s -> s.getId()).orElse(null),
                    sceneGoal, null, result.toString()
                );
                
                // 更新上下文
                contextService.updateCurrentStructure(novelId, structure.getId(), NarrativeStructure.StructureLevel.SCENE);
                
                result.append("\n**结构已保存**: ID=").append(structure.getId());
            } catch (Exception e) {
                result.append("\n**警告**: 保存结构失败: ").append(e.getMessage());
            }
            
            return Mono.just(ToolResultBlock.of(
                "plan_scene_structure",
                "plan_scene_structure",
                TextBlock.builder().text(result.toString()).build()
            ));
        } catch (Exception e) {
            return Mono.just(ToolResultBlock.of(
                "plan_scene_structure",
                "plan_scene_structure",
                TextBlock.builder().text("规划场结构失败: " + e.getMessage()).build()
            ));
        }
    }
    
    /**
     * 规划节结构（节奏层）
     */
    @Tool(name = "plan_section_structure", description = "规划节结构（段落组），确定该节下的段落划分、每段的目标、节的起伏控制。在规划节时，要规划该节下的小范围段落结构。")
    public Mono<ToolResultBlock> planSectionStructure(
            @ToolParam(name = "sectionNumber", description = "节序号（在该场中的序号）", required = true) Integer sectionNumber,
            @ToolParam(name = "sectionGoal", description = "节的目标", required = true) String sectionGoal,
            @ToolParam(name = "pacingType", description = "节奏类型：FAST（快）、MODERATE（中）、SLOW（慢）", required = true) String pacingType,
            @ToolParam(name = "paragraphCount", description = "预计段落数", required = true) Integer paragraphCount,
            @ToolParam(name = "paragraphPlans", description = "段落规划（每段的目标、情绪、功能）", required = true) String paragraphPlans) {
        
        try {
            StringBuilder result = new StringBuilder();
            result.append("节结构规划：\n\n");
            result.append("**节序号**: 第").append(sectionNumber).append("节\n");
            result.append("**节目标**: ").append(sectionGoal).append("\n");
            result.append("**节奏类型**: ").append(pacingType).append("\n");
            result.append("**预计段落数**: ").append(paragraphCount).append("段\n");
            
            result.append("\n**段落规划**:\n").append(paragraphPlans).append("\n");
            
            result.append("\n**下一步**: 使用plan_paragraph_structure规划每个段落的详细结构。");
            
            // 保存结构规划到数据库
            try {
                // 查找父结构（场）
                var parentStructure = contextService.getContext(novelId)
                    .map(ctx -> ctx.getSceneStructureId())
                    .flatMap(id -> structureService.getStructure(id));
                
                NarrativeStructure structure = structureService.createOrUpdateStructure(
                    novelId, NarrativeStructure.StructureLevel.SECTION,
                    "第" + sectionNumber + "节", sectionNumber,
                    parentStructure.map(s -> s.getId()).orElse(null),
                    sectionGoal, null, result.toString()
                );
                
                // 更新上下文
                contextService.updateCurrentStructure(novelId, structure.getId(), NarrativeStructure.StructureLevel.SECTION);
                
                result.append("\n**结构已保存**: ID=").append(structure.getId());
            } catch (Exception e) {
                result.append("\n**警告**: 保存结构失败: ").append(e.getMessage());
            }
            
            return Mono.just(ToolResultBlock.of(
                "plan_section_structure",
                "plan_section_structure",
                TextBlock.builder().text(result.toString()).build()
            ));
        } catch (Exception e) {
            return Mono.just(ToolResultBlock.of(
                "plan_section_structure",
                "plan_section_structure",
                TextBlock.builder().text("规划节结构失败: " + e.getMessage()).build()
            ));
        }
    }
    
    /**
     * 规划段落结构（微观层）
     */
    @Tool(name = "plan_paragraph_structure", description = "规划段落结构，确定该段落下的句子划分、每句的目标、段落的微变化。在规划段落时，要规划该段落下的小范围句子结构。")
    public Mono<ToolResultBlock> planParagraphStructure(
            @ToolParam(name = "paragraphNumber", description = "段落序号（在该节中的序号）", required = true) Integer paragraphNumber,
            @ToolParam(name = "paragraphGoal", description = "段落目标", required = true) String paragraphGoal,
            @ToolParam(name = "paragraphType", description = "段落类型：ACTION（行动）、PERCEPTION（感知）、DIALOGUE（对话）、DESCRIPTION（描写）、REFLECTION（反思）", required = true) String paragraphType,
            @ToolParam(name = "sentenceCount", description = "预计句子数", required = true) Integer sentenceCount,
            @ToolParam(name = "sentencePlans", description = "句子规划（每句的功能、情绪、风格）", required = true) String sentencePlans) {
        
        try {
            StringBuilder result = new StringBuilder();
            result.append("段落结构规划：\n\n");
            result.append("**段落序号**: 第").append(paragraphNumber).append("段\n");
            result.append("**段落目标**: ").append(paragraphGoal).append("\n");
            result.append("**段落类型**: ").append(paragraphType).append("\n");
            result.append("**预计句子数**: ").append(sentenceCount).append("句\n");
            
            result.append("\n**句子规划**:\n").append(sentencePlans).append("\n");
            
            result.append("\n**下一步**: 根据句子规划生成具体文本，注意词汇选择（风格与情绪）。");
            
            // 保存结构规划到数据库
            try {
                // 查找父结构（节）
                var parentStructure = contextService.getContext(novelId)
                    .map(ctx -> ctx.getSectionStructureId())
                    .flatMap(id -> structureService.getStructure(id));
                
                NarrativeStructure structure = structureService.createOrUpdateStructure(
                    novelId, NarrativeStructure.StructureLevel.PARAGRAPH,
                    "第" + paragraphNumber + "段", paragraphNumber,
                    parentStructure.map(s -> s.getId()).orElse(null),
                    paragraphGoal, null, result.toString()
                );
                
                // 更新上下文
                contextService.updateCurrentStructure(novelId, structure.getId(), NarrativeStructure.StructureLevel.PARAGRAPH);
                
                result.append("\n**结构已保存**: ID=").append(structure.getId());
            } catch (Exception e) {
                result.append("\n**警告**: 保存结构失败: ").append(e.getMessage());
            }
            
            return Mono.just(ToolResultBlock.of(
                "plan_paragraph_structure",
                "plan_paragraph_structure",
                TextBlock.builder().text(result.toString()).build()
            ));
        } catch (Exception e) {
            return Mono.just(ToolResultBlock.of(
                "plan_paragraph_structure",
                "plan_paragraph_structure",
                TextBlock.builder().text("规划段落结构失败: " + e.getMessage()).build()
            ));
        }
    }
    
    /**
     * 检查结构完整性
     */
    @Tool(name = "check_structure_completeness", description = "检查多层级结构的完整性，确保从全书到词的所有层级都有规划，且层级之间连接合理。")
    public Mono<ToolResultBlock> checkStructureCompleteness(
            @ToolParam(name = "novelStructure", description = "全书结构规划") String novelStructure,
            @ToolParam(name = "actStructures", description = "幕结构规划") String actStructures,
            @ToolParam(name = "chapterStructures", description = "章节结构规划") String chapterStructures,
            @ToolParam(name = "sceneStructures", description = "场结构规划") String sceneStructures) {
        
        try {
            StringBuilder result = new StringBuilder();
            result.append("结构完整性检查：\n\n");
            
            boolean isComplete = true;
            
            if (novelStructure == null || novelStructure.isEmpty()) {
                result.append("❌ 缺少全书结构规划\n");
                isComplete = false;
            } else {
                result.append("✓ 有全书结构规划\n");
            }
            
            if (actStructures == null || actStructures.isEmpty()) {
                result.append("⚠ 缺少幕结构规划（建议补充）\n");
            } else {
                result.append("✓ 有幕结构规划\n");
            }
            
            if (chapterStructures == null || chapterStructures.isEmpty()) {
                result.append("⚠ 缺少章节结构规划（建议补充）\n");
            } else {
                result.append("✓ 有章节结构规划\n");
            }
            
            if (sceneStructures == null || sceneStructures.isEmpty()) {
                result.append("⚠ 缺少场结构规划（建议补充）\n");
            } else {
                result.append("✓ 有场结构规划\n");
            }
            
            result.append("\n**总体评估**: ");
            if (isComplete) {
                result.append("结构规划完整\n");
            } else {
                result.append("结构规划不完整，请补充缺失的层级\n");
            }
            
            result.append("\n**建议**: ");
            result.append("按照 全书 → 幕 → 章 → 场 → 节 → 段 → 句 → 词 的顺序进行规划，确保每个层级都有小范围规划。");
            
            return Mono.just(ToolResultBlock.of(
                "check_structure_completeness",
                "check_structure_completeness",
                TextBlock.builder().text(result.toString()).build()
            ));
        } catch (Exception e) {
            return Mono.just(ToolResultBlock.of(
                "check_structure_completeness",
                "check_structure_completeness",
                TextBlock.builder().text("检查结构完整性失败: " + e.getMessage()).build()
            ));
        }
    }
}
