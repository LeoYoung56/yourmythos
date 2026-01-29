package io.agentscope.yourmythos.service;

import com.alibaba.nacos.api.naming.pojo.Instance;
import io.agentscope.core.ReActAgent;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Agent注册服务
 * 管理所有Agent的Nacos注册和发现
 */
@Service
public class AgentRegistryService {
    
    @Value("${agent.registry.base-port:17000}")
    private int basePort;
    
    @Value("${agent.registry.service-name-prefix:novel-agent}")
    private String serviceNamePrefix;
    
    @Autowired
    private NacosServiceRegistry nacosServiceRegistry;
    
    // 存储Agent实例和端口映射
    private final Map<String, AgentRegistrationInfo> agentRegistry = new ConcurrentHashMap<>();
    
    /**
     * Agent注册信息
     */
    public static class AgentRegistrationInfo {
        private final String agentName;
        private final String agentType;
        private final int port;
        private final ReActAgent agent;
        private final String novelId; // 如果Agent是novel-specific的
        
        public AgentRegistrationInfo(String agentName, String agentType, int port, 
                                   ReActAgent agent, String novelId) {
            this.agentName = agentName;
            this.agentType = agentType;
            this.port = port;
            this.agent = agent;
            this.novelId = novelId;
        }
        
        // Getters
        public String getAgentName() { return agentName; }
        public String getAgentType() { return agentType; }
        public int getPort() { return port; }
        public ReActAgent getAgent() { return agent; }
        public String getNovelId() { return novelId; }
    }
    
    /**
     * 注册Agent到Nacos
     */
    public void registerAgent(String agentName, String agentType, ReActAgent agent, String novelId) {
        // 检查是否已注册
        if (agentRegistry.containsKey(agentName)) {
            System.out.println("Agent already registered: " + agentName);
            return;
        }
        
        // 分配端口
        int port = allocatePort(agentName);
        
        // 创建服务名称
        String serviceName = serviceNamePrefix + "-" + agentType.toLowerCase();
        
        // 注册到Nacos
        Map<String, String> metadata = Map.of(
            "agentName", agentName,
            "agentType", agentType,
            "novelId", novelId != null ? novelId : ""
        );
        
        nacosServiceRegistry.register(serviceName, "localhost", port, metadata);
        
        // 保存注册信息
        agentRegistry.put(agentName, new AgentRegistrationInfo(agentName, agentType, port, agent, novelId));
        
        System.out.println("Agent registered: " + agentName + " (type: " + agentType + ", port: " + port + ")");
    }
    
    /**
     * 注销Agent
     */
    public void deregisterAgent(String agentName) {
        AgentRegistrationInfo info = agentRegistry.remove(agentName);
        if (info != null) {
            String serviceName = serviceNamePrefix + "-" + info.getAgentType().toLowerCase();
            nacosServiceRegistry.deregister(serviceName, "localhost", info.getPort());
            System.out.println("Agent deregistered: " + agentName);
        }
    }
    
    /**
     * 发现指定类型的Agent
     */
    public java.util.List<Instance> discoverAgents(String agentType) {
        String serviceName = serviceNamePrefix + "-" + agentType.toLowerCase();
        return nacosServiceRegistry.discover(serviceName);
    }
    
    /**
     * 发现所有Agent
     */
    public java.util.Map<String, java.util.List<Instance>> discoverAllAgents() {
        Map<String, java.util.List<Instance>> result = new ConcurrentHashMap<>();
        
        // 常见的Agent类型
        String[] agentTypes = {
            "plot", "character", "environment", "style", "mainplot", 
            "sideplot", "quality", "critic", "myth", "timeline",
            "knowledgegraph", "illustration", "peripheral", "narrativestructure",
            "worldview", "avatar"
        };
        
        for (String type : agentTypes) {
            java.util.List<Instance> instances = discoverAgents(type);
            if (!instances.isEmpty()) {
                result.put(type, instances);
            }
        }
        
        return result;
    }
    
    /**
     * 获取Agent注册信息
     */
    public AgentRegistrationInfo getAgentInfo(String agentName) {
        return agentRegistry.get(agentName);
    }
    
    /**
     * 分配端口（简单实现：basePort + hash(agentName) % 1000）
     */
    private int allocatePort(String agentName) {
        int hash = Math.abs(agentName.hashCode());
        return basePort + (hash % 1000);
    }
    
    /**
     * 清理指定小说的所有Agent注册
     */
    public void clearAgentsForNovel(String novelId) {
        agentRegistry.entrySet().removeIf(entry -> {
            AgentRegistrationInfo info = entry.getValue();
            if (novelId.equals(info.getNovelId())) {
                deregisterAgent(entry.getKey());
                return true;
            }
            return false;
        });
    }
}
