package io.agentscope.yourmythos.hook;

import io.agentscope.core.hook.Hook;
import io.agentscope.core.hook.HookEvent;
import io.agentscope.core.hook.PostActingEvent;
import io.agentscope.core.message.ToolUseBlock;
import io.agentscope.yourmythos.model.PlotChoice;
import io.agentscope.yourmythos.service.PlotChoiceService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * HostAgentConfirmationHook - HostAgent确认询问HITL Hook
 * 监听request_user_confirmation工具调用，自动创建HITL选择并暂停Agent
 */
@Component
public class HostAgentConfirmationHook implements Hook {
    
    @Autowired
    private PlotChoiceService choiceService;
    
    // 存储每个Agent实例对应的novelId
    private final ConcurrentMap<String, String> agentNovelIdMap = new ConcurrentHashMap<>();
    
    @Override
    public <T extends HookEvent> Mono<T> onEvent(T event) {
        if (event instanceof PostActingEvent e) {
            String toolName = e.getToolUse().getName();
            
            // 检查是否是request_user_confirmation工具调用
            if ("request_user_confirmation".equals(toolName)) {
                ToolUseBlock toolUse = e.getToolUse();
                String novelId = extractNovelId(e.getAgent().getName());
                
                if (novelId != null) {
                    // 检查是否已有待处理的选择
                    if (choiceService.getPendingChoice(novelId).isPresent()) {
                        return Mono.just(event);
                    }
                    
                    // 从工具调用参数中提取prompt和options
                    Map<String, Object> input = toolUse.getInput();
                    if (input != null) {
                        String prompt = (String) input.get("prompt");
                        @SuppressWarnings("unchecked")
                        List<String> options = (List<String>) input.get("options");
                        
                        if (prompt != null && !prompt.trim().isEmpty() && 
                            options != null && !options.isEmpty() && options.size() >= 2) {
                            
                            // 创建PlotChoice
                            PlotChoice choice = choiceService.createChoice(
                                novelId,
                                PlotChoice.ChoiceType.OTHER,
                                prompt,
                                options,
                                null  // 不需要元数据
                            );
                            
                            if (choice != null) {
                                // 暂停Agent，等待用户选择
                                e.stopAgent();
                            }
                        }
                    }
                }
            }
        }
        
        return Mono.just(event);
    }
    
    
    /**
     * 从Agent名称提取novelId
     */
    private String extractNovelId(String agentName) {
        return agentNovelIdMap.get(agentName);
    }
    
    /**
     * 关联Agent名称和novelId
     */
    public void associateAgent(String agentName, String novelId) {
        agentNovelIdMap.put(agentName, novelId);
    }
    
    @Override
    public int priority() {
        // 高优先级，确保在其他hook之前执行
        return 100;
    }
}
