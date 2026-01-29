package io.agentscope.yourmythos.web.controller;

import com.alibaba.nacos.api.naming.pojo.Instance;
import io.agentscope.yourmythos.service.AgentDiscoveryService;
import io.agentscope.yourmythos.service.AgentRegistryService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * Agent注册和发现控制器
 * 提供Agent注册、发现、查询等API
 */
@RestController
@RequestMapping("/api/agents")
public class AgentRegistryController {
    
    @Autowired
    private AgentRegistryService registryService;
    
    @Autowired
    private AgentDiscoveryService discoveryService;
    
    /**
     * 发现指定类型的Agent
     */
    @GetMapping("/discover/{agentType}")
    public ResponseEntity<List<Instance>> discoverAgents(@PathVariable String agentType) {
        return ResponseEntity.ok(discoveryService.discoverAgents(agentType));
    }
    
    /**
     * 发现所有Agent
     */
    @GetMapping("/discover")
    public ResponseEntity<Map<String, List<Instance>>> discoverAllAgents() {
        return ResponseEntity.ok(discoveryService.discoverAllAgents());
    }
    
    /**
     * 获取Agent信息
     */
    @GetMapping("/info/{agentName}")
    public ResponseEntity<AgentRegistryService.AgentRegistrationInfo> getAgentInfo(@PathVariable String agentName) {
        AgentRegistryService.AgentRegistrationInfo info = registryService.getAgentInfo(agentName);
        if (info != null) {
            return ResponseEntity.ok(info);
        }
        return ResponseEntity.notFound().build();
    }
    
    /**
     * 获取Agent服务URL
     */
    @GetMapping("/url/{agentName}")
    public ResponseEntity<Map<String, String>> getAgentServiceUrl(@PathVariable String agentName) {
        String url = discoveryService.getAgentServiceUrl(agentName);
        if (url != null) {
            return ResponseEntity.ok(Map.of("url", url));
        }
        return ResponseEntity.notFound().build();
    }
}
