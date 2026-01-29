package io.agentscope.yourmythos.factory;

import io.agentscope.core.ReActAgent;
import io.agentscope.yourmythos.service.AgentA2aServerManager;
import io.agentscope.yourmythos.service.AgentRegistryService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Agent工厂
 * 创建Agent并自动注册到Nacos
 */
@Component
public class AgentFactory {
    
    @Autowired
    private AgentA2aServerManager serverManager;
    
    @Autowired
    private AgentRegistryService registryService;
    
    // 缓存已创建的Agent实例
    private final Map<String, ReActAgent> agentCache = new ConcurrentHashMap<>();
    
    /**
     * 创建Agent并注册到Nacos
     */
    public ReActAgent createAndRegisterAgent(String agentName, String agentType, 
                                            ReActAgent agent, String novelId, 
                                            boolean startA2aServer) {
        // 检查缓存
        if (agentCache.containsKey(agentName)) {
            return agentCache.get(agentName);
        }
        
        // 注册到Nacos
        registryService.registerAgent(agentName, agentType, agent, novelId);
        
        // 如果需要，启动A2A服务器
        if (startA2aServer) {
            serverManager.startAgentServer(agentName, agentType, agent, novelId);
        }
        
        // 缓存Agent实例
        agentCache.put(agentName, agent);
        
        return agent;
    }
    
    /**
     * 获取Agent（如果已创建）
     */
    public ReActAgent getAgent(String agentName) {
        return agentCache.get(agentName);
    }
    
    /**
     * 注销Agent
     */
    public void unregisterAgent(String agentName) {
        agentCache.remove(agentName);
        serverManager.stopAgentServer(agentName);
    }
    
    /**
     * 清理指定小说的所有Agent
     */
    public void clearAgentsForNovel(String novelId) {
        registryService.clearAgentsForNovel(novelId);
        // 清理缓存中相关的Agent
        agentCache.entrySet().removeIf(entry -> {
            AgentRegistryService.AgentRegistrationInfo info = registryService.getAgentInfo(entry.getKey());
            return info != null && novelId.equals(info.getNovelId());
        });
    }
}
