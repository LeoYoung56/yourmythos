package io.agentscope.yourmythos.service;

import com.alibaba.nacos.api.naming.pojo.Instance;
import io.agentscope.core.a2a.agent.A2aAgent;
import io.agentscope.core.a2a.agent.card.AgentCardResolver;
import io.agentscope.core.nacos.a2a.discovery.NacosAgentCardResolver;
import com.alibaba.nacos.api.PropertyKeyConst;
import com.alibaba.nacos.api.ai.AiFactory;
import com.alibaba.nacos.api.ai.AiService;
import com.alibaba.nacos.api.exception.NacosException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import jakarta.annotation.PostConstruct;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Agent发现服务
 * 用于发现和调用其他Agent（通过Nacos和A2A协议）
 */
@Service
public class AgentDiscoveryService {
    
    @Value("${agentscope.a2a.nacos.server-addr:127.0.0.1:8848}")
    private String nacosServerAddr;
    
    @Value("${agentscope.a2a.nacos.namespace:public}")
    private String nacosNamespace;
    
    @Autowired
    private AgentRegistryService registryService;
    
    private AiService aiService;
    private NacosAgentCardResolver agentCardResolver;
    
    // 缓存已创建的A2A Agent
    private final Map<String, A2aAgent> a2aAgentCache = new ConcurrentHashMap<>();
    
    @PostConstruct
    public void init() {
        try {
            Properties properties = new Properties();
            properties.put(PropertyKeyConst.SERVER_ADDR, nacosServerAddr);
            properties.put(PropertyKeyConst.NAMESPACE, nacosNamespace);
            
            aiService = AiFactory.createAiService(properties);
            agentCardResolver = new NacosAgentCardResolver(aiService);
            
            System.out.println("AgentDiscoveryService initialized: serverAddr=" + nacosServerAddr);
        } catch (NacosException e) {
            System.err.println("Failed to initialize AgentDiscoveryService: " + e.getMessage());
        }
    }
    
    /**
     * 发现指定类型的Agent
     */
    public List<Instance> discoverAgents(String agentType) {
        return registryService.discoverAgents(agentType);
    }
    
    /**
     * 发现所有Agent
     */
    public Map<String, List<Instance>> discoverAllAgents() {
        return registryService.discoverAllAgents();
    }
    
    /**
     * 创建A2A Agent（用于调用远程Agent）
     */
    public A2aAgent createA2aAgent(String agentName) {
        // 检查缓存
        if (a2aAgentCache.containsKey(agentName)) {
            return a2aAgentCache.get(agentName);
        }
        
        if (agentCardResolver == null) {
            throw new RuntimeException("AgentDiscoveryService not initialized");
        }
        
        // 创建A2A Agent
        A2aAgent a2aAgent = A2aAgent.builder()
            .name(agentName)
            .agentCardResolver(agentCardResolver)
            .build();
        
        // 缓存
        a2aAgentCache.put(agentName, a2aAgent);
        
        return a2aAgent;
    }
    
    /**
     * 根据Agent类型创建A2A Agent
     */
    public A2aAgent createA2aAgentByType(String agentType, String novelId) {
        String agentName = agentType + "-" + novelId;
        return createA2aAgent(agentName);
    }
    
    /**
     * 获取Agent服务URL
     */
    public String getAgentServiceUrl(String agentName) {
        AgentRegistryService.AgentRegistrationInfo info = registryService.getAgentInfo(agentName);
        if (info != null) {
            return "http://localhost:" + info.getPort();
        }
        
        // 如果本地没有，尝试从Nacos发现
        String agentType = extractAgentType(agentName);
        List<Instance> instances = discoverAgents(agentType);
        if (!instances.isEmpty()) {
            Instance instance = instances.get(0);
            return "http://" + instance.getIp() + ":" + instance.getPort();
        }
        
        return null;
    }
    
    /**
     * 从Agent名称提取类型
     */
    private String extractAgentType(String agentName) {
        if (agentName.contains("-")) {
            return agentName.split("-")[0];
        }
        return agentName.replace("Agent", "");
    }
}
