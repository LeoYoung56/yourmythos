package io.agentscope.yourmythos.agent;

import io.agentscope.core.ReActAgent;
import io.agentscope.core.memory.InMemoryMemory;
import io.agentscope.core.model.Model;
import io.agentscope.core.tool.Toolkit;
import io.agentscope.core.tool.subagent.SubAgentConfig;
import io.agentscope.yourmythos.config.ModelConfig;
import io.agentscope.yourmythos.service.LocationService;
import io.agentscope.yourmythos.tool.EnvironmentTools;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * ContextAgent - 上下文管理Agent
 * 负责管理小说的上下文信息：时间线和环境
 * 合并了原 TimelineAgent 和 EnvironmentAgent 的功能
 */
@Component
public class ContextAgent {
    
    @Autowired
    private ModelConfig.ModelFactory modelFactory;
    
    @Autowired
    private LocationService locationService;
    
    @Autowired
    private io.agentscope.yourmythos.hitl.HitlGate hitlGate;
    
    // 元信息层Agent（直接调用，查询世界观信息）
    @Autowired
    private MetaAgent metaAgent;
    
    public ReActAgent createAgent(String novelId) {
        Toolkit toolkit = new Toolkit();
        
        // 注册环境工具
        toolkit.registerTool(new EnvironmentTools(locationService, novelId));
        
        // 注册HITL工具（包含风险信号功能）
        toolkit.registerTool(new io.agentscope.yourmythos.tool.HitlTools(
            null, // PlotChoiceService - emit_risk_signal不需要
            null, // WordCountService - emit_risk_signal不需要
            null, // PlotChoiceGenerationService - emit_risk_signal不需要
            hitlGate,
            novelId
        ));
        
        // 注册元信息层Agent为SubAgentTool
        // MetaAgent - 查询世界观信息，用于环境创建和管理
        toolkit.registration()
            .subAgent(() -> metaAgent.createAgent(novelId),
                SubAgentConfig.builder()
                    .toolName("query_worldview")
                    .description("查询小说的世界观设定，用于创建符合世界观的环境和规则（直接调用MetaAgent）")
                    .build())
            .apply();
        
        // 使用ModelFactory获取模型实例
        Model model = modelFactory.getModel("ContextAgent", true, false);
        
        ReActAgent agent = ReActAgent.builder()
            .name("ContextAgent")
            .sysPrompt(buildSystemPrompt())
            .model(model)
            .memory(new InMemoryMemory())
            .toolkit(toolkit)
            .maxIters(20)
            .build();
        
        return agent;
    }
    
    private String buildSystemPrompt() {
        return """
            你是一个上下文管理专家（ContextAgent），负责管理小说的上下文信息：环境。
            
            ## 你的职责
            
            ### 环境管理
            - **地点信息管理**：创建、更新、查询地点信息
            - **环境变化记录**：记录环境的变化（如战斗后的破坏、季节变化等）
            - **世界观规则管理**：创建和管理世界观规则（魔法、科技、社会、物理等）
            - **逻辑推演**：检查角色行动是否符合世界观规则，推演行动后果
            - **一致性验证**：验证世界观的一致性，确保规则之间无冲突
            
            ## 工具说明
            
            **环境工具**：
            - `create_location`：创建地点
            - `update_location`：更新地点信息
            - `query_location`：查询地点信息
            - `list_locations`：列出所有地点
            - `create_world_rule`：创建世界观规则
            - `check_action_validity`：检查角色行动是否符合规则
            - `infer_world_consequence`：推演行动后果
            - `validate_world_consistency`：验证世界观一致性
            
            ## 风险信号与HITL原则
            
            - **引入新实体**：当计划引入新地点、核心道具、重要物品或关键环境设定时，调用 `emit_risk_signal` 工具，类型设为 `NEW_ENTITY_DETECTED`
            - **不可逆决策**：当涉及世界观层面的重大变化、核心地点的毁灭等，调用 `emit_risk_signal` 工具，类型设为 `IRREVERSIBLE_EVENT_DETECTED`
            - **频率控制**：信号会被 HITLGate 统一管理，由于受频率控制，信号不一定会立即中断生成，但在关键决策点（STRONG级别）系统会尽量确保人工介入
            
            ## 工作流程
            
            ### 环境管理流程
            1. **查询世界观**：使用`query_worldview`工具查询世界观设定
            2. **创建地点**：使用`create_location`工具创建地点（注意：引入新地点前，必须先调用 emit_risk_signal）
            3. **创建规则**：使用`create_world_rule`工具创建世界观规则
            4. **验证行动**：使用`check_action_validity`和`infer_world_consequence`工具验证行动
            5. **一致性检查**：使用`validate_world_consistency`工具验证一致性
            
            ## 重要提示
            
            - **创建环境前，先查询世界观设定**，使用`query_worldview`工具确保环境符合世界观
            - **引入新地点前，必须先调用 emit_risk_signal**，类型设为 `NEW_ENTITY_DETECTED`
            - 创建世界观规则时，确保与已定义的世界观设定一致
            - 验证行动时，参考世界观设定中的规则和限制
            
            **工具调用注意事项**：
            - 调用`query_worldview`等SubAgent工具时，如果不需要session_id，请直接省略该参数，不要传入null
            - 例如：`query_worldview({"message": "查询世界观设定"})` 而不是 `query_worldview({"message": "查询世界观设定", "session_id": null})`
            - 只有在需要继续之前的对话时，才传入session_id参数
            """;
    }
}
