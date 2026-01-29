package io.agentscope.yourmythos.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import io.agentscope.core.agent.Event;
import io.agentscope.core.agent.EventType;
import io.agentscope.core.message.ContentBlock;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.TextBlock;
import io.agentscope.core.message.ToolResultBlock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;

/**
 * 可观测性服务
 * 用于记录和追踪agent调用、事件流、上下文变化等
 */
@Service
public class ObservabilityService {
    
    private static final Logger logger = LoggerFactory.getLogger(ObservabilityService.class);
    private static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ofPattern("HH:mm:ss.SSS");
    private static final ObjectMapper jsonMapper = new ObjectMapper()
            .enable(SerializationFeature.INDENT_OUTPUT)
            .disable(SerializationFeature.FAIL_ON_EMPTY_BEANS);
    
    /**
     * 记录Agent调用开始
     */
    public void logAgentCallStart(String callerAgent, String targetAgent, String toolName, Map<String, Object> input) {
        String timestamp = LocalDateTime.now().format(TIME_FORMATTER);
        String message = (String) input.getOrDefault("message", "");
        String sessionId = (String) input.getOrDefault("session_id", "new");
        
        logger.info("━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━");
        logger.info("🔵 [{}] AGENT CALL START", timestamp);
        logger.info("   Caller: {} → Target: {} (via {})", callerAgent, targetAgent, toolName);
        logger.info("   Session: {}", sessionId);
        logger.info("   Input Message: {}", truncate(message, 200));
        logger.info("━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━");
    }
    
    /**
     * 记录Agent调用成功
     */
    public void logAgentCallSuccess(String callerAgent, String targetAgent, String toolName, ToolResultBlock result) {
        String timestamp = LocalDateTime.now().format(TIME_FORMATTER);
        String resultText = extractTextFromToolResult(result);
        
        // 提取session_id（如果存在）
        String sessionId = extractSessionId(resultText);
        
        logger.info("━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━");
        logger.info("🟢 [{}] AGENT CALL SUCCESS", timestamp);
        logger.info("   Caller: {} ← Target: {} (via {})", callerAgent, targetAgent, toolName);
        if (sessionId != null) {
            logger.info("   Session: {}", sessionId);
        }
        logger.info("   Result: {}", truncate(resultText, 300));
        logger.info("━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━");
    }
    
    /**
     * 记录Agent调用失败
     */
    public void logAgentCallError(String callerAgent, String targetAgent, String toolName, Throwable error) {
        String timestamp = LocalDateTime.now().format(TIME_FORMATTER);
        
        logger.error("━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━");
        logger.error("🔴 [{}] AGENT CALL ERROR", timestamp);
        logger.error("   Caller: {} → Target: {} (via {})", callerAgent, targetAgent, toolName);
        logger.error("   Error: {}", error.getMessage());
        logger.error("━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━", error);
    }
    
    /**
     * 记录事件流
     */
    public void logEvent(String agentName, Event event, String context) {
        String timestamp = LocalDateTime.now().format(TIME_FORMATTER);
        EventType eventType = event.getType();
        Msg msg = event.getMessage();
        String textContent = msg != null ? msg.getTextContent() : "";
        
        String emoji = getEventTypeEmoji(eventType);
        String eventTypeName = eventType.name();
        
        logger.debug("━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━");
        logger.debug("{} [{}] EVENT: {} - {}", emoji, timestamp, eventTypeName, agentName);
        if (context != null && !context.isEmpty()) {
            logger.debug("   Context: {}", context);
        }
        logger.debug("   Content: {}", truncate(textContent, 150));
        logger.debug("   IsLast: {}", event.isLast());
        logger.debug("━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━");
    }
    
    /**
     * 记录上下文变化
     */
    public void logContextChange(String agentName, String changeType, String description) {
        String timestamp = LocalDateTime.now().format(TIME_FORMATTER);
        
        logger.info("🔄 [{}] CONTEXT CHANGE - {}: {}", timestamp, agentName, changeType);
        logger.info("   {}", description);
    }
    
    /**
     * 记录推理过程（REASONING事件）
     */
    public void logReasoning(String agentName, String reasoningText) {
        String timestamp = LocalDateTime.now().format(TIME_FORMATTER);
        
        logger.info("💭 [{}] REASONING - {}", timestamp, agentName);
        logger.info("   {}", truncate(reasoningText, 500));
    }
    
    /**
     * 记录工具调用
     */
    public void logToolCall(String agentName, String toolName, Map<String, Object> params) {
        String timestamp = LocalDateTime.now().format(TIME_FORMATTER);
        
        logger.info("━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━");
        logger.info("🔧 [{}] TOOL CALL", timestamp);
        logger.info("   Agent: {}", agentName);
        logger.info("   Tool: {}", toolName);
        
        if (params != null && !params.isEmpty()) {
            String formattedInput = formatJson(params);
            logger.info("   Input Parameters:");
            // 按行打印，每行添加缩进
            String[] lines = formattedInput.split("\n");
            for (String line : lines) {
                logger.info("      {}", line);
            }
        } else {
            logger.info("   Input Parameters: (empty)");
        }
        logger.info("━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━");
    }
    
    /**
     * 记录工具结果
     */
    public void logToolResult(String agentName, String toolName, ToolResultBlock result) {
        String timestamp = LocalDateTime.now().format(TIME_FORMATTER);
        String resultText = extractTextFromToolResult(result);
        
        logger.info("━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━");
        logger.info("✅ [{}] TOOL RESULT", timestamp);
        logger.info("   Agent: {}", agentName);
        logger.info("   Tool: {}", toolName);
        
        if (result != null && result.getOutput() != null && !result.getOutput().isEmpty()) {
            logger.info("   Output:");
            // 尝试解析为 JSON 并格式化
            String formattedOutput = tryFormatAsJson(resultText);
            String[] lines = formattedOutput.split("\n");
            for (String line : lines) {
                logger.info("      {}", line);
            }
            
            // 如果输出很长，显示摘要
            if (resultText.length() > 500) {
                logger.info("   Output Summary: {} characters total", resultText.length());
            }
        } else {
            logger.info("   Output: (empty)");
        }
        logger.info("━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━");
    }
    
    /**
     * 记录工具流式执行块（用于流式工具调用）
     */
    public void logToolChunk(String agentName, String toolName, String chunkText) {
        String timestamp = LocalDateTime.now().format(TIME_FORMATTER);
        
        logger.debug("📦 [{}] TOOL CHUNK - {}: {}", timestamp, agentName, toolName);
        logger.debug("   Chunk: {}", truncate(chunkText, 200));
    }
    
    /**
     * 记录生成流程阶段
     */
    public void logGenerationPhase(String phase, String novelId, String description) {
        String timestamp = LocalDateTime.now().format(TIME_FORMATTER);
        
        logger.info("━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━");
        logger.info("📋 [{}] GENERATION PHASE: {}", timestamp, phase);
        logger.info("   Novel ID: {}", novelId);
        logger.info("   {}", description);
        logger.info("━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━");
    }
    
    /**
     * 从结果文本中提取session_id
     */
    private String extractSessionId(String resultText) {
        if (resultText == null || resultText.isEmpty()) {
            return null;
        }
        
        // 查找 "session_id: xxx" 模式
        int startIdx = resultText.indexOf("session_id:");
        if (startIdx >= 0) {
            int endIdx = resultText.indexOf('\n', startIdx);
            if (endIdx < 0) {
                endIdx = resultText.length();
            }
            String sessionLine = resultText.substring(startIdx, endIdx);
            String[] parts = sessionLine.split(":");
            if (parts.length >= 2) {
                return parts[1].trim();
            }
        }
        
        return null;
    }
    
    /**
     * 获取事件类型的emoji
     */
    private String getEventTypeEmoji(EventType eventType) {
        return switch (eventType) {
            case REASONING -> "💭";
            case TOOL_RESULT -> "🔧";
            case AGENT_RESULT -> "✨";
            case HINT -> "💡";
            case SUMMARY -> "📝";
            case ALL -> "🌐";
        };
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
     * 截断文本到指定长度
     */
    private String truncate(String text, int maxLength) {
        if (text == null) {
            return "(null)";
        }
        if (text.length() <= maxLength) {
            return text;
        }
        return text.substring(0, maxLength) + "... [truncated " + (text.length() - maxLength) + " chars]";
    }
    
    /**
     * 格式化对象为 JSON 字符串
     */
    private String formatJson(Object obj) {
        if (obj == null) {
            return "null";
        }
        try {
            return jsonMapper.writeValueAsString(obj);
        } catch (JsonProcessingException e) {
            // 如果无法序列化为 JSON，回退到 toString()
            return obj.toString();
        }
    }
    
    /**
     * 尝试将文本格式化为 JSON（如果是有效的 JSON）
     */
    private String tryFormatAsJson(String text) {
        if (text == null || text.trim().isEmpty()) {
            return "(empty)";
        }
        
        // 如果文本看起来像 JSON，尝试格式化
        String trimmed = text.trim();
        if ((trimmed.startsWith("{") && trimmed.endsWith("}")) ||
            (trimmed.startsWith("[") && trimmed.endsWith("]"))) {
            try {
                Object parsed = jsonMapper.readValue(trimmed, Object.class);
                return jsonMapper.writeValueAsString(parsed);
            } catch (JsonProcessingException e) {
                // 不是有效的 JSON，返回原文本（截断）
                return truncate(text, 1000);
            }
        }
        
        // 不是 JSON 格式，返回原文本（截断）
        return truncate(text, 1000);
    }
}
