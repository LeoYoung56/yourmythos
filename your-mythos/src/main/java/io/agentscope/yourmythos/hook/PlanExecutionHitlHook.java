package io.agentscope.yourmythos.hook;

import io.agentscope.core.hook.Hook;
import io.agentscope.core.hook.HookEvent;
import io.agentscope.core.hook.PostReasoningEvent;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.ToolUseBlock;
import io.agentscope.yourmythos.model.PlotChoice;
import io.agentscope.yourmythos.dto.PlanResponse;
import io.agentscope.yourmythos.service.PlotChoiceService;
import io.agentscope.yourmythos.service.PlanningService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * PlanExecutionHitlHook - 规划执行确认Hook
 * 当Agent准备调用finish_plan工具时，暂停并等待用户确认
 */
@Component
public class PlanExecutionHitlHook implements Hook {
    
    @Autowired
    private PlotChoiceService plotChoiceService;
    
    @Autowired
    private PlanningService planningService;
    
    // 存储agent和novelId的关联
    private final ConcurrentMap<String, String> agentNovelIdMap = new ConcurrentHashMap<>();
    
    /**
     * 关联agent和novelId
     */
    public void associateAgent(String agentId, String novelId) {
        agentNovelIdMap.put(agentId, novelId);
    }
    
    /**
     * 移除agent关联
     */
    public void removeAgent(String agentId) {
        agentNovelIdMap.remove(agentId);
    }
    
    @Override
    public <T extends HookEvent> Mono<T> onEvent(T event) {
        // 监听PostReasoningEvent，检查是否有finish_plan工具调用
        if (event instanceof PostReasoningEvent e) {
            Msg reasoningMsg = e.getReasoningMessage();
            if (reasoningMsg == null) {
                return Mono.just(event);
            }
            
            String agentId = reasoningMsg.getName();
            String novelId = agentNovelIdMap.get(agentId);
            
            if (novelId == null) {
                return Mono.just(event);
            }
            
            // 检查是否有待处理的选择（避免重复创建）
            if (plotChoiceService.getPendingChoice(novelId).isPresent()) {
                // 如果有待处理的选择，检查是否是plan execution相关的
                List<PlotChoice> pendingChoices = plotChoiceService.getPendingChoices(novelId);
                boolean hasPlanExecutionChoice = pendingChoices.stream()
                    .anyMatch(choice -> choice.getChoiceType() == PlotChoice.ChoiceType.OTHER 
                        && choice.getPrompt() != null 
                        && choice.getPrompt().contains("执行规划"));
                
                if (hasPlanExecutionChoice) {
                    // 已有plan execution确认，停止agent等待用户选择
                    e.stopAgent();
                    return Mono.just(event);
                }
                return Mono.just(event);
            }
            
            // 检查是否有finish_plan工具调用
            List<ToolUseBlock> toolCalls = reasoningMsg.getContentBlocks(ToolUseBlock.class);
            boolean hasFinishPlan = toolCalls.stream()
                .anyMatch(tool -> "finish_plan".equals(tool.getName()));
            
            if (hasFinishPlan) {
                // 检查finish_plan的参数，如果是"done"状态，需要用户确认
                for (ToolUseBlock toolCall : toolCalls) {
                    if ("finish_plan".equals(toolCall.getName())) {
                        // 解析参数
                        java.util.Map<String, Object> input = toolCall.getInput();
                        if (input != null) {
                            Object stateObj = input.get("state");
                            if (stateObj != null && "done".equals(stateObj.toString())) {
                                // 触发规划执行确认
                                triggerPlanExecutionConfirmation(novelId);
                                // 停止agent等待用户确认
                                e.stopAgent();
                                return Mono.just(event);
                            }
                        }
                    }
                }
            }
        }
        
        return Mono.just(event);
    }
    
    /**
     * 触发规划执行确认
     */
    private void triggerPlanExecutionConfirmation(String novelId) {
        try {
            // 检查是否已有待处理的规划执行确认
            List<PlotChoice> pendingChoices = plotChoiceService.getPendingChoices(novelId);
            boolean hasPlanExecutionChoice = pendingChoices.stream()
                .anyMatch(choice -> choice.getChoiceType() == PlotChoice.ChoiceType.OTHER 
                    && choice.getPrompt() != null 
                    && choice.getPrompt().contains("执行规划"));
            
            if (hasPlanExecutionChoice) {
                return; // 已有待处理的确认，不重复创建
            }
            
            // 获取当前规划信息
            String planInfo = "规划已生成";
            try {
                PlanResponse plan = planningService.getCurrentPlan(novelId);
                if (plan != null && plan.getName() != null && !plan.getName().isEmpty()) {
                    planInfo = "规划：" + plan.getName();
                    if (plan.getDescription() != null && !plan.getDescription().isEmpty()) {
                        planInfo += "\n描述：" + plan.getDescription();
                    }
                }
            } catch (Exception ex) {
                // 忽略错误，使用默认信息
            }
            
            // 创建规划执行确认选择
            List<String> options = new ArrayList<>();
            options.add("确认执行规划");
            options.add("取消执行");
            
            PlotChoice choice = plotChoiceService.createChoice(
                novelId,
                PlotChoice.ChoiceType.OTHER,
                "规划已生成，是否执行规划？\n\n" + planInfo,
                options
            );
            
            // 存储标识到entityId字段（用于后续识别）
            choice.setEntityId("plan_execution");
            plotChoiceService.saveChoice(choice);
        } catch (Exception e) {
            // 记录错误但不中断流程
            System.err.println("Failed to trigger plan execution confirmation: " + e.getMessage());
        }
    }
    
    @Override
    public int priority() {
        return 100; // 高优先级，确保在其他Hook之前执行
    }
}
