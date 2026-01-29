package io.agentscope.yourmythos.config;

import io.agentscope.core.ReActAgent;
import io.agentscope.yourmythos.factory.AgentFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;

/**
 * Agent自动注册配置
 * 注意：由于AOP需要额外依赖，这里提供一个手动注册的辅助类
 * 各个Agent可以在createAgent方法中手动调用agentFactory进行注册
 */
@Configuration
@ConditionalOnProperty(name = "agent.registry.auto-register", havingValue = "true", matchIfMissing = true)
public class AgentAutoRegistrationConfig {
    
    @Autowired(required = false)
    private AgentFactory agentFactory;
    
    /**
     * 辅助方法：注册Agent
     * 各个Agent可以在createAgent方法中调用此方法
     */
    public void registerAgent(String agentName, String agentType, ReActAgent agent, String novelId) {
        if (agentFactory != null && agent != null) {
            try {
                agentFactory.createAndRegisterAgent(agentName, agentType, agent, novelId, true);
                System.out.println("Registered agent: " + agentName + " (type: " + agentType + ")");
            } catch (Exception e) {
                System.err.println("Failed to register agent: " + e.getMessage());
            }
        }
    }
}
