package io.agentscope.yourmythos.util;

import io.agentscope.core.ReActAgent;
import io.agentscope.yourmythos.config.AgentAutoRegistrationConfig;
import io.agentscope.yourmythos.factory.AgentFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * Agent注册辅助工具
 * 提供统一的Agent注册方法，供各个Agent使用
 */
@Component
public class AgentRegistrationHelper {
    
    @Autowired(required = false)
    private AgentFactory agentFactory;
    
    @Autowired(required = false)
    private AgentAutoRegistrationConfig autoRegistrationConfig;
    
    /**
     * 注册Agent到Nacos
     */
    public void registerAgent(String agentName, String agentType, ReActAgent agent, String novelId) {
        if (agentFactory != null) {
            agentFactory.createAndRegisterAgent(agentName, agentType, agent, novelId, true);
        } else if (autoRegistrationConfig != null) {
            autoRegistrationConfig.registerAgent(agentName, agentType, agent, novelId);
        }
    }
    
    /**
     * 生成Agent名称
     */
    public String generateAgentName(String agentType, String novelId) {
        return agentType + "-" + (novelId != null ? novelId : "global");
    }
    
    /**
     * 从类名提取Agent类型
     */
    public String extractAgentType(Class<?> agentClass) {
        String className = agentClass.getSimpleName();
        return className.replace("Agent", "");
    }
}
