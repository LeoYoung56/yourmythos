package io.agentscope.yourmythos.hook;

import io.agentscope.core.hook.Hook;
import io.agentscope.core.hook.HookEvent;
import io.agentscope.core.hook.PostActingEvent;
import io.agentscope.core.hook.PostCallEvent;
import io.agentscope.core.hook.PostReasoningEvent;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.TextBlock;
import io.agentscope.core.message.ToolResultBlock;
import io.agentscope.yourmythos.model.PlotChoice;
import io.agentscope.yourmythos.service.PlotChoiceService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * ReviewHitlHook - 章节完成时的评审HITL触发Hook
 * 当章节保存成功时，触发HITL选择是否进行评审
 */
@Component
public class ReviewHitlHook implements Hook {
    
    @Autowired
    private PlotChoiceService plotChoiceService;
    
    // 存储agent和novelId的关联
    private final ConcurrentMap<String, String> agentNovelIdMap = new ConcurrentHashMap<>();
    
    // 存储是否需要停止agent的标志
    private final ConcurrentMap<String, Boolean> shouldStopAgent = new ConcurrentHashMap<>();
    
    // 匹配章节保存成功的模式：章节保存成功！第X章: 标题
    private static final Pattern CHAPTER_SAVE_PATTERN = Pattern.compile(
        "章节保存成功！第(\\d+)章:\\s*(.+?)(?:\\n|$)"
    );
    
    /**
     * 关联agent和novelId
     */
    public void associateAgent(String agentId, String novelId) {
        agentNovelIdMap.put(agentId, novelId);
    }
    
    @Override
    public <T extends HookEvent> Mono<T> onEvent(T event) {
        // 监听PostActingEvent，检测save_chapter工具调用
        if (event instanceof PostActingEvent e) {
            String toolName = e.getToolUse() != null ? e.getToolUse().getName() : null;
            String novelId = extractNovelIdFromAgent(e.getAgent());
            
            if (novelId == null) {
                return Mono.just(event);
            }
            
            // 检查是否有待处理的选择
            if (plotChoiceService.getPendingChoice(novelId).isPresent()) {
                return Mono.just(event);
            }
            
            // 检查是否是save_chapter工具调用
            if ("save_chapter".equals(toolName)) {
                // 解析工具结果，提取章节信息
                ToolResultBlock result = e.getToolResult();
                if (result != null) {
                    String resultText = extractResultText(result);
                    Matcher matcher = CHAPTER_SAVE_PATTERN.matcher(resultText);
                    
                    if (matcher.find()) {
                        String chapterNumber = matcher.group(1);
                        String chapterTitle = matcher.group(2).trim();
                        
                        // 触发评审选择
                        triggerReviewChoice(novelId, chapterNumber, chapterTitle);
                        
                        // 设置停止标志
                        shouldStopAgent.put(novelId, true);
                        return Mono.just(event);
                    }
                }
            }
        }
        
        // 监听PostCallEvent，从消息中检测save_chapter工具调用结果
        if (event instanceof PostCallEvent e) {
            Msg message = e.getFinalMessage();
            String novelId = extractNovelId(message);
            
            if (novelId == null) {
                return Mono.just(event);
            }
            
            // 检查是否有待处理的选择
            if (plotChoiceService.getPendingChoice(novelId).isPresent()) {
                return Mono.just(event);
            }
            
            // 从消息中提取工具调用结果
            List<ToolResultBlock> toolResults = message.getContentBlocks(ToolResultBlock.class);
            for (ToolResultBlock result : toolResults) {
                String toolName = result.getName();
                if ("save_chapter".equals(toolName)) {
                    String resultText = extractResultText(result);
                    Matcher matcher = CHAPTER_SAVE_PATTERN.matcher(resultText);
                    
                    if (matcher.find()) {
                        String chapterNumber = matcher.group(1);
                        String chapterTitle = matcher.group(2).trim();
                        
                        // 触发评审选择
                        triggerReviewChoice(novelId, chapterNumber, chapterTitle);
                        
                        // 设置停止标志
                        shouldStopAgent.put(novelId, true);
                        return Mono.just(event);
                    }
                }
            }
        }
        
        // 监听PostReasoningEvent，检查是否需要停止agent
        if (event instanceof PostReasoningEvent e) {
            Msg reasoningMsg = e.getReasoningMessage();
            if (reasoningMsg == null) {
                return Mono.just(event);
            }
            
            String novelId = extractNovelId(reasoningMsg);
            if (novelId == null) {
                return Mono.just(event);
            }
            
            // 检查是否有待处理的PlotChoice
            if (plotChoiceService.getPendingChoice(novelId).isPresent()) {
                e.stopAgent();
                return Mono.just(event);
            }
            
            // 检查是否需要停止agent
            if (shouldStopAgent.getOrDefault(novelId, false)) {
                shouldStopAgent.remove(novelId); // 清除标志
                e.stopAgent();
                return Mono.just(event);
            }
        }
        
        return Mono.just(event);
    }
    
    /**
     * 触发评审选择
     */
    private void triggerReviewChoice(String novelId, String chapterNumber, String chapterTitle) {
        try {
            // 检查是否已有待处理的评审选择
            List<PlotChoice> pendingChoices = plotChoiceService.getPendingChoices(novelId);
            boolean hasReviewChoice = pendingChoices.stream()
                .anyMatch(choice -> choice.getChoiceType() == PlotChoice.ChoiceType.OTHER 
                    && choice.getEntityId() != null 
                    && choice.getEntityId().equals(chapterNumber)
                    && choice.getPrompt() != null
                    && choice.getPrompt().contains("评审"));
            
            if (hasReviewChoice) {
                return; // 已有待处理的评审选择，不重复创建
            }
            
            // 创建评审选择
            List<String> options = new ArrayList<>();
            options.add("立即评审（综合评审：一致性、张力、原创性、八要素）");
            options.add("仅八要素评分");
            options.add("仅一致性检查");
            options.add("暂不评审");
            
            PlotChoice choice = plotChoiceService.createChoice(
                novelId,
                PlotChoice.ChoiceType.OTHER,
                "章节已完成，是否进行评审？\n\n章节：第" + chapterNumber + "章 " + chapterTitle,
                options
            );
            
            // 存储章节编号到entityId字段（用于后续识别）
            choice.setEntityId(chapterNumber);
            plotChoiceService.saveChoice(choice);
        } catch (Exception e) {
            // 记录错误但不中断流程
            System.err.println("Failed to trigger review choice: " + e.getMessage());
        }
    }
    
    /**
     * 从ToolResultBlock中提取文本内容
     */
    private String extractResultText(ToolResultBlock result) {
        if (result == null || result.getOutput() == null || result.getOutput().isEmpty()) {
            return "";
        }
        
        StringBuilder text = new StringBuilder();
        for (var block : result.getOutput()) {
            if (block instanceof TextBlock) {
                text.append(((TextBlock) block).getText());
            }
        }
        return text.toString();
    }
    
    /**
     * 从消息中提取novelId
     */
    private String extractNovelId(Msg msg) {
        String agentId = msg.getName();
        return agentNovelIdMap.get(agentId);
    }
    
    /**
     * 从Agent中提取novelId
     */
    private String extractNovelIdFromAgent(io.agentscope.core.agent.Agent agent) {
        if (agent == null) {
            return null;
        }
        String agentId = agent.getAgentId();
        return agentNovelIdMap.get(agentId);
    }
}
