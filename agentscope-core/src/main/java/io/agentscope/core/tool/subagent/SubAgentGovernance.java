package io.agentscope.core.tool.subagent;

import io.agentscope.core.agent.Agent;
import reactor.core.publisher.Mono;

/**
 * Interface for governing access to sub-agents.
 */
public interface SubAgentGovernance {
    /**
     * Checks if the caller agent is allowed to call the sub-agent.
     *
     * @param caller The agent making the call
     * @param subagentToolName The name of the sub-agent tool being called
     * @return Mono emitting true if allowed, false otherwise
     */
    Mono<Boolean> isAllowed(Agent caller, String subagentToolName);

    /**
     * Default implementation that allows everything.
     */
    SubAgentGovernance ALLOW_ALL = (caller, subagentToolName) -> Mono.just(true);
}
