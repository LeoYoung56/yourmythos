package io.agentscope.yourmythos.hook;

import io.agentscope.core.hook.*;
import io.agentscope.yourmythos.service.ChatSystemMessageService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

import java.util.concurrent.ConcurrentHashMap;

/**
 * Hook for emitting system messages to chat SSE stream.
 * Messages are emitted without storing in agent history.
 */
@Component
public class ChatSystemMessageHook implements Hook {
    
    @Autowired
    private ChatSystemMessageService systemMessageService;
    
    // Store sessionId per agent to map agent calls to sessions
    // This is set when creating agents in GenerationService
    private final ConcurrentHashMap<String, String> agentToSessionMap = new ConcurrentHashMap<>();
    
    /**
     * Associate an agent with a session ID.
     */
    public void associateAgent(String agentId, String sessionId) {
        agentToSessionMap.put(agentId, sessionId);
    }
    
    /**
     * Remove agent association.
     */
    public void removeAgent(String agentId) {
        agentToSessionMap.remove(agentId);
    }
    
    /**
     * Get session ID for an agent.
     */
    private String getSessionId(HookEvent event) {
        String agentId = null;
        if (event instanceof PreCallEvent) {
            agentId = ((PreCallEvent) event).getAgent().getAgentId();
        } else if (event instanceof PreReasoningEvent) {
            agentId = ((PreReasoningEvent) event).getAgent().getAgentId();
        } else if (event instanceof PreActingEvent) {
            agentId = ((PreActingEvent) event).getAgent().getAgentId();
        }
        
        if (agentId != null) {
            return agentToSessionMap.get(agentId);
        }
        return null;
    }
    
    @Override
    public <T extends HookEvent> Mono<T> onEvent(T event) {
        // Only handle PreCallEvent and PreActingEvent
        if (event instanceof PreCallEvent e) {
            String sessionId = getSessionId(event);
            if (sessionId != null && systemMessageService != null) {
                String agentName = e.getAgent().getName();
                // 只对HostAgent发送系统消息，子agent的调用通过PreActingEvent处理
                if ("HostAgent".equals(agentName)) {
                    systemMessageService.emitSystemMessage(sessionId, 
                        String.format("正在调用 Agent: %s", agentName));
                }
            }
            return Mono.just(event);
        }
        
        if (event instanceof PreActingEvent e) {
            String sessionId = getSessionId(event);
            String toolName = e.getToolUse().getName();
            
            // 调试日志
            System.out.println("[ChatSystemMessageHook] PreActingEvent: toolName=" + toolName + ", sessionId=" + sessionId);
            
            if (sessionId != null && systemMessageService != null) {
                // 如果是SubAgentTool调用，提取子agent名称
                // SubAgentTool的工具名称通常是 define_theme-agent-tool, manage_character-agent-tool 等
                String displayName = toolName;
                if (toolName != null && toolName.endsWith("-agent-tool")) {
                    // 提取子agent名称，例如：define_theme-agent-tool -> MetaAgent (define_theme)
                    String baseName = toolName.replace("-agent-tool", "");
                    String agentDisplayName = extractAgentDisplayName(baseName);
                    String message = String.format("正在调用 Agent: %s (工具: %s)", agentDisplayName, baseName);
                    System.out.println("[ChatSystemMessageHook] Emitting system message: " + message);
                    systemMessageService.emitSystemMessage(sessionId, message);
                } else {
                    // 普通工具调用
                    String message = String.format("正在调用工具: %s", toolName);
                    System.out.println("[ChatSystemMessageHook] Emitting system message: " + message);
                    systemMessageService.emitSystemMessage(sessionId, message);
                }
            } else {
                System.out.println("[ChatSystemMessageHook] Cannot emit system message: sessionId=" + sessionId + ", systemMessageService=" + systemMessageService);
            }
            return Mono.just(event);
        }
        
        return Mono.just(event);
    }
    
    /**
     * 从工具名称提取Agent显示名称
     */
    private String extractAgentDisplayName(String toolName) {
        if (toolName == null) {
            return "Unknown";
        }
        
        // 工具名称到Agent名称的映射
        if (toolName.startsWith("define_theme") || toolName.startsWith("get_themes") || 
            toolName.startsWith("define_worldview")) {
            return "MetaAgent";
        } else if (toolName.startsWith("manage_character")) {
            return "CharacterAgent";
        } else if (toolName.startsWith("generate_plot")) {
            return "PlotAgent";
        } else if (toolName.startsWith("manage_context") || toolName.startsWith("query_environment")) {
            return "ContextAgent";
        } else if (toolName.startsWith("retrieve_knowledge") || toolName.startsWith("query_knowledge")) {
            return "KnowledgeBase";
        }
        
        // 默认：将工具名称转换为Agent名称
        String[] parts = toolName.split("_");
        if (parts.length > 0) {
            String firstPart = parts[0];
            return firstPart.substring(0, 1).toUpperCase() + firstPart.substring(1) + "Agent";
        }
        
        return "UnknownAgent";
    }
    
    @Override
    public int priority() {
        // High priority to ensure system messages are sent early
        return 50;
    }
}
