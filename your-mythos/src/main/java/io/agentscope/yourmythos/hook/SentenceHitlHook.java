package io.agentscope.yourmythos.hook;

import io.agentscope.core.hook.Hook;
import io.agentscope.core.hook.HookEvent;
import io.agentscope.core.hook.PostCallEvent;
import io.agentscope.core.hook.PostReasoningEvent;
import io.agentscope.core.hook.ReasoningChunkEvent;
import io.agentscope.core.message.Msg;
import io.agentscope.yourmythos.config.HitlConfig;
import io.agentscope.yourmythos.model.NarrativeStructure;
import io.agentscope.yourmythos.service.ContextService;
import io.agentscope.yourmythos.service.PlotChoiceService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.regex.Pattern;

/**
 * 逐句HITL Hook
 * 每句话输出后判断是否为合适的HITL节点
 * 
 * 使用ReasoningChunkEvent监控流式输出，在检测到句子结束时判断是否需要HITL
 * 使用PostCallEvent作为备选方案，在消息发送后记录最后生成的句子
 */
@Component
public class SentenceHitlHook implements Hook {
    
    @Autowired
    private HitlConfig hitlConfig;
    
    @Autowired
    private ContextService contextService;
    
    @Autowired
    private PlotChoiceService choiceService;
    
    // 存储每个Agent实例对应的novelId
    private final ConcurrentMap<String, String> agentNovelIdMap = new ConcurrentHashMap<>();
    
    // 句子结束标点
    private static final Pattern SENTENCE_END_PATTERN = Pattern.compile("[。！？.!?]");
    
    @Override
    public <T extends HookEvent> Mono<T> onEvent(T event) {
        if (!hitlConfig.isEnabled()) {
            return Mono.just(event);
        }
        
        // 监控流式输出，检查句子（用于记录）
        if (event instanceof ReasoningChunkEvent e) {
            Msg accumulated = e.getAccumulated();
            if (accumulated != null) {
                String text = accumulated.getTextContent();
                if (text != null && !text.isEmpty() && containsSentenceEnd(text)) {
                    String novelId = extractNovelId(accumulated);
                    if (novelId != null) {
                        String lastSentence = extractLastSentence(text);
                        if (lastSentence != null && !lastSentence.isEmpty()) {
                            contextService.updateLastSentence(novelId, lastSentence);
                        }
                    }
                }
            }
        }
        
        // 在推理完成后检查是否需要HITL，如果需要则停止agent
        if (event instanceof PostReasoningEvent e) {
            Msg reasoningMsg = e.getReasoningMessage();
            if (reasoningMsg != null) {
                String text = reasoningMsg.getTextContent();
                if (text != null && !text.isEmpty() && containsSentenceEnd(text)) {
                    String novelId = extractNovelId(reasoningMsg);
                    if (novelId != null) {
                        String lastSentence = extractLastSentence(text);
                        if (lastSentence != null && !lastSentence.isEmpty()) {
                            contextService.updateLastSentence(novelId, lastSentence);
                            
                            // 判断是否需要HITL
                            if (shouldTriggerHitl(novelId, lastSentence)) {
                                // 停止Agent，等待用户选择
                                e.stopAgent();
                            }
                        }
                    }
                }
            }
        }
        
        // 在消息发送后记录最终消息
        if (event instanceof PostCallEvent e) {
            Msg message = e.getFinalMessage();
            
            // 只处理Assistant的消息
            if (message.getRole() != io.agentscope.core.message.MsgRole.ASSISTANT) {
                return Mono.just(event);
            }
            
            String novelId = extractNovelId(message);
            if (novelId == null) {
                return Mono.just(event);
            }
            
            // 提取文本内容
            String text = message.getTextContent();
            if (text != null && !text.isEmpty()) {
                // 更新最后生成的句子
                if (containsSentenceEnd(text)) {
                    String lastSentence = extractLastSentence(text);
                    if (lastSentence != null && !lastSentence.isEmpty()) {
                        contextService.updateLastSentence(novelId, lastSentence);
                    }
                }
            }
        }
        
        return Mono.just(event);
    }
    
    /**
     * 判断是否应该触发HITL
     */
    private boolean shouldTriggerHitl(String novelId, String lastSentence) {
        // 检查是否有待处理的选择
        if (choiceService.getPendingChoice(novelId).isPresent()) {
            return false; // 已有待处理选择，不重复触发
        }
        
        // 获取当前上下文
        var contextOpt = contextService.getContext(novelId);
        if (contextOpt.isEmpty()) {
            return false;
        }
        
        var context = contextOpt.get();
        NarrativeStructure.StructureLevel currentLevel = context.getCurrentStructureLevel();
        
        // 新的节以上的层次时强制HITL
        if (isNewStructureLevel(novelId, currentLevel)) {
            return true;
        }
        
        // 根据内容判断是否为合适的节点
        return isAppropriateHitlNode(novelId, lastSentence, context);
    }
    
    /**
     * 判断是否进入新的结构层级（节以上）
     */
    private boolean isNewStructureLevel(String novelId, NarrativeStructure.StructureLevel currentLevel) {
        // 节（SECTION）以上的层次：NOVEL, ACT, CHAPTER, SCENE, SECTION
        return currentLevel == NarrativeStructure.StructureLevel.NOVEL ||
               currentLevel == NarrativeStructure.StructureLevel.ACT ||
               currentLevel == NarrativeStructure.StructureLevel.CHAPTER ||
               currentLevel == NarrativeStructure.StructureLevel.SCENE ||
               currentLevel == NarrativeStructure.StructureLevel.SECTION;
    }
    
    /**
     * 根据内容判断是否为合适的HITL节点
     */
    private boolean isAppropriateHitlNode(String novelId, String sentence, io.agentscope.yourmythos.model.GenerationContext context) {
        // 判断逻辑：
        // 1. 句子包含关键转折词
        // 2. 句子包含重要信息揭示
        // 3. 句子包含冲突升级
        // 4. 句子包含角色重大决定
        
        String lowerSentence = sentence.toLowerCase();
        
        // 关键转折词
        boolean hasTurnPoint = lowerSentence.matches(".*(但是|然而|不过|可是|突然|忽然|没想到|竟然|居然).*");
        
        // 重要信息揭示
        boolean hasRevelation = lowerSentence.matches(".*(发现|揭示|真相|秘密|真相|秘密).*");
        
        // 冲突升级
        boolean hasConflictEscalation = lowerSentence.matches(".*(冲突|对抗|战斗|攻击|威胁|危险).*");
        
        // 角色重大决定
        boolean hasMajorDecision = lowerSentence.matches(".*(决定|选择|决心|必须|一定).*");
        
        // 如果满足任一条件，认为是合适的HITL节点
        return hasTurnPoint || hasRevelation || hasConflictEscalation || hasMajorDecision;
    }
    
    /**
     * 检查文本是否包含句子结束标点
     */
    private boolean containsSentenceEnd(String text) {
        return SENTENCE_END_PATTERN.matcher(text).find();
    }
    
    /**
     * 提取最后一个句子
     */
    private String extractLastSentence(String text) {
        // 找到最后一个句子结束标点的位置
        int lastIndex = -1;
        for (int i = text.length() - 1; i >= 0; i--) {
            char c = text.charAt(i);
            if (c == '。' || c == '！' || c == '？' || c == '.' || c == '!' || c == '?') {
                lastIndex = i;
                break;
            }
        }
        
        if (lastIndex == -1) {
            return null; // 没有找到句子结束标点
        }
        
        // 找到上一个句子结束标点的位置（或文本开始）
        int prevIndex = -1;
        for (int i = lastIndex - 1; i >= 0; i--) {
            char c = text.charAt(i);
            if (c == '。' || c == '！' || c == '？' || c == '.' || c == '!' || c == '?') {
                prevIndex = i;
                break;
            }
        }
        
        // 提取最后一个句子
        int start = prevIndex + 1;
        int end = lastIndex + 1;
        return text.substring(start, end).trim();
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
    }
}
