package io.agentscope.yourmythos.service;

import io.agentscope.core.ReActAgent;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Agent A2A服务器管理器
 * 管理所有Agent的A2A服务器实例
 */
@Service
public class AgentA2aServerManager {
    
    @Autowired
    private AgentRegistryService registryService;
    
    // 存储每个Agent的A2A服务器实例
    private final Map<String, AgentA2aServer> serverMap = new ConcurrentHashMap<>();
    
    /**
     * 启动Agent的A2A服务器
     */
    public void startAgentServer(String agentName, String agentType, ReActAgent agent, String novelId) {
        // 检查是否已启动
        if (serverMap.containsKey(agentName)) {
            System.out.println("Agent A2A server already started: " + agentName);
            return;
        }
        
        // 获取注册信息（包含端口）
        AgentRegistryService.AgentRegistrationInfo info = registryService.getAgentInfo(agentName);
        if (info == null) {
            // 如果未注册，先注册
            registryService.registerAgent(agentName, agentType, agent, novelId);
            info = registryService.getAgentInfo(agentName);
        }
        
        // 创建A2A服务器
        AgentA2aServer server = new AgentA2aServer(agentName, agentType, info.getPort(), agent);
        server.start();
        
        serverMap.put(agentName, server);
    }
    
    /**
     * 停止Agent的A2A服务器
     */
    public void stopAgentServer(String agentName) {
        AgentA2aServer server = serverMap.remove(agentName);
        if (server != null) {
            server.stop();
            registryService.deregisterAgent(agentName);
        }
    }
    
    /**
     * 检查服务器是否运行
     */
    public boolean isServerRunning(String agentName) {
        return serverMap.containsKey(agentName);
    }
    
    /**
     * 停止所有服务器
     */
    public void stopAllServers() {
        serverMap.keySet().forEach(this::stopAgentServer);
    }
}
