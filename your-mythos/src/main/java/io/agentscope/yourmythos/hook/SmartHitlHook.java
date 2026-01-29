package io.agentscope.yourmythos.hook;

import io.agentscope.core.ReActAgent;
import io.agentscope.core.hook.Hook;
import io.agentscope.core.hook.HookEvent;
import io.agentscope.core.hook.PostReasoningEvent;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.MsgRole;
import io.agentscope.core.message.TextBlock;
import io.agentscope.core.message.ToolUseBlock;
import io.agentscope.core.memory.InMemoryMemory;
import io.agentscope.core.model.Model;
import io.agentscope.core.tool.Toolkit;
import io.agentscope.yourmythos.config.HitlConfig;
import io.agentscope.yourmythos.config.ModelConfig;
import io.agentscope.yourmythos.model.PlotChoice;
import io.agentscope.yourmythos.service.ContextService;
import io.agentscope.yourmythos.service.PlotChoiceService;
import io.agentscope.yourmythos.service.WordCountService;
import io.agentscope.yourmythos.tool.HitlTools;
import io.agentscope.yourmythos.hitl.HitlGate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * SmartHitlHook - 智能HITL Hook
 * 实现模型判断+规则并行的触发逻辑
 * 
 * 规则触发：
 * - 每章规划主线前强制触发（已有，需确保）
 * - 累计X字未触发HITL时，在合适的节点暂停
 * 
 * 模型判断：
 * - 调用HITLDecisionSkill判断是否为"作者意志决策点"
 * - 结合规则和模型判断，决定是否触发HITL
 * 
 * 节点识别：
 * - 识别不可逆点、主题分叉点、命运曲线转折点
 * - 在合适的节点暂停，而不是随机暂停
 */
@Component
public class SmartHitlHook implements Hook {
    
    @Autowired
    private HitlConfig hitlConfig;
    
    @Autowired
    private WordCountService wordCountService;
    
    @Autowired
    private PlotChoiceService choiceService;
    
    @Autowired
    private ContextService contextService;
    
    @Autowired
    private ModelConfig.ModelFactory modelFactory;
    
    // 存储每个Agent实例对应的novelId
    private final ConcurrentMap<String, String> agentNovelIdMap = new ConcurrentHashMap<>();
    
    // 存储每个小说的上次HITL字数
    private final ConcurrentMap<String, Integer> lastHitlWordCount = new ConcurrentHashMap<>();
    
    // 用于解析模型返回的结构化结果
    private static final Pattern NEEDS_HITL_PATTERN = Pattern.compile("needs_hitl:\\s*(true|false)", Pattern.CASE_INSENSITIVE);
    private static final Pattern CONFIDENCE_PATTERN = Pattern.compile("confidence:\\s*([0-9.]+)", Pattern.CASE_INSENSITIVE);
    
    @Override
    public <T extends HookEvent> Mono<T> onEvent(final T event) {
        if (!hitlConfig.isEnabled()) {
            return Mono.just(event);
        }
        
        if (event instanceof PostReasoningEvent e) {
            final PostReasoningEvent finalE = e;
            final T finalEvent = event;
            Msg reasoningMsg = e.getReasoningMessage();
            List<ToolUseBlock> toolCalls = reasoningMsg.getContentBlocks(ToolUseBlock.class);
            
            // 提取novelId
            String novelId = extractNovelId(reasoningMsg);
            if (novelId == null) {
                return Mono.just(event);
            }
            
            // 检查是否需要触发HITL
            return shouldTriggerHitl(novelId, toolCalls, reasoningMsg)
                .flatMap(shouldTrigger -> {
                    if (shouldTrigger) {
                        // 暂停Agent，等待用户选择
                        finalE.stopAgent();
                    }
                    return Mono.just(finalEvent);
                });
        }
        
        return Mono.just(event);
    }
    
    @Autowired
    private io.agentscope.yourmythos.hitl.HitlGate hitlGate;
    
    /**
     * 判断是否应该触发HITL
     * 结合规则和模型判断
     * 
     * @param novelId 小说ID
     * @param toolCalls 工具调用列表
     * @param reasoningMsg 推理消息
     * @return 是否应该触发HITL
     */
    public Mono<Boolean> shouldTriggerHitl(String novelId, List<ToolUseBlock> toolCalls, Msg reasoningMsg) {
        // 检查是否有待处理的选择
        if (choiceService.getPendingChoice(novelId).isPresent()) {
            return Mono.just(false); // 已有待处理选择，不重复触发
        }
        
        // 规则0：主动风险信号触发
        if (shouldTriggerOnRiskSignal(novelId, toolCalls)) {
            return Mono.just(true);
        }
        
        // 规则1：每章规划主线前强制触发
        if (shouldForceTriggerOnChapterPlanning(toolCalls)) {
            return Mono.just(true);
        }
        
        // 规则2：累计X字未触发HITL时，在合适的节点暂停
        int currentWordCount = wordCountService.getTotalWordCount(novelId);
        int lastHitlCount = lastHitlWordCount.computeIfAbsent(novelId, 
            id -> getLastHitlWordCountFromDb(id));
        int wordsSinceLastHitl = currentWordCount - lastHitlCount;
        
        // 检查是否达到最小字数要求
        if (wordsSinceLastHitl < hitlConfig.getMinWordsBeforeHitl()) {
            return Mono.just(false);
        }
        
        // 如果达到字数阈值，使用模型判断是否为合适的节点
        return assessHitlNode(novelId, reasoningMsg)
            .map(needsHitl -> {
                if (needsHitl) {
                    // 更新上次HITL字数
                    lastHitlWordCount.put(novelId, currentWordCount);
                }
                return needsHitl;
            });
    }
    
    /**
     * 检查是否应该基于风险信号触发HITL
     */
    private boolean shouldTriggerOnRiskSignal(String novelId, List<ToolUseBlock> toolCalls) {
        for (ToolUseBlock toolCall : toolCalls) {
            if ("emit_risk_signal".equals(toolCall.getName())) {
                // 如果Agent决定发射风险信号，我们直接在这里模拟提交给HitlGate并判断是否需要立即停止
                // 这样可以避免工具调用后再停止带来的延迟
                try {
                    java.util.Map<String, Object> input = toolCall.getInput();
                    
                    String riskType = input.get("risk_type") != null ? input.get("risk_type").toString() : "";
                    String description = input.get("description") != null ? input.get("description").toString() : "";
                    String suggestedLevelStr = input.get("suggested_level") != null ? input.get("suggested_level").toString() : "MEDIUM";
                    
                    HitlGate.HitlLevel level = HitlGate.HitlLevel.MEDIUM;
                    try {
                        level = HitlGate.HitlLevel.valueOf(suggestedLevelStr.toUpperCase());
                    } catch (Exception e) {}
                    
                    // 自动提升级别
                    if ("NEW_ENTITY_DETECTED".equalsIgnoreCase(riskType) || 
                        "IRREVERSIBLE_EVENT_DETECTED".equalsIgnoreCase(riskType)) {
                        level = HitlGate.HitlLevel.STRONG;
                    }
                    
                    // 提交给HitlGate
                    HitlGate.HitlRequest request = new HitlGate.HitlRequest(
                        "SmartHitlHook", level, description, null
                    );
                    
                    return hitlGate.submitRequest(novelId, request);
                } catch (Exception e) {
                    // 解析失败，保守起见不触发
                }
            }
        }
        return false;
    }
    
    /**
     * 检查是否应该强制触发HITL（每章规划主线前）
     */
    private boolean shouldForceTriggerOnChapterPlanning(List<ToolUseBlock> toolCalls) {
        for (ToolUseBlock toolCall : toolCalls) {
            String toolName = toolCall.getName();
            
            // 检查是否在生成情节选择（这是最重要的触发点）
            if ("generate_plot_choices".equals(toolName)) {
                return true; // 强制触发，不需要字数限制
            }
        }
        return false;
    }
    
    /**
     * 使用模型判断是否为合适的HITL节点
     * 调用Agent使用HitlDecisionTool进行判断
     */
    private Mono<Boolean> assessHitlNode(String novelId, Msg reasoningMsg) {
        // 获取当前上下文
        var contextOpt = contextService.getContext(novelId);
        if (contextOpt.isEmpty()) {
            return Mono.just(false);
        }
        
        var context = contextOpt.get();
        String currentContent = context.getLastSentence();
        if (currentContent == null || currentContent.isEmpty()) {
            // 如果没有最后一句，尝试从reasoningMsg中提取
            String reasoningText = reasoningMsg.getTextContent();
            if (reasoningText != null && !reasoningText.isEmpty()) {
                // 提取最后一段
                String[] sentences = reasoningText.split("[。！？.!?]");
                if (sentences.length > 0) {
                    currentContent = sentences[sentences.length - 1].trim();
                }
            }
            if (currentContent == null || currentContent.isEmpty()) {
                return Mono.just(false);
            }
        }
        
        // 构建上下文描述
        final String contextDesc = buildContextDescription(novelId, context);
        final String contentToAssess = currentContent;
        
        // 创建Agent并调用HitlDecisionTool进行判断
        return createHitlDecisionAgent()
            .flatMap(agent -> {
                String prompt = String.format(
                    "请使用assess_hitl_necessity工具判断当前剧情节点是否需要HITL。\n\n" +
                    "当前上下文：%s\n" +
                    "当前内容：%s\n\n" +
                    "请调用assess_hitl_necessity工具进行评估，然后根据工具返回的结果判断是否需要HITL。",
                    contextDesc.length() > 500 ? contextDesc.substring(0, 500) + "..." : contextDesc,
                    contentToAssess.length() > 200 ? contentToAssess.substring(0, 200) + "..." : contentToAssess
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
                            return false;
                        }
                        
                        // 解析模型返回的结果
                        // 查找needs_hitl字段
                        Matcher needsHitlMatcher = NEEDS_HITL_PATTERN.matcher(responseText);
                        if (needsHitlMatcher.find()) {
                            String needsHitlStr = needsHitlMatcher.group(1);
                            boolean needsHitl = Boolean.parseBoolean(needsHitlStr);
                            
                            // 如果needs_hitl为true，还需要检查置信度
                            if (needsHitl) {
                                Matcher confidenceMatcher = CONFIDENCE_PATTERN.matcher(responseText);
                                if (confidenceMatcher.find()) {
                                    double confidence = Double.parseDouble(confidenceMatcher.group(1));
                                    // 置信度大于0.5才触发HITL
                                    return confidence > 0.5;
                                }
                                // 如果没有置信度信息，默认触发
                                return true;
                            }
                            return false;
                        }
                        
                        // 如果没有找到结构化结果，尝试从文本中推断
                        String lowerText = responseText.toLowerCase();
                        if (lowerText.contains("需要hitl") || lowerText.contains("需要hitt") || 
                            lowerText.contains("需要人工介入") || lowerText.contains("需要用户选择")) {
                            return true;
                        }
                        
                        return false;
                    })
                    .onErrorReturn(false)
                    .timeout(java.time.Duration.ofSeconds(10))
                    .onErrorReturn(false);
            })
            .onErrorReturn(false);
    }
    
    /**
     * 创建用于HITL决策的Agent
     */
    private Mono<ReActAgent> createHitlDecisionAgent() {
        return Mono.fromCallable(() -> {
            Toolkit toolkit = new Toolkit();
            // 创建HitlTools实例（用于assess_hitl_necessity工具）
            // 传入临时novelId，因为assess_hitl_necessity不需要这些服务
            HitlTools hitlTools = new HitlTools(
                choiceService,
                wordCountService,
                null, // PlotChoiceGenerationService - assess_hitl_necessity不需要
                hitlGate,
                "temp" // 临时novelId
            );
            toolkit.registerTool(hitlTools);
            
            Model model = modelFactory.getModel("HitlDecisionAgent", false, false);
            
            return ReActAgent.builder()
                .name("HitlDecisionAgent")
                .sysPrompt("你是一个HITL决策判断专家。你的任务是判断当前剧情节点是否需要Human-in-the-Loop（HITL）介入。请使用assess_hitl_necessity工具进行评估，然后根据工具返回的结果给出明确的判断。")
                .model(model)
                .toolkit(toolkit)
                .memory(new InMemoryMemory())
                .maxIters(3)
                .build();
        });
    }
    
    /**
     * 构建上下文描述
     */
    private String buildContextDescription(String novelId, io.agentscope.yourmythos.model.GenerationContext context) {
        StringBuilder desc = new StringBuilder();
        desc.append("小说ID: ").append(novelId).append("\n");
        
        // 从metadata中获取章节号
        String chapterNum = context.getMetadata().get("chapterNumber");
        if (chapterNum != null) {
            desc.append("当前章节: 第").append(chapterNum).append("章\n");
        }
        
        if (context.getCurrentStructureLevel() != null) {
            desc.append("当前结构层级: ").append(context.getCurrentStructureLevel()).append("\n");
        }
        
        String lastSentence = context.getLastSentence();
        if (lastSentence != null && !lastSentence.isEmpty()) {
            desc.append("最后生成的句子: ").append(lastSentence).append("\n");
        }
        
        return desc.toString();
    }
    
    /**
     * 从数据库获取最近一次HITL的字数
     */
    private int getLastHitlWordCountFromDb(String novelId) {
        var lastChoice = choiceService.getChoicesByNovel(novelId).stream()
            .filter(choice -> choice.getStatus() == PlotChoice.ChoiceStatus.APPLIED || 
                             choice.getStatus() == PlotChoice.ChoiceStatus.SELECTED)
            .findFirst();
        
        if (lastChoice.isPresent() && lastChoice.get().getWordCountAtTrigger() != null) {
            return lastChoice.get().getWordCountAtTrigger();
        }
        
        // 如果没有历史记录，返回当前总字数
        return wordCountService.getTotalWordCount(novelId);
    }
    
    /**
     * 从消息中提取novelId
     */
    private String extractNovelId(Msg msg) {
        String agentId = msg.getName();
        return agentNovelIdMap.get(agentId);
    }
    
    /**
     * 关联Agent ID和novelId
     */
    public void associateAgent(String agentId, String novelId) {
        agentNovelIdMap.put(agentId, novelId);
        // 初始化该小说的HITL状态
        if (!lastHitlWordCount.containsKey(novelId)) {
            int lastWordCount = getLastHitlWordCountFromDb(novelId);
            lastHitlWordCount.put(novelId, lastWordCount);
        }
    }
    
    /**
     * 重置novelId的HITL状态（用户做出选择后调用）
     */
    public void resetHitlState(String novelId) {
        // 从数据库重新加载最新的HITL状态
        int lastWordCount = getLastHitlWordCountFromDb(novelId);
        lastHitlWordCount.put(novelId, lastWordCount);
    }
    
    @Override
    public int priority() {
        // 高优先级，确保在其他hook之前执行
        return 50;
    }
}
