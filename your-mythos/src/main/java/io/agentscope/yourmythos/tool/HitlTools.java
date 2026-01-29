package io.agentscope.yourmythos.tool;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.agentscope.core.tool.Tool;
import io.agentscope.core.tool.ToolParam;
import io.agentscope.core.message.ToolResultBlock;
import io.agentscope.core.message.TextBlock;
import io.agentscope.yourmythos.hitl.HitlGate;
import io.agentscope.yourmythos.hitl.RiskSignal;
import io.agentscope.yourmythos.model.PlotChoice;
import io.agentscope.yourmythos.service.PlotChoiceGenerationService;
import io.agentscope.yourmythos.service.PlotChoiceService;
import io.agentscope.yourmythos.service.WordCountService;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.Random;
import java.util.stream.Collectors;

/**
 * HITL工具集
 * 合并了情节选择、风险信号和HITL决策判断功能
 */
public class HitlTools {
    
    private final PlotChoiceService choiceService;
    private final WordCountService wordCountService;
    private final PlotChoiceGenerationService generationService;
    @SuppressWarnings("unused")
    private final HitlGate hitlGate; // 保留用于未来扩展
    private final String novelId;
    private final Random random = new Random();
    private final ObjectMapper objectMapper = new ObjectMapper();
    
    public HitlTools(PlotChoiceService choiceService,
                    WordCountService wordCountService,
                    PlotChoiceGenerationService generationService,
                    HitlGate hitlGate,
                    String novelId) {
        this.choiceService = choiceService;
        this.wordCountService = wordCountService;
        this.generationService = generationService;
        this.hitlGate = hitlGate;
        this.novelId = novelId != null ? novelId : "temp";
    }
    
    // ========== 情节选择工具 ==========
    
    @Tool(name = "generate_plot_choices", description = "生成情节选择选项，用于HITL时让用户选择下一步情节方向。**每一章生成主线前都必须调用此工具**。选项1-3由PlotAgent根据随机类型生成具体内容，选项4是随机重新生成，选项5是用户自定义输入")
    public Mono<ToolResultBlock> generatePlotChoices(
            @ToolParam(name = "context", description = "当前剧情上下文，包括当前章节号和已完成的章节情况", required = true) String context) {
        
        if (generationService == null || choiceService == null || wordCountService == null) {
            return Mono.just(ToolResultBlock.of(
                "generate_plot_choices",
                "generate_plot_choices",
                TextBlock.builder().text("错误：generate_plot_choices工具需要完整的服务依赖").build()
            ));
        }
        
        try {
            // 随机选择一个类型作为主要类型（用于记录）
            PlotChoice.ChoiceType mainType = selectRandomType();
            
            // 调用生成服务生成结构化选项
            return generationService.generateStructuredOptions(novelId, context)
                .flatMap(structuredOptions -> {
                    // 生成提示
                    String prompt = generatePrompt(mainType, context);
                    
                    // 提取选项文本
                    List<String> options = structuredOptions.stream()
                        .map(PlotChoiceGenerationService.PlotOption::getText)
                        .collect(Collectors.toList());
                    
                    // 序列化元数据
                    String metadata = null;
                    try {
                        metadata = objectMapper.writeValueAsString(structuredOptions);
                    } catch (Exception e) {
                        e.printStackTrace();
                    }
                    
                    // 创建选择记录
                    PlotChoice choice = choiceService.createChoice(novelId, mainType, prompt, options, metadata);
                    
                    StringBuilder result = new StringBuilder();
                    result.append("情节选择已生成！\n\n");
                    result.append("当前字数：").append(wordCountService.getTotalWordCount(novelId)).append("字\n\n");
                    result.append("提示：").append(prompt).append("\n\n");
                    result.append("选项（由PlotAgent生成）：\n");
                    for (int i = 0; i < options.size(); i++) {
                        result.append((i + 1)).append(". ").append(options.get(i)).append("\n");
                    }
                    result.append("\n");
                    result.append("请等待用户选择...\n");
                    result.append("选择ID：").append(choice.getId()).append("\n");
                    
                    return Mono.just(ToolResultBlock.of(
                        "generate_plot_choices",
                        "generate_plot_choices",
                        TextBlock.builder().text(result.toString()).build()
                    ));
                })
                .onErrorResume(e -> Mono.just(ToolResultBlock.of(
                    "generate_plot_choices",
                    "generate_plot_choices",
                    TextBlock.builder().text("生成情节选择失败: " + e.getMessage()).build()
                )));
        } catch (Exception e) {
            return Mono.just(ToolResultBlock.of(
                "generate_plot_choices",
                "generate_plot_choices",
                TextBlock.builder().text("生成情节选择失败: " + e.getMessage()).build()
            ));
        }
    }
    
    @Tool(name = "get_pending_choice", description = "获取待处理的情节选择。如果用户还没有做出选择，返回待处理的选择信息；如果用户已经做出选择，返回空")
    public Mono<ToolResultBlock> getPendingChoice() {
        if (choiceService == null) {
            return Mono.just(ToolResultBlock.of(
                "get_pending_choice",
                "get_pending_choice",
                TextBlock.builder().text("错误：get_pending_choice工具需要PlotChoiceService依赖").build()
            ));
        }
        
        try {
            var choiceOpt = choiceService.getPendingChoice(novelId);
            if (choiceOpt.isEmpty()) {
                return Mono.just(ToolResultBlock.of(
                    "get_pending_choice",
                    "get_pending_choice",
                    TextBlock.builder().text("没有待处理的情节选择").build()
                ));
            }
            
            PlotChoice choice = choiceOpt.get();
            StringBuilder result = new StringBuilder();
            result.append("待处理的情节选择：\n\n");
            result.append("选择ID：").append(choice.getId()).append("\n");
            result.append("类型：").append(getChoiceTypeName(choice.getChoiceType())).append("\n");
            result.append("提示：").append(choice.getPrompt()).append("\n\n");
            result.append("选项：\n");
            for (int i = 0; i < choice.getOptions().size(); i++) {
                result.append((i + 1)).append(". ").append(choice.getOptions().get(i)).append("\n");
            }
            result.append("\n请等待用户选择...");
            
            return Mono.just(ToolResultBlock.of(
                "get_pending_choice",
                "get_pending_choice",
                TextBlock.builder().text(result.toString()).build()
            ));
        } catch (Exception e) {
            return Mono.just(ToolResultBlock.of(
                "get_pending_choice",
                "get_pending_choice",
                TextBlock.builder().text("获取待处理选择失败: " + e.getMessage()).build()
            ));
        }
    }
    
    @Tool(name = "get_selected_choice", description = "获取用户已选择的情节选择。调用此工具可以获取用户的选择结果，然后根据选择继续生成。如果用户还没有做出选择，返回空")
    public Mono<ToolResultBlock> getSelectedChoice() {
        if (choiceService == null) {
            return Mono.just(ToolResultBlock.of(
                "get_selected_choice",
                "get_selected_choice",
                TextBlock.builder().text("错误：get_selected_choice工具需要PlotChoiceService依赖").build()
            ));
        }
        
        try {
            // 查找最近的选择（已选择但未应用的）
            var choices = choiceService.getChoicesByNovel(novelId);
            PlotChoice selectedChoice = null;
            
            // 查找最近的选择（状态为SELECTED）
            for (PlotChoice choice : choices) {
                if (choice.getStatus() == PlotChoice.ChoiceStatus.SELECTED && 
                    (selectedChoice == null || choice.getCreatedAt().isAfter(selectedChoice.getCreatedAt()))) {
                    selectedChoice = choice;
                }
            }
            
            if (selectedChoice == null) {
                return Mono.just(ToolResultBlock.of(
                    "get_selected_choice",
                    "get_selected_choice",
                    TextBlock.builder().text("用户还没有做出选择，请继续等待或调用get_pending_choice查看待处理的选择").build()
                ));
            }
            
            StringBuilder result = new StringBuilder();
            result.append("用户已做出选择：\n\n");
            result.append("选择ID：").append(selectedChoice.getId()).append("\n");
            result.append("类型：").append(getChoiceTypeName(selectedChoice.getChoiceType())).append("\n");
            result.append("提示：").append(selectedChoice.getPrompt()).append("\n\n");
            result.append("用户选择的选项：").append(selectedChoice.getSelectedOption() + 1).append("\n");
            
            if (selectedChoice.getSelectedOption() < selectedChoice.getOptions().size()) {
                result.append("选择内容：").append(selectedChoice.getOptions().get(selectedChoice.getSelectedOption())).append("\n");
            }
            
            if (selectedChoice.getCustomInput() != null && !selectedChoice.getCustomInput().isEmpty()) {
                result.append("自定义输入：").append(selectedChoice.getCustomInput()).append("\n");
            }
            
            result.append("\n请根据用户的选择继续生成剧情内容。");
            
            // 标记为已应用
            choiceService.markAsApplied(selectedChoice.getId());
            
            return Mono.just(ToolResultBlock.of(
                "get_selected_choice",
                "get_selected_choice",
                TextBlock.builder().text(result.toString()).build()
            ));
        } catch (Exception e) {
            return Mono.just(ToolResultBlock.of(
                "get_selected_choice",
                "get_selected_choice",
                TextBlock.builder().text("获取已选择失败: " + e.getMessage()).build()
            ));
        }
    }
    
    // ========== 风险信号工具 ==========
    
    @Tool(name = "emit_risk_signal", description = "发射风险信号。当检测到需要人工干预的情况（如不可逆事件、引入新角色/物品、主题偏离等）时使用。信号会被HITLGate管理，决定是否触发HITL。")
    public Mono<ToolResultBlock> emitRiskSignal(
            @ToolParam(name = "risk_type", description = "风险类型：IRREVERSIBLE_EVENT_DETECTED（不可逆事件）、NEW_ENTITY_DETECTED（引入新实体：角色/物品/地点）、THEME_DIVERGENCE_DETECTED（主题偏离）、CHARACTER_ARC_VIOLATION（角色弧线违反）、CAUSALITY_BREAK（因果链断裂）、POV_VIOLATION（POV违规）、STRUCTURE_VIOLATION（结构违规）、CONSISTENCY_VIOLATION（一致性违反）", required = true) String riskType,
            @ToolParam(name = "description", description = "详细描述，例如：'计划引入新角色：神秘老者'或'检测到角色死亡风险'", required = true) String description,
            @ToolParam(name = "context", description = "相关上下文，如当前剧情摘要或实体属性建议", required = false) String context,
            @ToolParam(name = "suggested_level", description = "建议的HITL级别：STRONG（必须HITL）、MEDIUM（应该HITL）、WEAK（可选HITL）", required = false) String suggestedLevel) {
        
        try {
            // 解析风险类型
            RiskSignal.RiskType type;
            try {
                type = RiskSignal.RiskType.valueOf(riskType.toUpperCase());
            } catch (IllegalArgumentException e) {
                return Mono.just(ToolResultBlock.of(
                    "emit_risk_signal",
                    "emit_risk_signal",
                    TextBlock.builder().text("错误：无效的风险类型: " + riskType).build()
                ));
            }
            
            // 解析HITL级别
            HitlGate.HitlLevel level = HitlGate.HitlLevel.MEDIUM; // 默认MEDIUM
            if (suggestedLevel != null && !suggestedLevel.isEmpty()) {
                try {
                    level = HitlGate.HitlLevel.valueOf(suggestedLevel.toUpperCase());
                } catch (IllegalArgumentException e) {
                    // 使用默认值
                }
            }
            
            // 根据风险类型自动调整级别
            if (type == RiskSignal.RiskType.IRREVERSIBLE_EVENT_DETECTED ||
                type == RiskSignal.RiskType.NEW_ENTITY_DETECTED) {
                level = HitlGate.HitlLevel.STRONG; // 新实体和不可逆事件必须触发
            }
            
            // 创建风险信号（虽然当前不直接使用，但保留用于未来扩展）
            @SuppressWarnings("unused")
            RiskSignal signal = new RiskSignal(type, description, context != null ? context : "", level);
            
            String result = String.format(
                "风险信号已发出：\n" +
                "- 类型：%s\n" +
                "- 描述：%s\n" +
                "- 建议级别：%s\n\n" +
                "系统正在处理此信号，可能会触发人工介入（受频率控制）。请继续后续操作或等待系统响应。",
                type, description, level
            );
            
            return Mono.just(ToolResultBlock.of(
                "emit_risk_signal",
                "emit_risk_signal",
                TextBlock.builder().text(result).build()
            ));
        } catch (Exception e) {
            return Mono.just(ToolResultBlock.of(
                "emit_risk_signal",
                "emit_risk_signal",
                TextBlock.builder().text("发射风险信号失败: " + e.getMessage()).build()
            ));
        }
    }
    
    // ========== HITL决策工具 ==========
    
    @Tool(name = "assess_hitl_necessity", description = "判断当前节点是否为需要HITL的'作者意志决策点'。根据上下文和当前内容，判断是否属于4类必须HITL的决策：1)不可逆点（角色死亡/背叛/真相揭露/关系变化）2)主题/价值观分叉点 3)主角命运曲线转折点 4)多分支长期收敛策略。返回是否需要HITL、决策类型、置信度等信息。")
    public Mono<ToolResultBlock> assessHitlNecessity(
            @ToolParam(name = "context", description = "当前剧情上下文，包括当前章节、已完成章节、角色状态等", required = true) String context,
            @ToolParam(name = "current_content", description = "当前生成的内容（最后一段或句子）", required = true) String currentContent,
            @ToolParam(name = "decision_type", description = "决策类型（可选）：irreversible_point（不可逆点）, theme_fork（主题分叉）, arc_shape（命运曲线）, convergence_strategy（长期收敛）", required = false) String decisionType) {
        
        try {
            // 构建判断提示
            StringBuilder assessment = new StringBuilder();
            assessment.append("## HITL必要性评估\n\n");
            assessment.append("**当前上下文**: ").append(context.length() > 200 ? context.substring(0, 200) + "..." : context).append("\n\n");
            assessment.append("**当前内容**: ").append(currentContent).append("\n\n");
            
            if (decisionType != null && !decisionType.isEmpty()) {
                assessment.append("**指定决策类型**: ").append(decisionType).append("\n\n");
            }
            
            assessment.append("**评估标准**:\n");
            assessment.append("1. 是否为不可逆点（角色死亡/背叛/真相揭露/关系变化）？\n");
            assessment.append("2. 是否为主题/价值观分叉点（复仇vs放下、代价vs光明）？\n");
            assessment.append("3. 是否为主角命运曲线转折点（悲剧/英雄旅程/反英雄堕落）？\n");
            assessment.append("4. 是否为多分支长期收敛策略点（3-5章整体方向）？\n\n");
            
            assessment.append("**判断结果**:\n");
            assessment.append("请根据上述标准判断是否需要HITL。如果属于以上4类之一，返回需要HITL；否则返回不需要HITL。\n");
            assessment.append("同时提供：决策类型、置信度（0.0-1.0）、推荐触发时机。\n\n");
            
            assessment.append("**输出格式**:\n");
            assessment.append("- needs_hitl: true/false\n");
            assessment.append("- decision_type: irreversible_point/theme_fork/arc_shape/convergence_strategy/none\n");
            assessment.append("- confidence: 0.0-1.0\n");
            assessment.append("- recommendation: 推荐触发时机说明\n");
            assessment.append("- reasoning: 判断理由\n");
            
            return Mono.just(ToolResultBlock.of(
                "assess_hitl_necessity",
                "assess_hitl_necessity",
                TextBlock.builder().text(assessment.toString()).build()
            ));
        } catch (Exception e) {
            return Mono.just(ToolResultBlock.of(
                "assess_hitl_necessity",
                "assess_hitl_necessity",
                TextBlock.builder().text("评估HITL必要性失败: " + e.getMessage()).build()
            ));
        }
    }
    
    // ========== 辅助方法 ==========
    
    private PlotChoice.ChoiceType selectRandomType() {
        PlotChoice.ChoiceType[] allTypes = PlotChoice.ChoiceType.values();
        // 排除OTHER类型
        PlotChoice.ChoiceType[] validTypes = new PlotChoice.ChoiceType[allTypes.length - 1];
        int index = 0;
        for (PlotChoice.ChoiceType type : allTypes) {
            if (type != PlotChoice.ChoiceType.OTHER) {
                validTypes[index++] = type;
            }
        }
        return validTypes[random.nextInt(validTypes.length)];
    }
    
    private String generatePrompt(PlotChoice.ChoiceType type, String context) {
        String typeName = getChoiceTypeName(type);
        // 提取章节信息（如果context中包含章节号）
        String chapterInfo = "";
        if (context != null && (context.contains("第") && context.contains("章"))) {
            // 尝试提取章节信息
            java.util.regex.Pattern pattern = java.util.regex.Pattern.compile("第[\\d一二三四五六七八九十]+章");
            java.util.regex.Matcher matcher = pattern.matcher(context);
            if (matcher.find()) {
                chapterInfo = matcher.group() + " ";
            }
        }
        return String.format("%s当前剧情：%s\n\n请选择下一步情节方向（%s）：", 
            chapterInfo,
            context != null && context.length() > 200 ? context.substring(0, 200) + "..." : (context != null ? context : ""),
            typeName);
    }
    
    private String getChoiceTypeName(PlotChoice.ChoiceType type) {
        switch (type) {
            case ADD_NEW_CHARACTER: return "加入新人物";
            case ADVANCE_PLOT: return "推动剧情";
            case DESCRIPTIVE_SCENE: return "普通描写";
            case CHARACTER_DEVELOPMENT: return "角色发展";
            case CONFLICT_ESCALATION: return "冲突升级";
            case WORLD_BUILDING: return "世界观建设";
            case SIDE_PLOT: return "支线剧情";
            default: return "其他";
        }
    }
}
