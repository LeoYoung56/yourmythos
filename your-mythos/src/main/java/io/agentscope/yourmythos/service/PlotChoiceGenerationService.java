package io.agentscope.yourmythos.service;

import io.agentscope.core.ReActAgent;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.MsgRole;
import io.agentscope.core.message.TextBlock;
import io.agentscope.core.memory.InMemoryMemory;
import io.agentscope.core.model.Model;
import io.agentscope.core.tool.Toolkit;
import io.agentscope.yourmythos.agent.PlotAgent;
import io.agentscope.yourmythos.config.ModelConfig;
import io.agentscope.yourmythos.model.PlotChoice;
import io.agentscope.yourmythos.tool.HitlTools;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * 情节选择生成服务
 * 调用PlotAgent生成具体的情节选择选项（PlotAgent整合了原MainPlotAgent的功能）
 */
@Service
public class PlotChoiceGenerationService {
    
    @Autowired
    @Lazy
    private PlotAgent plotAgent;
    
    @Autowired
    private ModelConfig.ModelFactory modelFactory;
    
    @Autowired(required = false)
    private io.agentscope.yourmythos.service.PlotChoiceService plotChoiceService;
    
    @Autowired(required = false)
    private io.agentscope.yourmythos.service.WordCountService wordCountService;
    
    @Autowired(required = false)
    private io.agentscope.yourmythos.hitl.HitlGate hitlGate;
    
    private final Random random = new Random();
    
    // 用于解析模型返回的决策类型
    private static final Pattern DECISION_TYPE_PATTERN = Pattern.compile(
        "decision_type:\\s*(irreversible_point|theme_fork|arc_shape|convergence_strategy|none|不可逆点|主题分叉点|命运曲线转折点|长期收敛策略|普通决策)",
        Pattern.CASE_INSENSITIVE
    );
    
    /**
     * 生成5个选项的旧接口（保持兼容性）
     */
    public Mono<List<String>> generateOptions(String novelId, String context) {
        return generateStructuredOptions(novelId, context)
            .map(options -> options.stream()
                .map(PlotOption::getText)
                .collect(Collectors.toList())
            );
    }

    /**
     * 生成5个选项：
     * - 选项1-3：由PlotAgent生成的具体选项
     * - 选项4：随机重新生成
     * - 选项5：用户自定义输入
     */
    public Mono<List<PlotOption>> generateStructuredOptions(String novelId, String context) {
        // 识别决策类型
        String decisionType = identifyDecisionType(context, null);
        
        // 根据决策类型选择合适的情节类型
        List<PlotChoice.ChoiceType> selectedTypes;
        if ("不可逆点".equals(decisionType)) {
            selectedTypes = selectTypesForIrreversiblePoint();
        } else if ("主题分叉点".equals(decisionType)) {
            selectedTypes = selectTypesForThemeFork();
        } else if ("命运曲线转折点".equals(decisionType)) {
            selectedTypes = selectTypesForArcTurn();
        } else {
            selectedTypes = selectRandomTypes(3);
        }

        ReActAgent agent = plotAgent.createAgent(novelId);
        
        String typesStr = selectedTypes.stream().map(this::getChoiceTypeName).collect(Collectors.joining("、"));
        
        String prompt = String.format(
            "当前剧情上下文：%s\n\n" +
            "根据决策类型【%s】，请为以下三个情节方向生成具体的选项：【%s】。\n\n" +
            "**重要要求**：\n" +
            "1. 必须提供3个具体的剧情走向建议。\n" +
            "2. 每个选项要体现'方向选择'，而不是'细节描述'，字数控制在30-50字。\n" +
            "3. 必须包含引导用户进行选择的提示语。",
            context.length() > 500 ? context.substring(0, 500) + "..." : context,
            decisionType,
            typesStr
        );

        Msg userMsg = Msg.builder()
            .name("User")
            .role(MsgRole.USER)
            .content(TextBlock.builder().text(prompt).build())
            .build();

        // 使用 AgentScope 标准的结构化输出方法
        return agent.call(userMsg, PlotChoiceResponse.class)
            .map(response -> {
                PlotChoiceResponse structuredData = response.getStructuredData(PlotChoiceResponse.class);
                List<PlotOption> options = new ArrayList<>();
                
                if (structuredData != null && structuredData.recommendations != null) {
                    for (int i = 0; i < structuredData.recommendations.size(); i++) {
                        Recommendation rec = structuredData.recommendations.get(i);
                        // 尽量对应回原定的类型
                        String subType = (i < selectedTypes.size()) ? selectedTypes.get(i).name() : PlotChoice.ChoiceType.ADVANCE_PLOT.name();
                        options.add(new PlotOption(rec.text, "RECOMMENDATION", subType));
                    }
                }
                
                // 补齐到3个
                while (options.size() < 3) {
                    PlotChoice.ChoiceType fallbackType = selectedTypes.get(Math.min(options.size(), selectedTypes.size() - 1));
                    options.add(new PlotOption(getDefaultOption(fallbackType), "RECOMMENDATION", fallbackType.name()));
                }
                
                options.add(new PlotOption("随机重新生成", "RANDOM", null));
                options.add(new PlotOption("自定义输入", "CUSTOM", null));
                return options;
            })
            .onErrorReturn(fallbackOptions(selectedTypes));
    }

    /**
     * 结构化输出 DTO 类
     */
    public static class PlotChoiceResponse {
        public String guideText;
        public List<Recommendation> recommendations;
    }

    public static class Recommendation {
        public String text;
    }

    public static class PlotOption {
        private String text;
        private String type; // RECOMMENDATION, RANDOM, CUSTOM
        private String subType; // ChoiceType name

        public PlotOption(String text, String type, String subType) {
            this.text = text;
            this.type = type;
            this.subType = subType;
        }

        public String getText() { return text; }
        public String getType() { return type; }
        public String getSubType() { return subType; }
    }

    private List<PlotOption> fallbackOptions(List<PlotChoice.ChoiceType> types) {
        List<PlotOption> options = new ArrayList<>();
        for (PlotChoice.ChoiceType type : types) {
            options.add(new PlotOption(getDefaultOption(type), "RECOMMENDATION", type.name()));
        }
        while (options.size() < 3) {
            options.add(new PlotOption("继续当前剧情发展", "RECOMMENDATION", PlotChoice.ChoiceType.ADVANCE_PLOT.name()));
        }
        options.add(new PlotOption("随机重新生成", "RANDOM", null));
        options.add(new PlotOption("自定义输入", "CUSTOM", null));
        return options;
    }
    
    /**
     * 为不可逆点选择合适的情节类型
     */
    private List<PlotChoice.ChoiceType> selectTypesForIrreversiblePoint() {
        List<PlotChoice.ChoiceType> types = new ArrayList<>();
        types.add(PlotChoice.ChoiceType.ADVANCE_PLOT);        // 推动剧情
        types.add(PlotChoice.ChoiceType.CONFLICT_ESCALATION); // 冲突升级
        types.add(PlotChoice.ChoiceType.CHARACTER_DEVELOPMENT); // 角色发展
        return types;
    }
    
    /**
     * 为主题分叉点选择合适的情节类型
     */
    private List<PlotChoice.ChoiceType> selectTypesForThemeFork() {
        List<PlotChoice.ChoiceType> types = new ArrayList<>();
        types.add(PlotChoice.ChoiceType.CHARACTER_DEVELOPMENT); // 角色发展
        types.add(PlotChoice.ChoiceType.ADVANCE_PLOT);          // 推动剧情
        types.add(PlotChoice.ChoiceType.SIDE_PLOT);             // 支线剧情
        return types;
    }
    
    /**
     * 为命运曲线转折点选择合适的情节类型
     */
    private List<PlotChoice.ChoiceType> selectTypesForArcTurn() {
        List<PlotChoice.ChoiceType> types = new ArrayList<>();
        types.add(PlotChoice.ChoiceType.CHARACTER_DEVELOPMENT); // 角色发展
        types.add(PlotChoice.ChoiceType.CONFLICT_ESCALATION);   // 冲突升级
        types.add(PlotChoice.ChoiceType.ADVANCE_PLOT);          // 推动剧情
        return types;
    }
    
    /**
     * 随机选择N个不同的类型
     */
    private List<PlotChoice.ChoiceType> selectRandomTypes(int count) {
        PlotChoice.ChoiceType[] allTypes = PlotChoice.ChoiceType.values();
        List<PlotChoice.ChoiceType> selected = new ArrayList<>();
        List<PlotChoice.ChoiceType> available = new ArrayList<>(List.of(allTypes));
        
        // 排除OTHER类型（因为OTHER太通用）
        available.remove(PlotChoice.ChoiceType.OTHER);
        
        for (int i = 0; i < count && !available.isEmpty(); i++) {
            int index = random.nextInt(available.size());
            selected.add(available.remove(index));
        }
        
        return selected;
    }
    
    /**
     * 识别决策类型（不可逆点、主题分叉、命运曲线、长期收敛）
     * 使用模型判断，而不是正则匹配
     * 如果context为null，返回"普通决策"
     */
    private String identifyDecisionType(String context, PlotChoice.ChoiceType type) {
        if (context == null || context.isEmpty()) {
            return "普通决策";
        }
        
        // 使用模型判断决策类型
        return identifyDecisionTypeWithModel(context)
            .onErrorReturn("普通决策")
            .block(java.time.Duration.ofSeconds(10));
    }
    
    /**
     * 使用模型判断决策类型
     */
    private Mono<String> identifyDecisionTypeWithModel(String context) {
        return createDecisionTypeAgent()
            .flatMap(agent -> {
                String prompt = String.format(
                    "请使用assess_hitl_necessity工具判断当前剧情上下文的决策类型。\n\n" +
                    "当前上下文：%s\n\n" +
                    "请调用assess_hitl_necessity工具进行评估，然后根据工具返回的结果判断决策类型。\n" +
                    "决策类型包括：irreversible_point（不可逆点）、theme_fork（主题分叉点）、arc_shape（命运曲线转折点）、convergence_strategy（长期收敛策略）、none（普通决策）。\n" +
                    "请直接返回决策类型的中文名称：不可逆点、主题分叉点、命运曲线转折点、长期收敛策略、或普通决策。",
                    context.length() > 500 ? context.substring(0, 500) + "..." : context
                );
                
                Msg userMsg = Msg.builder()
                    .name("System")
                    .role(MsgRole.USER)
                    .content(TextBlock.builder().text(prompt).build())
                    .build();
                
                return agent.call(userMsg)
                    .map(response -> {
                        String responseText = response.getTextContent();
                        if (responseText == null || responseText.isEmpty()) {
                            return "普通决策";
                        }
                        
                        // 解析模型返回的决策类型
                        Matcher matcher = DECISION_TYPE_PATTERN.matcher(responseText);
                        if (matcher.find()) {
                            String decisionType = matcher.group(1).toLowerCase();
                            
                            // 转换为中文名称
                            switch (decisionType) {
                                case "irreversible_point":
                                case "不可逆点":
                                    return "不可逆点";
                                case "theme_fork":
                                case "主题分叉点":
                                    return "主题分叉点";
                                case "arc_shape":
                                case "命运曲线转折点":
                                    return "命运曲线转折点";
                                case "convergence_strategy":
                                case "长期收敛策略":
                                    return "长期收敛策略";
                                default:
                                    return "普通决策";
                            }
                        }
                        
                        // 如果没有找到结构化结果，尝试从文本中推断
                        String lowerText = responseText.toLowerCase();
                        if (lowerText.contains("不可逆点") || lowerText.contains("irreversible")) {
                            return "不可逆点";
                        } else if (lowerText.contains("主题分叉") || lowerText.contains("theme_fork")) {
                            return "主题分叉点";
                        } else if (lowerText.contains("命运曲线") || lowerText.contains("arc_shape")) {
                            return "命运曲线转折点";
                        } else if (lowerText.contains("长期收敛") || lowerText.contains("convergence")) {
                            return "长期收敛策略";
                        }
                        
                        return "普通决策";
                    })
                    .onErrorReturn("普通决策")
                    .timeout(java.time.Duration.ofSeconds(10))
                    .onErrorReturn("普通决策");
            })
            .onErrorReturn("普通决策");
    }
    
    /**
     * 创建用于决策类型识别的Agent
     */
    private Mono<ReActAgent> createDecisionTypeAgent() {
        return Mono.fromCallable(() -> {
            Toolkit toolkit = new Toolkit();
            // 创建HitlTools实例（用于assess_hitl_necessity工具）
            // 传入临时novelId，因为assess_hitl_necessity不需要这些服务
            HitlTools hitlTools = new HitlTools(
                plotChoiceService, // 可能为null，但assess_hitl_necessity不需要
                wordCountService,   // 可能为null，但assess_hitl_necessity不需要
                this, // PlotChoiceGenerationService - 使用this而不是注入自己
                hitlGate,           // 可能为null，但assess_hitl_necessity不需要
                "temp"              // 临时novelId
            );
            toolkit.registerTool(hitlTools);
            
            Model model = modelFactory.getModel("DecisionTypeAgent", false, false);
            
            return ReActAgent.builder()
                .name("DecisionTypeAgent")
                .sysPrompt("你是一个决策类型识别专家。你的任务是判断当前剧情上下文的决策类型。请使用assess_hitl_necessity工具进行评估，然后根据工具返回的结果给出明确的决策类型。")
                .model(model)
                .toolkit(toolkit)
                .memory(new InMemoryMemory())
                .maxIters(3)
                .build();
        });
    }
    
    /**
     * 获取默认选项（当Agent生成失败时使用）
     */
    private String getDefaultOption(PlotChoice.ChoiceType type) {
        switch (type) {
            case ADD_NEW_CHARACTER:
                return "引入一个新角色，为故事增加新的视角和冲突";
            case ADVANCE_PLOT:
                return "推进主线剧情，揭示关键信息";
            case DESCRIPTIVE_SCENE:
                return "描写环境细节，增强氛围";
            case CHARACTER_DEVELOPMENT:
                return "展现角色成长，打破错误信念";
            case CONFLICT_ESCALATION:
                return "升级外部冲突，增加紧张感";
            case WORLD_BUILDING:
                return "展开世界观设定，增加深度";
            case SIDE_PLOT:
                return "展开支线剧情，丰富故事";
            default:
                return "继续当前剧情发展";
        }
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
