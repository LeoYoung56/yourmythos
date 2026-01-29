package io.agentscope.yourmythos.hook;

import io.agentscope.core.hook.Hook;
import io.agentscope.core.hook.HookEvent;
import io.agentscope.core.hook.PostActingEvent;
import io.agentscope.core.message.ContentBlock;
import io.agentscope.core.message.TextBlock;
import io.agentscope.core.message.ToolResultBlock;
import io.agentscope.yourmythos.model.PlotChoice;
import io.agentscope.yourmythos.service.PlotChoiceService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * PlotChoiceHitlHook - 情节选择HITL Hook
 * 当generate_plot_choices工具调用完成时，暂停Agent等待用户在Web层输入。
 */
@Component
public class PlotChoiceHitlHook implements Hook {
    
    @Autowired
    private PlotChoiceService choiceService;
    
    // 存储每个Agent实例对应的novelId
    private final ConcurrentMap<String, String> agentNovelIdMap = new ConcurrentHashMap<>();
    
    @Override
    public <T extends HookEvent> Mono<T> onEvent(T event) {
        if (event instanceof PostActingEvent e) {
            String toolName = e.getToolUse().getName();
            
            // 检查是否是generate_plot_choices工具调用
            if ("generate_plot_choices".equals(toolName)) {
                ToolResultBlock result = e.getToolResult();
                if (result != null) {
                    // 提取novelId
                    String novelId = extractNovelId(e.getAgent().getName());
                    if (novelId != null) {
                        // 从结果中提取选择ID（如果工具返回了选择ID）
                        String choiceId = extractChoiceIdFromResult(result);
                        
                        // 获取最新创建的选择
                        PlotChoice choice = null;
                        if (choiceId != null) {
                            choice = choiceService.getChoiceById(choiceId).orElse(null);
                        }
                        
                        if (choice == null) {
                            // 如果没有找到，尝试获取最新的待处理选择
                            choice = choiceService.getPendingChoice(novelId).orElse(null);
                        }
                        
                        if (choice != null) {
                            // **重要**：暂停Agent，等待用户选择
                            // 不允许Agent自己处理选择，必须等待用户在前端做出选择
                            e.stopAgent();
                        }
                    }
                }
            }
        }
        
        return Mono.just(event);
    }
    
    /**
     * 从工具结果中提取选择ID
     */
    private String extractChoiceIdFromResult(ToolResultBlock result) {
        if (result == null || result.getOutput() == null) {
            return null;
        }
        
        // 从输出中提取文本，查找"选择ID："模式
        for (ContentBlock block : result.getOutput()) {
            if (block instanceof TextBlock textBlock) {
                String text = textBlock.getText();
                if (text != null) {
                    // 查找"选择ID：xxx"模式
                    int startIdx = text.indexOf("选择ID：");
                    if (startIdx >= 0) {
                        int endIdx = text.indexOf('\n', startIdx);
                        if (endIdx < 0) {
                            endIdx = text.length();
                        }
                        String idLine = text.substring(startIdx + "选择ID：".length(), endIdx).trim();
                        if (!idLine.isEmpty()) {
                            return idLine;
                        }
                    }
                }
            }
        }
        
        return null;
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
        // 低优先级，确保在其他hook之后执行
        return 600;
    }
}
