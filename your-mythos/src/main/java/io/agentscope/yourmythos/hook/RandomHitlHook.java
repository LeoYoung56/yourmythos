package io.agentscope.yourmythos.hook;

import io.agentscope.core.hook.Hook;
import io.agentscope.core.hook.HookEvent;
import io.agentscope.core.hook.PostReasoningEvent;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.ToolUseBlock;
import io.agentscope.yourmythos.config.HitlConfig;
import io.agentscope.yourmythos.model.PlotChoice;
import io.agentscope.yourmythos.service.PlotChoiceService;
import io.agentscope.yourmythos.service.WordCountService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * RandomHitlHook - 智能HITL Hook（优化版）
 * 结合SmartHitlHook实现模型判断+规则并行的触发逻辑
 * 
 * 优化点：
 * - 移除纯随机触发逻辑
 * - 改为基于规则和模型判断的智能触发
 * - 累计字数达到阈值时，调用SmartHitlHook判断是否为合适节点
 */
@Component
public class RandomHitlHook implements Hook {
    
    @Autowired
    private HitlConfig hitlConfig;
    
    @Autowired
    private WordCountService wordCountService;
    
    @Autowired
    private PlotChoiceService choiceService;
    
    @Autowired
    private SmartHitlHook smartHitlHook;
    
    // 存储每个小说的上次HITL字数
    private final ConcurrentMap<String, Integer> lastHitlWordCount = new ConcurrentHashMap<>();
    
    @Override
    public <T extends HookEvent> Mono<T> onEvent(T event) {
        if (!hitlConfig.isEnabled()) {
            return Mono.just(event);
        }
        
        if (event instanceof PostReasoningEvent e) {
            Msg reasoningMsg = e.getReasoningMessage();
            List<ToolUseBlock> toolCalls = reasoningMsg.getContentBlocks(ToolUseBlock.class);
            
            // 检查是否需要触发HITL
            String novelId = extractNovelId(reasoningMsg);
            if (novelId != null) {
                return shouldTriggerHitl(novelId, toolCalls, reasoningMsg)
                    .flatMap(shouldTrigger -> {
                        if (shouldTrigger) {
                            // 暂停Agent，等待用户选择
                            e.stopAgent();
                        }
                        return Mono.just(event);
                    });
            }
        }
        
        return Mono.just(event);
    }
    
    /**
     * 判断是否应该触发HITL（优化版：结合SmartHitlHook）
     */
    private Mono<Boolean> shouldTriggerHitl(String novelId, List<ToolUseBlock> toolCalls, Msg reasoningMsg) {
        // 检查是否有待处理的选择
        if (choiceService.getPendingChoice(novelId).isPresent()) {
            return Mono.just(false); // 已有待处理选择，不重复触发
        }
        
        // 优先检查强制触发条件（包括generate_plot_choices）
        if (shouldForceTrigger(novelId, toolCalls)) {
            int currentWordCount = wordCountService.getTotalWordCount(novelId);
            lastHitlWordCount.put(novelId, currentWordCount);
            return Mono.just(true); // 强制触发，不需要字数限制
        }
        
        int currentWordCount = wordCountService.getTotalWordCount(novelId);
        
        // 从数据库获取上次HITL的字数（优先），如果内存中没有则从数据库加载
        int lastHitlCount = lastHitlWordCount.computeIfAbsent(novelId, 
            id -> getLastHitlWordCountFromDb(id));
        
        int wordsSinceLastHitl = currentWordCount - lastHitlCount;
        
        // 检查是否达到最小字数要求（距离上次HITL的累计字数）
        if (wordsSinceLastHitl < hitlConfig.getMinWordsBeforeHitl()) {
            return Mono.just(false);
        }
        
        // 优化：累计字数达到阈值时，调用SmartHitlHook判断是否为合适节点
        // 如果模型判断为合适节点，则触发HITL
        // 移除纯随机触发逻辑，改为基于规则和模型判断的智能触发
        return smartHitlHook.shouldTriggerHitl(novelId, toolCalls, reasoningMsg)
            .map(shouldTrigger -> {
                if (shouldTrigger) {
                    // 更新上次HITL字数
                    lastHitlWordCount.put(novelId, currentWordCount);
                }
                return shouldTrigger;
            });
    }
    
    /**
     * 检查是否应该强制触发HITL
     */
    private boolean shouldForceTrigger(String novelId, List<ToolUseBlock> toolCalls) {
        for (ToolUseBlock toolCall : toolCalls) {
            String toolName = toolCall.getName();
            
            // 检查是否在生成情节选择（这是最重要的触发点）
            if ("generate_plot_choices".equals(toolName)) {
                return true; // 强制触发，不需要字数限制
            }
            
            // 检查是否在生成新章节
            if (hitlConfig.isForceOnNewChapter() && 
                (toolName.contains("save_chapter") || toolName.contains("create_chapter"))) {
                return true;
            }
            
            // 检查是否在加入新角色
            if (hitlConfig.isForceOnNewCharacter() && 
                (toolName.contains("create_character") || toolName.contains("add_character"))) {
                return true;
            }
            
            // 检查是否在重大剧情转折
            if (hitlConfig.isForceOnMajorPlotTurn() && 
                (toolName.contains("major_turn") || toolName.contains("plot_twist"))) {
                return true;
            }
        }
        
        return false;
    }
    
    // 存储每个Agent实例对应的novelId
    private final ConcurrentMap<String, String> agentNovelIdMap = new ConcurrentHashMap<>();
    
    /**
     * 从消息中提取novelId
     * 通过Agent ID查找对应的novelId
     */
    private String extractNovelId(Msg msg) {
        // 从消息的发送者（Agent）ID查找对应的novelId
        String agentId = msg.getName();
        return agentNovelIdMap.get(agentId);
    }
    
    /**
     * 设置novelId（用于外部调用）
     * @param novelId 小说ID
     */
    public void setNovelId(String novelId) {
        // 初始化该小说的HITL状态
        // 从数据库加载最近一次HITL的字数，而不是从内存中获取
        if (!lastHitlWordCount.containsKey(novelId)) {
            int lastWordCount = getLastHitlWordCountFromDb(novelId);
            lastHitlWordCount.put(novelId, lastWordCount);
        }
    }
    
    /**
     * 从数据库获取最近一次HITL的字数
     */
    private int getLastHitlWordCountFromDb(String novelId) {
        // 查找最近一次已应用（APPLIED）或已选择（SELECTED）的HITL记录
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
     * 关联Agent ID和novelId
     */
    public void associateAgent(String agentId, String novelId) {
        agentNovelIdMap.put(agentId, novelId);
        setNovelId(novelId);
    }
    
    /**
     * 重置novelId的HITL状态（用户做出选择后调用）
     * 注意：这个方法现在主要用于内存缓存更新，实际的历史记录已保存在数据库中
     */
    public void resetHitlState(String novelId) {
        // 从数据库重新加载最新的HITL状态
        int lastWordCount = getLastHitlWordCountFromDb(novelId);
        lastHitlWordCount.put(novelId, lastWordCount);
        // 同时重置SmartHitlHook的状态
        smartHitlHook.resetHitlState(novelId);
    }
    
    @Override
    public int priority() {
        // 低优先级，确保在SmartHitlHook之后执行
        return 100;
    }
}
