package io.agentscope.yourmythos.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;

/**
 * Configuration for agent governance switches from application.yml.
 */
@Component
@ConfigurationProperties(prefix = "agentscope.governance")
public class AgentGovernanceConfig {

    /**
     * Map of caller agent names to a map of sub-agent tool names and their enabled status.
     * Use "GLOBAL" as caller name for all agents.
     * 
     * Example in YAML:
     * agentscope:
     *   governance:
     *     switches:
     *       HostAgent:
     *         define_theme: false
     *       GLOBAL:
     *         some_subagent: false
     */
    private Map<String, Map<String, Boolean>> switches = new HashMap<>();

    public Map<String, Map<String, Boolean>> getSwitches() {
        return switches;
    }

    public void setSwitches(Map<String, Map<String, Boolean>> switches) {
        this.switches = switches;
    }
}
