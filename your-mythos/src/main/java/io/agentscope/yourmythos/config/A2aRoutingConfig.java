package io.agentscope.yourmythos.config;

import io.agentscope.core.ReActAgent;
import io.agentscope.core.a2a.agent.A2aAgent;
import io.agentscope.core.a2a.agent.card.AgentCardResolver;
import io.agentscope.core.a2a.agent.card.WellKnownAgentCardResolver;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Map;

/**
 * A2A路由配置
 * 配置各个Agent的A2A客户端，供HostAgent调用
 * 
 * 注意：在实际部署中，每个agent可以作为独立的A2A服务运行在不同端口
 * 或者使用Nacos进行服务发现。这里使用本地well-known路径进行路由。
 */
@Configuration
public class A2aRoutingConfig {
    
    @Value("${server.port:8080}")
    private int serverPort;
    
    /**
     * 创建本地AgentCardResolver
     * 在实际部署中，可以使用NacosAgentCardResolver进行服务发现
     */
    private AgentCardResolver createLocalResolver(String agentName) {
        String baseUrl = "http://localhost:" + serverPort;
        return WellKnownAgentCardResolver.builder()
            .baseUrl(baseUrl)
            .relativeCardPath("/.well-known/agent-card.json")
            .authHeaders(Map.of("X-Agent-Name", agentName))
            .build();
    }
    
    @Bean
    public A2aAgent characterA2aAgent() {
        return A2aAgent.builder()
            .name("CharacterAgent")
            .agentCardResolver(createLocalResolver("CharacterAgent"))
            .build();
    }
    
    @Bean
    public A2aAgent plotA2aAgent() {
        return A2aAgent.builder()
            .name("PlotAgent")
            .agentCardResolver(createLocalResolver("PlotAgent"))
            .build();
    }
    
    @Bean
    public A2aAgent metaA2aAgent() {
        return A2aAgent.builder()
            .name("MetaAgent")
            .agentCardResolver(createLocalResolver("MetaAgent"))
            .build();
    }
    
    @Bean
    public A2aAgent contextA2aAgent() {
        return A2aAgent.builder()
            .name("ContextAgent")
            .agentCardResolver(createLocalResolver("ContextAgent"))
            .build();
    }
}
