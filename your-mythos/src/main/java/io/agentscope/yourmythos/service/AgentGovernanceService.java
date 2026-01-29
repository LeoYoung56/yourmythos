package io.agentscope.yourmythos.service;

import io.agentscope.core.agent.Agent;
import io.agentscope.core.tool.subagent.SubAgentGovernance;
import io.agentscope.core.tool.subagent.SubAgentGovernanceRegistry;
import io.agentscope.yourmythos.config.AgentGovernanceConfig;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * Service for governing agent-to-agent calls.
 * Implements the SubAgentGovernance interface from AgentScope Core.
 */
@Service
public class AgentGovernanceService implements SubAgentGovernance {

    @Autowired
    private AgentGovernanceConfig governanceConfig;

    // callerName -> (subagentToolName -> enabled)
    private final ConcurrentMap<String, ConcurrentMap<String, Boolean>> controlMap = new ConcurrentHashMap<>();

    @PostConstruct
    public void init() {
        // Load switches from YAML config
        Map<String, Map<String, Boolean>> yamlSwitches = governanceConfig.getSwitches();
        if (yamlSwitches != null) {
            yamlSwitches.forEach((caller, subagentMap) -> {
                ConcurrentMap<String, Boolean> map = new ConcurrentHashMap<>(subagentMap);
                controlMap.put(caller, map);
            });
        }

        // Register this service as the global governance instance
        SubAgentGovernanceRegistry.setGovernance(this);
    }

    /**
     * Sets the status of a switch.
     *
     * @param callerName The name of the calling agent (or "GLOBAL" for all)
     * @param subagentToolName The name of the sub-agent tool
     * @param enabled Whether it's enabled
     */
    public void setSwitch(String callerName, String subagentToolName, boolean enabled) {
        controlMap.computeIfAbsent(callerName, k -> new ConcurrentHashMap<>()).put(subagentToolName, enabled);
    }

    @Override
    public Mono<Boolean> isAllowed(Agent caller, String subagentToolName) {
        String callerName = caller != null ? caller.getName() : "unknown";
        
        // 1. Check specific caller switch
        ConcurrentMap<String, Boolean> callerSwitches = controlMap.get(callerName);
        if (callerSwitches != null && callerSwitches.containsKey(subagentToolName)) {
            return Mono.just(callerSwitches.get(subagentToolName));
        }
        
        // 2. Check global switch
        ConcurrentMap<String, Boolean> globalSwitches = controlMap.get("GLOBAL");
        if (globalSwitches != null && globalSwitches.containsKey(subagentToolName)) {
            return Mono.just(globalSwitches.get(subagentToolName));
        }
        
        // Default to enabled
        return Mono.just(true);
    }

    /**
     * Resets all switches.
     */
    public void resetAll() {
        controlMap.clear();
    }
}
