package io.agentscope.core.tool.subagent;

/**
 * Registry for the active SubAgentGovernance instance.
 */
public class SubAgentGovernanceRegistry {
    private static SubAgentGovernance governance = SubAgentGovernance.ALLOW_ALL;

    /**
     * Sets the active governance instance.
     * @param governance the governance instance to set
     */
    public static void setGovernance(SubAgentGovernance governance) {
        if (governance == null) {
            SubAgentGovernanceRegistry.governance = SubAgentGovernance.ALLOW_ALL;
        } else {
            SubAgentGovernanceRegistry.governance = governance;
        }
    }

    /**
     * Gets the active governance instance.
     * @return the active governance instance
     */
    public static SubAgentGovernance getGovernance() {
        return governance;
    }
}
