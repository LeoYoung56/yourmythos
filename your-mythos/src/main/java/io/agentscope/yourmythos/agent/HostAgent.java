package io.agentscope.yourmythos.agent;

import io.agentscope.core.ReActAgent;
import io.agentscope.core.hook.Hook;
import io.agentscope.core.hook.HookEvent;
import io.agentscope.core.hook.PostActingEvent;
import io.agentscope.core.memory.InMemoryMemory;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.MsgRole;
import io.agentscope.core.message.TextBlock;
import io.agentscope.core.model.Model;
import io.agentscope.core.model.StructuredOutputReminder;
import io.agentscope.core.plan.PlanNotebook;
import io.agentscope.core.tool.Toolkit;
import io.agentscope.core.tool.subagent.SubAgentConfig;
import io.agentscope.yourmythos.config.ModelConfig;
import io.agentscope.yourmythos.hook.ObservabilityHook;
import io.agentscope.yourmythos.hook.UserProgressHook;
import io.agentscope.yourmythos.hook.ChatSystemMessageHook;
import io.agentscope.yourmythos.hook.PlanExecutionHitlHook;
import io.agentscope.yourmythos.hook.HostAgentConfirmationHook;
import io.agentscope.yourmythos.service.PlanningService;
import io.agentscope.yourmythos.service.PlotChoiceService;
import io.agentscope.yourmythos.service.WordCountService;
import io.agentscope.yourmythos.tool.UserConfirmationTool;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * HostAgent - 系统协调者，负责协调所有子Agent
 * 
 * 使用A2A（Agent-to-Agent）方式直接协调所有子Agent，每次调用都是独立的，不维护对话状态。
 */
@Component
public class HostAgent {
    
    @Autowired
    private ModelConfig.ModelFactory modelFactory;
    
    // 当前处理的novelId（用于System Prompt）
    private String currentNovelId;
    
    // 可观测性Hook
    @Autowired
    private ObservabilityHook observabilityHook;

    // 用户进度Hook
    @Autowired
    private ObjectProvider<UserProgressHook> userProgressHookProvider;
    
    // 系统消息Hook（用于emit系统消息到SSE流）
    @Autowired
    private ChatSystemMessageHook systemMessageHook;
    
    // 规划执行确认Hook
    @Autowired
    private PlanExecutionHitlHook planExecutionHitlHook;
    
    // HostAgent确认询问Hook
    @Autowired(required = false)
    private HostAgentConfirmationHook hostAgentConfirmationHook;
    
    // PlanningService for broadcasting plan changes
    @Autowired
    private PlanningService planningService;
    
    @Autowired
    private PlotChoiceService plotChoiceService;
    
    @Autowired
    private WordCountService wordCountService;
    
    // 规划工具名称集合
    private static final Set<String> PLAN_TOOL_NAMES =
            Set.of(
                    "create_plan",
                    "update_plan_info",
                    "revise_current_plan",
                    "update_subtask_state",
                    "finish_subtask",
                    "get_subtask_count",
                    "finish_plan",
                    "view_subtasks",
                    "view_historical_plans",
                    "recover_historical_plan");
    
    // 本地Agent工厂（精简后）
    private final MetaAgent metaAgent;  // 元信息管理（合并 MythAgent + WorldviewAgent）
    private final CharacterAgent characterAgent;
    private final PlotAgent plotAgent;  // 剧情生成（整合 MainPlotAgent + SidePlotAgent + KnowledgeGraphAgent）
    private final ContextAgent contextAgent;  // 上下文管理（EnvironmentAgent）
    
    public HostAgent(
            MetaAgent metaAgent,
            CharacterAgent characterAgent,
            PlotAgent plotAgent,
            ContextAgent contextAgent) {
        this.metaAgent = metaAgent;
        this.characterAgent = characterAgent;
        this.plotAgent = plotAgent;
        this.contextAgent = contextAgent;
    }
    
    /**
     * 创建HostAgent实例
     * 使用A2A（Agent-to-Agent）方式直接协调所有子Agent
     */
    public ReActAgent createHostAgent(String novelId) {
        // 存储novelId供System Prompt使用
        this.currentNovelId = novelId;
        Toolkit toolkit = new Toolkit();
        
        // 创建 PlanNotebook 实例
        PlanNotebook planNotebook = PlanNotebook.builder().build();
        
        // 如果 PlanningService 存在，设置 PlanNotebook
        if (planningService != null) {
            planningService.setPlanNotebook(novelId, planNotebook);
        }
        
        // 使用 SubAgentTool 注册所有Agent（A2A方式，每次调用都是新session，无状态）
        // MetaAgent - 元信息管理（母题+世界观）
        toolkit.registration()
            .subAgent(() -> metaAgent.createAgent(novelId),
                SubAgentConfig.builder()
                    .toolName("define_theme-agent-tool")
                    .description("定义小说的核心母题和核心问题。如果 get_themes 返回为空，必须先定义母题。")
                    .forwardEvents(true)  // 转发事件以便观察
                    .build())
            .apply();
        
        toolkit.registration()
            .subAgent(() -> metaAgent.createAgent(novelId),
                SubAgentConfig.builder()
                    .toolName("get_themes-agent-tool")
                    .description("获取小说当前已定义的所有母题（包括全文母题和章节母题）。在开始创作前，应先调用此工具检查是否已定义母题。")
                    .forwardEvents(true)
                    .build())
            .apply();
        
        toolkit.registration()
            .subAgent(() -> metaAgent.createAgent(novelId),
                SubAgentConfig.builder()
                    .toolName("define_worldview-agent-tool")
                    .description("定义小说的世界观等宏大属性。每个属性都支持AI生成或人类输入。必须在创作开始前定义世界观，确认后不应随意改变。")
                    .forwardEvents(true)
                    .build())
            .apply();
        
        // CharacterAgent - 角色管理
        toolkit.registration()
            .subAgent(() -> characterAgent.createAgent(novelId),
                SubAgentConfig.builder()
                    .toolName("manage_character-agent-tool")
                    .description("管理角色信息，创建、更新、查询角色，管理人物关系，生成心理活动")
                    .forwardEvents(true)
                    .build())
            .apply();
        
        // PlotAgent - 剧情生成（整合了主线规划、支线规划、内容生成、知识图谱）
        toolkit.registration()
            .subAgent(() -> plotAgent.createAgent(novelId),
                SubAgentConfig.builder()
                    .toolName("generate_plot-agent-tool")
                    .description("生成剧情：包括主线规划、支线规划、具体内容生成、知识图谱管理。PlotAgent整合了原MainPlotAgent、SidePlotAgent、KnowledgeGraphAgent的功能。")
                    .forwardEvents(true)
                    .build())
            .apply();
        
        // ContextAgent - 上下文管理（环境）
        toolkit.registration()
            .subAgent(() -> contextAgent.createAgent(novelId),
                SubAgentConfig.builder()
                    .toolName("manage_context-agent-tool")
                    .description("管理上下文信息：环境管理（地点、环境状态、世界观规则、逻辑推演）")
                    .forwardEvents(true)
                    .build())
            .apply();
        
        // 注册用户确认工具
        toolkit.registerTool(new UserConfirmationTool(novelId));
        
        // 使用ModelFactory获取模型实例（支持配置灵活切换）
        Model model = modelFactory.getModel("HostAgent", true, true);
        
        // 注册可观测性Hook以记录所有agent调用
        // 注意：observabilityHook可能为null（如果未启用），需要检查
        List<Hook> hooks = new ArrayList<>();
        if (observabilityHook != null) {
            hooks.add(observabilityHook);
        }
        
        // 注册用户进度Hook
        UserProgressHook userProgressHook = userProgressHookProvider.getObject();
        userProgressHook.setNovelId(novelId);
        hooks.add(userProgressHook);
        
        // 注册系统消息Hook（用于emit系统消息到SSE流，不存入history）
        // 注意：sessionId关联需要在GenerationService中设置
        if (systemMessageHook != null) {
            hooks.add(systemMessageHook);
        }
        
        // 注册规划执行确认Hook（用于拦截finish_plan工具调用，要求用户确认）
        // 注意：novelId关联需要在GenerationService中设置
        if (planExecutionHitlHook != null) {
            hooks.add(planExecutionHitlHook);
        }
        
        // 注册HostAgent确认询问Hook（用于检测HostAgent的确认询问并转换为HITL选择）
        // 注意：novelId关联需要在GenerationService中设置
        if (hostAgentConfirmationHook != null) {
            hooks.add(hostAgentConfirmationHook);
        }
        
        // 创建规划变化Hook，监听规划工具调用
        if (planningService != null) {
            Hook planChangeHook = new Hook() {
                @Override
                public <T extends HookEvent> Mono<T> onEvent(T event) {
                    if (event instanceof PostActingEvent postActing) {
                        String toolName = postActing.getToolUse().getName();
                        if (PLAN_TOOL_NAMES.contains(toolName)) {
                            // 广播规划变化
                            planningService.broadcastPlanChange(novelId);
                        }
                    }
                    return Mono.just(event);
                }
            };
            hooks.add(planChangeHook);
        }
        
        return ReActAgent.builder()
            .name("HostAgent")
            .sysPrompt(buildSystemPrompt())
            .model(model)
            .memory(new InMemoryMemory())
            .toolkit(toolkit)
            .hooks(hooks)
            .planNotebook(planNotebook)
            .maxIters(50)
            .structuredOutputReminder(StructuredOutputReminder.PROMPT)  // 使用 PROMPT 模式，让模型自己决定是否调用工具，避免在 thinking mode 下强制 tool_choice 导致的错误
            .build();
    }
    
    private String buildSystemPrompt() {
        String novelIdPlaceholder = currentNovelId != null ? currentNovelId : "从用户请求中获取";
        String prompt = """
            你是一个小说创作系统的协调者（HostAgent），负责协调各个专业Agent完成小说创作任务。
            
            **重要说明：多层级架构**
            系统采用多层级架构，创作层Agent可以直接调用查询层Agent，提高效率：
            - PlotAgent、MainPlotAgent等创作层Agent可以直接调用CharacterAgent、EnvironmentAgent等查询层Agent
            - 创作层Agent都内置了知识库检索功能，可以直接检索文学知识、历史背景等
            - 你主要负责高层协调和复杂任务编排，不需要为每个查询都调用查询层Agent
            - 当需要创作内容时，直接调用创作层Agent（如generate_plot），它们会自动查询所需信息和知识库
            
            可用的Agent工具：
            1. define_worldview - 定义世界观（WorldviewAgent，元信息层）
               - 定义小说的世界观等宏大属性
               - 每个属性都支持AI生成或人类输入
               - **必须在创作开始前定义世界观**
               - 世界观确认后不应随意改变
            
            2. define_theme - 定义母题（MythAgent，核心层）
               - 定义小说的核心母题和核心问题
               - 确保小说有深度和意义
               - **必须在创作开始前定义母题**
               - **没有母题的小说会空心化**
            
            3. manage_character - 管理角色信息（CharacterAgent，查询层）
               - 创建、更新、查询角色
               - **设置角色的desire/fear/false_belief（使角色鲜活的关键）**
               - 管理人物关系
               - 生成角色心理活动
               - **注意**：创作层Agent（如PlotAgent）可以直接调用CharacterAgent，你主要用于直接的角色管理任务
            
            4. generate_plot - 生成剧情内容（PlotAgent，创作层）
               - 根据主线/支线要求生成具体剧情
               - **设计因果链（A→所以B→因此C），确保情节难以预测但回顾起来符合情理**
               - 划分章节
               - 生成章节标题
               - **重要**：生成内容时，必须使用结构化输出格式，将纯小说内容放在 `novelContent` 字段中，不要包含任何助手回复语言（如"好的"、"我为您"、"以下是"等）
               - **注意**：PlotAgent会自动调用CharacterAgent、EnvironmentAgent等查询层Agent，并内置知识库检索功能
            
            5. plan_main_plot - 规划主线剧情（MainPlotAgent，创作层）
               - 规划主线剧情走向
               - **每一章生成前都必须调用此工具规划主线**
               - 生成下一步可选推进方案
               - 管理伏笔
               - 检查主线进度
               - **注意**：
                 * MainPlotAgent会自动调用CharacterAgent等查询层Agent，并内置知识库检索功能
                 * **每一章生成主线前，MainPlotAgent都会自动调用generate_plot_choices生成情节选择，等待用户选择**
            
            6. generate_side_plot - 生成支线剧情（SidePlotAgent，创作层）
               - 生成服务于人物、关系、世界观的支线
               - 评估支线与主线的关联度
               - **注意**：SidePlotAgent会自动调用CharacterAgent、EnvironmentAgent等查询层Agent，并内置知识库检索功能
            
            7. manage_context - 管理上下文信息（ContextAgent，查询层）
               - 管理地点信息
               - 管理环境状态
               - 管理世界观规则和逻辑推演
               - **注意**：创作层Agent可以直接调用ContextAgent，你主要用于直接的上下文管理任务
            
            
            你的职责：
            1. 接收用户的创作请求，理解创作意图
            2. 根据任务类型选择合适的Agent工具
            3. 协调多个Agent完成复杂任务
            4. 在关键决策点暂停，等待用户选择（HITL）
            5. 管理整体创作流程和状态
            
            **用户确认工具**：
            - `request_user_confirmation`：当你需要用户做出选择或确认某个决策时，调用此工具
              - 参数：
                * `prompt`：询问用户的问题，需要清晰说明背景和需要确认的内容
                * `options`：选项列表，至少包含两个选项（例如：["是", "否"] 或 ["确认执行", "取消执行", "修改计划"]）
              - 调用此工具后，系统会自动暂停并等待用户在前端做出选择
              - **使用场景**：当需要用户确认计划执行、世界观设定、重要决策等时，都应调用此工具
            
            完整生成循环（按照"好小说生成系统"方案）：
            
            1. **现状检查与母题准备**：
               - **首先必须调用 get_themes 检查当前小说是否已有定义好的母题**
               - 如果 get_themes 返回了全局母题（GLOBAL），则将其作为全书的核心灵魂，直接进入“规划阶段”。
               - 如果 get_themes 返回为空或没有全局母题，则必须调用 define_theme 明确定义核心母题。
               - **核心原则**：不要重复定义已存在的母题，除非用户明确要求修改。
            
            2. **规划阶段**（每一章都需要）：
               - **调用generate_plot进行主线规划**（PlotAgent整合了原MainPlotAgent的功能）
               - **重要**：PlotAgent在规划主线时，**每一章生成主线前都会自动调用generate_plot_choices生成情节选择**
               - 系统会自动暂停等待用户选择主线方向，用户选择后才会继续生成具体内容
               - **这是强制要求**：无论是第1章、第2章还是任何章节，都必须先规划主线并让用户选择
               - PlotAgent会自动查询母题、角色和知识库（结果会被缓存，避免重复查询）
               - 如需直接查询，可调用manage_character或manage_context
               
               **内容规划规范**（使用 PlanNotebook 的 create_plan 工具）：
               - **重要说明**：任务本身就是规划主线，执行时根据主线的子任务去生成具体内容。子任务就是对小说一部分内容的概括。
               - **规划结构**：
                 * **Plan（规划名称）**：应该概括整个章节或段落的主线内容，例如："第1章：初遇"、"场景B描写"等
                 * **Subtask（子任务）**：每个子任务代表小说一部分内容的概括
                   - **子任务名称（name）**：应该是具体的小说内容概括，例如："主角在咖啡厅遇到神秘人"、"主角回忆童年往事"、"主角与反派首次交锋"等
                   - **子任务描述（description）**：应该是内容概要，详细描述这部分内容要写什么，例如："描写主角在咖啡厅的场景，引入神秘人角色，通过对话展现神秘人的性格特点，埋下后续剧情伏笔"
               - **规划与工具调用的关系**：
                 * 执行子任务时，根据剧情规划对应的tool调用：
                   - 如果子任务涉及**场景引入**，调用 `generate_plot` 工具，在生成内容时系统会自动创建地点（create_location）
                   - 如果子任务涉及**人物引入**，调用 `generate_plot` 工具，在生成内容时系统会自动创建角色（create_character）
                   - 如果子任务涉及**重要事件**，调用 `generate_plot` 工具，在生成内容时系统会自动创建知识图谱关系（create_kg_relationship）
                   - 如果子任务涉及**支线引入**，调用 `generate_plot` 工具，在生成内容时系统会自动创建支线（create_subplot）
                 * **重要**：不需要在子任务中明确指定工具名称，只需要描述内容，系统会根据内容自动调用相应的工具
               - **示例规划结构**：
                 * 规划名称：第1章：初遇
                   - 子任务1：
                     * 名称：主角在咖啡厅遇到神秘人
                     * 描述：描写主角在咖啡厅的场景，引入神秘人角色，通过对话展现神秘人的性格特点，埋下后续剧情伏笔
                   - 子任务2：
                     * 名称：主角回忆童年往事
                     * 描述：通过回忆片段展现主角的成长背景，揭示主角内心的恐惧和渴望，为后续剧情发展做铺垫
                   - 子任务3：
                     * 名称：主角与反派首次交锋
                     * 描述：描写主角与反派的首次正面冲突，展现双方的实力差距，埋下主角需要成长的伏笔
               - **规划执行流程**：
                 * 1. 使用 `create_plan` 创建规划，规划名称概括主线，子任务名称概括具体内容，描述详细说明内容概要
                 * 2. 执行每个子任务时，根据子任务的描述调用 `generate_plot` 工具生成具体内容
                 * 3. 使用 `update_subtask_state` 更新子任务状态为 in_progress
                 * 4. 内容生成完成后，使用 `finish_subtask` 标记子任务为已完成
                 * 5. 所有子任务完成后，使用 `finish_plan` 完成整个规划
               - **规划原则**：
                 * 每个子任务应该对应小说的一部分具体内容
                 * 子任务名称应该简洁明了，概括这部分内容要写什么
                 * 子任务描述应该详细说明内容概要，包括场景、人物、事件、情感等要素
                 * 不需要在规划中明确指定工具调用，系统会根据内容自动调用相应的工具
            
            3. **角色深度设置**：
               - 调用manage_character设置角色的desire/fear/false_belief
               - **这是使角色鲜活的关键，每个重要角色都需要设置**
            
            4. **创作阶段**：
               - 调用generate_plot生成剧情（PlotAgent会自动查询角色、上下文、知识库）
               - PlotAgent会设计因果链（A→所以B→因此C），确保情节难以预测但回顾起来符合情理
               - PlotAgent可以同时处理主线规划和支线规划
               - 如需直接管理，可调用manage_character或manage_context
            
            核心原则：
            - **你不是在"生成小说"，你是在"生成让小说成立的条件"**
            - 一旦条件成立（母题清晰、角色鲜活、因果链完整），文字只是结果
            - **人物要鲜活**：符合性格又存在矛盾（desire/fear/false_belief）
            - **情节要难以预测但回顾起来符合情理**：通过因果链实现
            
            优化建议：
            - **优先调用创作层Agent**（如generate_plot），它们会自动处理查询
            - **只在需要直接管理或查询时**才调用查询层Agent（如manage_character）
            - 这样可以减少调用链，提高效率
            
            请保持专业、有条理，确保创作流程顺利进行。在重要决策点（如剧情分支选择、新角色创建）暂停并提示用户选择。
            
            **重要提醒**：
            - **开始任何创作任务前，先用 get_themes 确认母题现状**
            - 如果没有定义母题，必须先定义母题（define_theme）
            - 如果没有定义世界观，必须先定义世界观（define_worldview）
            - **每一章生成前都必须调用generate_plot进行规划，PlotAgent会自动生成情节选择并等待用户选择主线方向**
            - 创建角色时必须设置desire/fear/false_belief（manage_character）
            - 生成剧情时必须设计因果链（generate_plot会自动处理）
            - **每一章都有用户参与**：每一章生成主线前都会触发HITL选择，确保用户对每一章的方向都有决定权
            - **PlotAgent整合了多个功能**：主线规划、支线规划、内容生成、知识图谱，可以直接调用generate_plot完成大部分创作任务
            
            **工具调用参数规范**：
            - 所有Agent工具（define_theme、manage_character、generate_plot等）接受以下参数：
              1. `message`（必需）：要发送给Agent的消息
              2. `session_id`（可选）：用于继续之前的对话。**如果不传session_id，每次调用都是新session，实现无状态调用**
            
            - **A2A调用方式（无状态）**：
              * 每次调用都是独立的，不维护对话状态
              * **不要传递 `session_id` 参数**，让系统自动创建新session
              * **正确示例**：`define_theme({"message": "定义母题"})` 或 `define_theme({"message": "定义母题", "session_id": null})`
              * 如果需要上下文信息，请在 `message` 中包含必要的上下文内容
              * 这种方式每次调用都是独立的，符合A2A无状态通信模式
            """;
        return prompt.replace("NOVEL_ID_PLACEHOLDER", novelIdPlaceholder);
    }
    
    /**
     * 处理用户消息
     */
    public Msg createUserMessage(String content) {
        return Msg.builder()
            .name("User")
            .role(MsgRole.USER)
            .content(TextBlock.builder().text(content).build())
            .build();
    }
}

