package io.agentscope.yourmythos.web.controller;

import io.agentscope.yourmythos.service.AgentGovernanceService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * REST API for governing agent access.
 */
@RestController
@RequestMapping("/api/governance")
public class GovernanceController {

    @Autowired
    private AgentGovernanceService governanceService;

    /**
     * Set a switch for a specific agent.
     * 
     * Example: POST /api/governance/switch?caller=HostAgent&subagent=define_theme&enabled=false
     */
    @PostMapping("/switch")
    public void setSwitch(@RequestParam String caller, 
                          @RequestParam String subagent, 
                          @RequestParam boolean enabled) {
        governanceService.setSwitch(caller, subagent, enabled);
    }

    /**
     * Set a global switch for all agents.
     * 
     * Example: POST /api/governance/global-switch?subagent=define_theme&enabled=false
     */
    @PostMapping("/global-switch")
    public void setGlobalSwitch(@RequestParam String subagent, 
                                @RequestParam boolean enabled) {
        governanceService.setSwitch("GLOBAL", subagent, enabled);
    }

    /**
     * Reset all governance switches.
     */
    @PostMapping("/reset")
    public void reset() {
        governanceService.resetAll();
    }
}
