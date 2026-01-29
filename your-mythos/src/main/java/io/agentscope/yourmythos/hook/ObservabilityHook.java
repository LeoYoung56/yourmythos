package io.agentscope.yourmythos.hook;

import io.agentscope.core.hook.*;
import io.agentscope.core.message.ContentBlock;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.TextBlock;
import io.agentscope.core.message.ToolResultBlock;
import io.agentscope.yourmythos.service.ObservabilityService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

import java.util.List;

/**
 * 可观测性Hook
 * 记录agent执行过程中的所有关键事件，包括推理、工具调用、结果等
 */
@Component
public class ObservabilityHook implements Hook {
    
    @Autowired
    private ObservabilityService observabilityService;
    
    private String getAgentName(HookEvent event) {
        // 尝试从event中获取agent名称
        if (event instanceof PreCallEvent) {
            return ((PreCallEvent) event).getAgent().getName();
        } else if (event instanceof PreReasoningEvent) {
            return ((PreReasoningEvent) event).getAgent().getName();
        } else if (event instanceof PreActingEvent) {
            return ((PreActingEvent) event).getAgent().getName();
        } else if (event instanceof PostActingEvent) {
            return ((PostActingEvent) event).getAgent().getName();
        } else if (event instanceof PostCallEvent) {
            return ((PostCallEvent) event).getAgent().getName();
        }
        return "Unknown";
    }
    
    @Override
    public <T extends HookEvent> Mono<T> onEvent(T event) {
        // 如果ObservabilityService未注入，跳过日志记录
        if (observabilityService == null) {
            return Mono.just(event);
        }
        
        String agentName = getAgentName(event);
        
        // 处理不同类型的事件
        if (event instanceof PreCallEvent e) {
            // Agent调用开始
            List<Msg> inputMessages = e.getInputMessages();
            String context = extractContext(inputMessages);
            observabilityService.logContextChange(agentName, "AGENT_CALL_START", context);
            return Mono.just(event);
        }
        
        if (event instanceof PreReasoningEvent e) {
            // 推理开始
            String modelName = e.getModelName();
            List<Msg> messages = e.getInputMessages();
            String reasoningContext = extractContext(messages);
            observabilityService.logContextChange(agentName, "REASONING_START", 
                String.format("Model: %s, Context: %s", modelName, truncate(reasoningContext, 200)));
            return Mono.just(event);
        }
        
        if (event instanceof ReasoningChunkEvent e) {
            // 推理过程（流式）
            // 注意：ReasoningChunkEvent没有isLast()方法，我们记录每个chunk的增量内容
            // 完整的推理结果会在PostReasoningEvent中记录
            String incrementalText = extractText(e.getIncrementalChunk());
            if (incrementalText != null && !incrementalText.isEmpty()) {
                // 可以记录增量内容，但为了避免日志过多，这里只记录累积的完整内容
                // 完整内容在PostReasoningEvent中记录
            }
            return Mono.just(event);
        }
        
        if (event instanceof PostReasoningEvent e) {
            // 推理完成 - 这里记录完整的推理结果
            String reasoningResult = extractText(e.getReasoningMessage());
            if (reasoningResult != null && !reasoningResult.isEmpty()) {
                observabilityService.logReasoning(agentName, reasoningResult);
            }
            observabilityService.logContextChange(agentName, "REASONING_COMPLETE", 
                truncate(reasoningResult, 200));
            return Mono.just(event);
        }
        
        if (event instanceof PreActingEvent e) {
            // 工具调用开始
            String toolName = e.getToolUse().getName();
            var toolInput = e.getToolUse().getInput();
            String toolId = e.getToolUse().getId();
            
            observabilityService.logToolCall(agentName, toolName, toolInput);
            
            // 如果是SubAgent调用，记录agent调用开始
            if (toolName != null && (toolName.startsWith("define_") || 
                toolName.startsWith("manage_") || toolName.startsWith("generate_") ||
                toolName.startsWith("plan_") || toolName.startsWith("review_") ||
                toolName.startsWith("retrieve_"))) {
                String message = (String) toolInput.getOrDefault("message", "");
                String sessionId = (String) toolInput.getOrDefault("session_id", "new");
                observabilityService.logAgentCallStart(agentName, extractTargetAgentName(toolName), 
                    toolName, toolInput);
            }
            
            return Mono.just(event);
        }
        
        if (event instanceof ActingChunkEvent e) {
            // 工具流式执行进度（可选记录，避免日志过多）
            // 只在 DEBUG 级别记录，或者对特定工具记录
            String toolName = e.getToolUse().getName();
            var chunk = e.getChunk();
            if (chunk != null && chunk.getOutput() != null && !chunk.getOutput().isEmpty()) {
                String chunkText = extractTextFromToolResult(chunk);
                if (chunkText != null && !chunkText.isEmpty() && chunkText.length() > 50) {
                    // 只记录较大的 chunk，避免日志过多
                    observabilityService.logToolChunk(agentName, toolName, chunkText);
                }
            }
            return Mono.just(event);
        }
        
        if (event instanceof PostActingEvent e) {
            // 工具调用完成
            String toolName = e.getToolUse().getName();
            var toolResult = e.getToolResult();
            String toolId = e.getToolUse().getId();
            
            observabilityService.logToolResult(agentName, toolName, toolResult);
            
            // 如果是SubAgent调用，记录agent调用成功
            if (toolName != null && (toolName.startsWith("define_") || 
                toolName.startsWith("manage_") || toolName.startsWith("generate_") ||
                toolName.startsWith("plan_") || toolName.startsWith("review_") ||
                toolName.startsWith("retrieve_"))) {
                observabilityService.logAgentCallSuccess(agentName, extractTargetAgentName(toolName), 
                    toolName, toolResult);
            }
            
            return Mono.just(event);
        }
        
        if (event instanceof PostCallEvent e) {
            // Agent调用完成
            String finalResponse = extractText(e.getFinalMessage());
            observabilityService.logContextChange(agentName, "AGENT_CALL_COMPLETE", 
                truncate(finalResponse, 200));
            return Mono.just(event);
        }
        
        if (event instanceof ErrorEvent e) {
            // 错误事件
            // 注意：ErrorEvent没有getToolName()方法，我们只能记录错误本身
            Throwable error = e.getError();
            // 尝试从错误消息中提取工具名称（如果错误消息包含工具信息）
            String errorMessage = error != null ? error.getMessage() : "Unknown error";
            String toolName = extractToolNameFromError(errorMessage);
            if (toolName != null) {
                observabilityService.logAgentCallError(agentName, extractTargetAgentName(toolName), 
                    toolName, error);
            } else {
                // 无法确定工具名称，记录通用错误
                observabilityService.logAgentCallError(agentName, "Unknown", "Unknown", error);
            }
            return Mono.just(event);
        }
        
        return Mono.just(event);
    }
    
    @Override
    public int priority() {
        // 低优先级，确保在其他hook之后执行，不影响业务逻辑
        return 500;
    }
    
    /**
     * 从工具名称提取目标Agent名称
     */
    private String extractTargetAgentName(String toolName) {
        // 工具名称到Agent名称的映射
        return switch (toolName) {
            case "define_theme", "get_themes", "define_worldview" -> "MetaAgent";
            case "manage_character" -> "CharacterAgent";
            case "generate_plot" -> "PlotAgent";
            case "manage_context" -> "ContextAgent";
            case "retrieve_knowledge" -> "KnowledgeBase";
            default -> toolName.replace("_", "").substring(0, 1).toUpperCase() + 
                       toolName.replace("_", "").substring(1) + "Agent";
        };
    }
    
    /**
     * 从消息列表中提取上下文
     */
    private String extractContext(List<Msg> messages) {
        if (messages == null || messages.isEmpty()) {
            return "(empty)";
        }
        
        StringBuilder context = new StringBuilder();
        for (Msg msg : messages) {
            String text = extractText(msg);
            if (text != null && !text.isEmpty()) {
                context.append(msg.getRole()).append(": ").append(truncate(text, 100)).append("; ");
            }
        }
        
        return context.length() > 0 ? context.toString() : "(empty)";
    }
    
    /**
     * 从消息中提取文本内容
     */
    private String extractText(Msg msg) {
        if (msg == null) {
            return null;
        }
        return msg.getTextContent();
    }
    
    /**
     * 从ToolResultBlock中提取文本内容
     */
    private String extractTextFromToolResult(ToolResultBlock result) {
        if (result == null || result.getOutput() == null || result.getOutput().isEmpty()) {
            return "";
        }
        
        StringBuilder text = new StringBuilder();
        for (ContentBlock block : result.getOutput()) {
            if (block instanceof TextBlock textBlock) {
                text.append(textBlock.getText());
            }
        }
        return text.toString();
    }
    
    /**
     * 截断文本
     */
    private String truncate(String text, int maxLength) {
        if (text == null) {
            return "(null)";
        }
        if (text.length() <= maxLength) {
            return text;
        }
        return text.substring(0, maxLength) + "...";
    }
    
    /**
     * 从错误消息中尝试提取工具名称
     */
    private String extractToolNameFromError(String errorMessage) {
        if (errorMessage == null || errorMessage.isEmpty()) {
            return null;
        }
        
        // 尝试匹配常见的工具调用错误模式
        // 例如："Error calling tool: define_theme" 或 "Tool 'manage_character' failed"
        String[] patterns = {
            "tool[\\s:]+([a-z_]+)",
            "calling[\\s]+([a-z_]+)",
            "'([a-z_]+)'[\\s]+failed",
            "Tool[\\s]+'([a-z_]+)'"
        };
        
        for (String pattern : patterns) {
            java.util.regex.Pattern p = java.util.regex.Pattern.compile(pattern, 
                java.util.regex.Pattern.CASE_INSENSITIVE);
            java.util.regex.Matcher m = p.matcher(errorMessage);
            if (m.find()) {
                return m.group(1);
            }
        }
        
        return null;
    }
}
