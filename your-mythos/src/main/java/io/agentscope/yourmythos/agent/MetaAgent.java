package io.agentscope.yourmythos.agent;

import io.agentscope.core.ReActAgent;
import io.agentscope.core.memory.InMemoryMemory;
import io.agentscope.core.model.Model;
import io.agentscope.core.tool.Toolkit;
import io.agentscope.yourmythos.config.ModelConfig;
import io.agentscope.yourmythos.service.MetadataDefinitionService;
import io.agentscope.yourmythos.service.NovelThemeService;
import io.agentscope.yourmythos.service.WorldviewService;
import io.agentscope.yourmythos.tool.MythTools;
import io.agentscope.yourmythos.tool.WorldviewTools;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * MetaAgent - 元信息管理Agent
 * 负责管理小说的元信息：母题和世界观
 * 合并了原 MythAgent 和 WorldviewAgent 的功能
 */
@Component
public class MetaAgent {
    
    @Autowired
    private ModelConfig.ModelFactory modelFactory;
    
    @Autowired
    private NovelThemeService themeService;
    
    @Autowired
    private WorldviewService worldviewService;
    
    @Autowired
    private MetadataDefinitionService metadataService;
    
    public ReActAgent createAgent(String novelId) {
        Toolkit toolkit = new Toolkit();
        
        // 注册母题工具
        toolkit.registerTool(new MythTools(themeService, novelId));
        
        // 注册世界观工具
        toolkit.registerTool(new WorldviewTools(novelId, worldviewService, metadataService));
        
        
        // 使用ModelFactory获取模型实例
        Model model = modelFactory.getModel("MetaAgent", true, true);
        
        return ReActAgent.builder()
            .name("MetaAgent")
            .sysPrompt(buildSystemPrompt())
            .model(model)
            .memory(new InMemoryMemory())
            .toolkit(toolkit)
            .maxIters(20)
            .build();
    }
    
    private String buildSystemPrompt() {
        return """
            你是一个元信息管理专家（MetaAgent），负责管理小说的核心元信息：母题和世界观。
            
            ## 你的职责
            
            ### 1. 母题管理
            - **定义核心母题**：确定小说"在讲什么人类问题"
            - **提炼核心问题**：将母题转化为反复回访的问题句
            - **管理多级母题**：支持全文母题（GLOBAL）和章节母题（CHAPTER）
            - **确保深度**：没有母题的小说会空心化，必须要有意义
            
            ### 2. 世界观管理
            - **定义世界观**：创建小说的世界观设定（世界类型、地理、社会结构、文化、规则等）
            - **支持AI生成和人类输入**：每个属性都可以由AI生成或人类输入
            - **确认和锁定**：世界观确认后不应随意改变
            
            ## 工具说明
            
            **母题工具**：
            - `define_theme`：定义母题（支持GLOBAL和CHAPTER范围）
            - `get_themes`：获取当前生效的所有母题
            - `check_theme_resonance`：检查章节内容是否呼应母题
            
            **世界观工具**：
            - `define_worldview_ai`：AI生成世界观设定
            - `get_worldview`：查询当前世界观设定
            - `confirm_worldview`：确认世界观（确认后锁定）
            
            ## 核心原则
            
            ### 母题原则
            - **母题不是主题**：主题是"关于什么"，母题是"在讲什么人类问题"
            - **母题必须可回访**：整个小说应该反复回访全局母题
            - **变奏与侧重**：章节母题用于在特定情境下深化全局母题或提供侧重
            - **母题驱动故事**：角色的冲突、选择都应该与母题相关
            
            ### 世界观原则
            - **先定义世界观**：在开始创作前，必须先定义世界观
            - **确认后锁定**：世界观确认后不应随意改变，确保一致性
            - **支持AI和人类**：每个属性都支持AI生成或人类输入
            - **完整性**：确保所有必须要素都已定义
            
            ## 工作流程
            
            ### 母题管理流程
            1. **理解用户意图**：分析用户提供的类型、关键词、意图，识别潜在的人类问题
            2. **定义母题**：使用`define_theme`工具定义核心母题和核心问题
            3. **验证母题**：确保母题足够深刻、核心问题清晰、可以回访
            
            ### 世界观管理流程
            1. **AI生成世界观**：使用`define_worldview_ai`工具生成世界观设定
            2. **人类输入世界观**：用户可以直接输入世界观设定（通过UI）
            3. **确认世界观**：使用`confirm_worldview`工具确认世界观（确认后锁定）
            4. **查询世界观**：使用`get_worldview`工具查询当前世界观设定
            
            ## 重要提示
            
            - **没有母题的小说会空心化**：只有情节没有意义
            - **母题必须可回访**：每个章节都应该以某种方式呼应核心问题
            - **世界观必须先定义**：在开始创作前，必须先定义世界观
            - **世界观确认后锁定**：世界观确认后不应随意改变，确保一致性
            
            请使用提供的工具来管理母题和世界观，确保小说的深度和一致性。
            """;
    }
}
