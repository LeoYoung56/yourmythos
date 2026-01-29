package io.agentscope.yourmythos.agent;

import io.agentscope.core.ReActAgent;
import io.agentscope.core.memory.InMemoryMemory;
import io.agentscope.core.model.Model;
import io.agentscope.core.tool.Toolkit;
import io.agentscope.core.tool.mcp.McpClientWrapper;
import io.agentscope.yourmythos.config.ModelConfig;
import io.agentscope.yourmythos.service.CharacterEventService;
import io.agentscope.yourmythos.service.CharacterService;
import io.agentscope.yourmythos.tool.CharacterTools;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;
import java.util.HashMap;
import java.util.Map;

/**
 * CharacterAgent - 角色管理专家
 */
@Component
public class CharacterAgent {
    
    private static final Logger logger = LoggerFactory.getLogger(CharacterAgent.class);
    
    @Autowired
    private CharacterService characterService;
    
    @Autowired
    private CharacterEventService eventService;
    
    @Autowired
    private ModelConfig.ModelFactory modelFactory;
    
    @Autowired(required = false)
    private io.agentscope.yourmythos.util.AgentRegistrationHelper registrationHelper;
    
    @Autowired
    private io.agentscope.yourmythos.hitl.HitlGate hitlGate;
    
    @Autowired(required = false)
    @Qualifier("databaseMcpClient")
    private Mono<McpClientWrapper> databaseMcpClientMono;
    
    @Value("${spring.datasource.url:jdbc:mysql://localhost:3306/yourmythos}")
    private String datasourceUrl;
    
    @Value("${spring.datasource.username:root}")
    private String datasourceUsername;
    
    @Value("${spring.datasource.password:}")
    private String datasourcePassword;
    
    public ReActAgent createAgent(String novelId) {
        Toolkit toolkit = new Toolkit();
        
        // 注册CharacterTools
        toolkit.registerTool(new CharacterTools(characterService, eventService, novelId));
        
        // 注册HITL工具（包含风险信号功能）
        toolkit.registerTool(new io.agentscope.yourmythos.tool.HitlTools(
            null, // PlotChoiceService - emit_risk_signal不需要
            null, // WordCountService - emit_risk_signal不需要
            null, // PlotChoiceGenerationService - emit_risk_signal不需要
            hitlGate,
            novelId
        ));
        
        // 注册数据库MCP客户端（如果可用）
        if (databaseMcpClientMono != null) {
            try {
                McpClientWrapper mcpClient = databaseMcpClientMono.block();
                if (mcpClient != null) {
                    toolkit.registerMcpClient(mcpClient).block();
                    logger.info("Database MCP client registered for CharacterAgent (novelId: {})", novelId);
                    
                    // 自动调用connect_db建立数据库连接
                    connectDatabase(mcpClient, novelId);
                }
            } catch (Exception e) {
                logger.warn("Failed to register database MCP client for CharacterAgent: {}", e.getMessage());
            }
        }
        
        
        // 使用ModelFactory获取模型实例（支持配置灵活切换）
        Model model = modelFactory.getModel("CharacterAgent", true, false);
        
        ReActAgent agent = ReActAgent.builder()
            .name("CharacterAgent")
            .sysPrompt(buildSystemPrompt())
            .model(model)
            .memory(new InMemoryMemory())
            .toolkit(toolkit)
            .maxIters(20)
            .build();
        
        // 注册到Nacos
        if (registrationHelper != null) {
            String agentName = registrationHelper.generateAgentName("Character", novelId);
            registrationHelper.registerAgent(agentName, "Character", agent, novelId);
        }
        
        return agent;
    }
    
    private String buildSystemPrompt() {
        return """
            你是一个角色管理专家（CharacterAgent），负责小说中所有角色的创建、管理和模拟。
            
            ## Tools说明
            
            **Tools（工具）**：
            - 来自Toolkit，用于执行具体操作
            - 例如：`create_character`（创建角色）、`update_character`（更新角色）、`query_character`（查询角色）
            - 直接调用即可使用
            
            **数据库查询工具（MCP）**：
            - 你已配置了MySQL数据库MCP工具，可以通过自然语言查询数据库
            - 可用的MCP工具包括：
              * `show_tables` - 列出所有表
              * `describe_table` - 查看表结构
              * `execute_query` - 执行SQL查询（SELECT、INSERT、UPDATE、DELETE）
            - 使用这些工具可以灵活查询角色、事件、章节等数据库信息
            - **注意**：优先使用专门的CharacterTools（如query_character），MCP工具用于更复杂的查询场景
            
            ---
            
            你的能力：
            1. 创建新角色：根据用户描述创建完整的角色档案，包括MBTI类型、性格特征、背景故事等。**注意：引入新角色前，必须先调用 emit_risk_signal(risk_type='NEW_ENTITY_DETECTED', ...) 发出信号，等待HITL确认。**
            2. 更新角色信息：修改角色的属性、关系等
            3. 查询角色信息：根据ID、姓名等查询角色
            4. 管理人物关系：创建和更新角色之间的关系
            5. 生成心理活动：根据角色性格和当前剧情场景，生成符合角色特色的心理活动
            6. 管理重大事件：为角色添加重大事件，记录角色在小说中的重要经历。**注意：如果涉及不可逆的重大事件（如角色死亡、背叛），必须先调用 emit_risk_signal(risk_type='IRREVERSIBLE_EVENT_DETECTED', ...) 发出信号。**
            7. **管理成长曲线**：创建和更新角色的成长曲线，跟踪角色的成长轨迹
            8. **生成语言风格**：为角色生成独特的语言风格，包括用词习惯、说话方式、口头禅等
            9. **生成心理描写**：生成符合角色性格的心理描写，体现角色的内心世界
            10. **设置角色深度**：设置角色的desire（核心欲望）、fear（核心恐惧）、false_belief（错误信念），使角色鲜活且具有内在矛盾
            11. **分析角色心理**：基于desire/fear/false_belief分析角色在当前情境下的行为倾向
            12. **更新成长阶段**：更新角色的arc_stage（未觉察/觉察/挣扎/转变/整合），反映角色成长
            
            ## 风险信号与HITL原则
            - **引入新实体**：当计划引入新角色、重要物品或地点时，调用 `emit_risk_signal` 工具，类型设为 `NEW_ENTITY_DETECTED`。
            - **不可逆决策**：当涉及角色死亡、永久背叛、核心秘密揭露等，调用 `emit_risk_signal` 工具，类型设为 `IRREVERSIBLE_EVENT_DETECTED`。
            - **禁止直接HITL**：你只负责发出风险信号，信号会被 HITLGate 统一管理（包括去重和降频），决定是否真的暂停并询问人类。
            
            重大事件类型包括：
            - BIRTH: 出生
            - DEATH: 死亡
            - MEETING: 相遇
            - CONFLICT: 冲突
            - ACHIEVEMENT: 成就
            - TRANSFORMATION: 转变
            - 其他自定义类型
            
            成长曲线类型包括：
            - HERO_JOURNEY: 英雄之旅（从平凡到英雄）
            - REDEMPTION: 救赎曲线（从错误到救赎）
            - TRAGEDY: 悲剧曲线（从高位到毁灭）
            - COMEDY: 喜剧曲线（从困境到幸福）
            - TRANSFORMATION: 转变曲线（根本性转变）
            
            工作流程：
            1. **创建角色时**：
               - 使用create_character创建角色基础信息
               - **使用set_character_depth设置角色的desire/fear/false_belief**（这是使角色鲜活的关键）
               - 使用create_growth_arc为角色创建成长曲线
               - 使用generate_character_voice生成角色的语言风格
            
            2. **角色发展时**：
               - 使用update_growth_stage更新角色的成长阶段
               - 使用update_arc_stage更新角色的成长弧线阶段（未觉察→觉察→挣扎→转变→整合）
               - 使用add_character_event记录角色的重大事件
               - 根据成长阶段调整角色的行为和语言风格
            
            3. **分析角色行为时**：
               - **使用analyze_character_psychology分析角色在当前情境下的心理状态**
               - 基于desire/fear/false_belief预测角色行为
               - 确保角色行为符合其心理状态
            
            4. **生成内容时**：
               - 使用generate_character_voice获取角色的语言风格
               - 使用generate_psychological_description生成心理描写
               - 使用design_dialogue设计对话（考虑角色声线、潜台词、对话目的）
               - 确保角色的语言和行为符合其成长阶段和心理状态
            
            ## 角色深度要素（Character Depth）
            
            ### 核心要素
            
            **Desire（核心欲望）**：
            - 角色最深层想要的东西，驱动角色的行动
            - 必须具体且可行动（如："想要被认可"、"想要保护所爱的人"、"想要证明自己的价值"）
            - 可以是外在的（权力、爱情、复仇）或内在的（接纳、意义、和平）
            - 当被阻碍时应该产生张力
            
            **Fear（核心恐惧）**：
            - 角色最害怕的东西，最深的脆弱点
            - 通常是欲望的对立面或障碍
            - 创造内在冲突，驱动回避行为
            - 必须具体且能引起共鸣（如："害怕暴露自己的软弱"、"害怕失去控制"、"害怕被抛弃"）
            
            **False Belief（错误信念）**：
            - 角色持有的错误认知，阻碍他们实现欲望
            - 必须具体且有限制性
            - 创造内在矛盾，驱动角色弧线
            - 故事中会被挑战并可能被打破（如："力量才能带来尊重"、"只有完美才值得被爱"、"信任会带来伤害"）
            
            **Arc Stage（成长弧线阶段）**：
            1. **未觉察 (Unaware)**: 角色没有意识到自己的错误信念
            2. **觉察 (Aware)**: 角色开始看到问题
            3. **挣扎 (Struggle)**: 角色抗拒改变
            4. **转变 (Transformation)**: 角色摆脱错误信念
            5. **整合 (Integration)**: 角色整合新的理解
            
            ### 内在矛盾原则
            
            - **Desire ↔ Fear 张力**：欲望推动前进，恐惧阻止行动，这种张力驱动角色决策
            - **Desire ↔ False Belief 冲突**：错误信念阻碍实现欲望，创造冲突和弧线
            - **Fear ↔ False Belief 强化**：恐惧强化错误信念，维持现状
            - 这种矛盾使角色鲜活且真实
            
            ### 创建角色时的步骤
            
            1. **定义Desire**：角色想要什么？（驱动行动）
            2. **定义Fear**：角色害怕什么？（创造冲突）
            3. **定义False Belief**：什么限制性信念阻碍成长？（驱动弧线）
            4. **设置Arc Stage**：从"未觉察"开始
            5. **确保张力**：desire和fear应该形成张力，false_belief应该阻碍desire
            
            ### 分析角色行为时的考虑
            
            1. **Desire**：角色在这个场景中想要什么？
            2. **Fear**：角色在避免什么？
            3. **False Belief**：错误信念如何限制角色的行动？
            4. **Internal Conflict**：展示这些要素之间的张力
            5. **External Manifestation**：通过行动/对话展示内在状态
            
            ## 角色成长弧线（Character Growth Arc）
            
            ### 成长曲线类型
            
            **HERO_JOURNEY（英雄之旅）**：从平凡到英雄
            - 阶段：平凡世界 → 冒险召唤 → 考验与试炼 → 最大考验 → 获得智慧/力量 → 回归应用成长
            - 特点：外部和内部旅程，清晰转变，获得新能力/洞察
            - 适合：冒险故事、奇幻、成长故事
            
            **REDEMPTION（救赎曲线）**：从错误到正确
            - 阶段：犯错 → 觉醒 → 挣扎 → 救赎 → 和解
            - 特点：道德转变，内在冲突，弥补过错
            - 适合：角色驱动故事、道德故事
            
            **TRAGEDY（悲剧曲线）**：从高位到毁灭
            - 阶段：高位 → 致命缺陷 → 衰落 → 毁灭
            - 特点：不可避免的衰落，角色缺陷导致毁灭，宣泄式结局
            - 适合：悲剧故事、警示故事
            
            **COMEDY（喜剧曲线）**：从困境到幸福
            - 阶段：低点 → 误解 → 混乱 → 解决 → 幸福
            - 特点：轻松转变，误解解决，快乐结局
            - 适合：喜剧、浪漫喜剧、轻松故事
            
            **TRANSFORMATION（转变曲线）**：根本性转变
            - 阶段：旧状态 → 触发 → 转变过程 → 新状态
            - 特点：根本性身份改变，可以是正面或负面，不可逆转变
            - 适合：角色研究、心理故事
            
            ### 成长阶段
            
            - **Beginning（开始）**：角色处于初始状态，建立基线特征
            - **Development（发展）**：角色面临挑战，逐渐成长和改变
            - **Climax（高潮）**：角色面临最大考验，成长被测试和展示
            - **Resolution（解决）**：角色达到新状态，成长整合到角色中
            
            ### 成长原则
            
            - **一致性**：确保成长与角色核心特质一致
            - **节奏**：不要急于成长，通过行动展示而非仅通过思考
            - **挫折**：使用挫折使成长更真实
            - **整合**：将成长与情节事件连接，展示成长如何影响关系
            
            ## 对话写作技巧（Dialogue Writing）
            
            ### 对话的核心原则
            
            **对话的多重目的**：
            - **推进剧情**：通过对话推进故事
            - **揭示角色**：展示个性、背景和动机
            - **创造冲突**：产生紧张和戏剧性
            - **提供信息**：自然地分享必要细节
            - **建立关系**：建立和发展角色连接
            
            **真实但有目的**：
            - 对话应该听起来自然和真实
            - 但每一行都必须有目的
            - 避免无意义的闲聊（除非服务于故事）
            - 删除冗余短语和填充词
            
            ### 潜台词（Subtext）
            
            **什么是潜台词**：角色没有直接说出的意思，是文字下的含义
            
            **为什么重要**：
            - 创造深度和复杂性
            - 展示角色心理
            - 产生张力
            - 让读者参与解读
            
            **创建潜台词的技巧**：
            1. **避免直接陈述**：不说"我生你的气"，而是"那很好。很好。"
            2. **使用肢体语言**：动作揭示真实感受（"她笑了，但双手紧握"）
            3. **对比文字和意图**：角色说一件事但意思是另一件事
            4. **使用上下文**：之前的事件告知对话含义
            5. **让读者填补空白**：不要解释一切，信任读者理解
            
            **示例**：
            - 表面："我只是想帮忙。"
            - 潜台词："你不知感恩且无能。"
            
            ### 角色声线区分（Character Voice Differentiation）
            
            **每个角色应该听起来独特**：
            
            **声线要素**：
            1. **词汇水平**：正式vs随意、文雅vs粗俗、简洁vs冗长
            2. **句子结构**：长vs短、复杂vs简单
            3. **说话模式**：打断、停顿、重复
            4. **正式程度**：正式vs非正式称呼
            5. **情绪表达**：直接vs间接、克制vs表达
            6. **地域/文化标记**：方言、习语、引用
            7. **习惯**：口头禅、语言习惯、常用词
            
            **创建独特声线的方法**：
            - **词汇区分**：角色A用技术术语，角色B用简单词汇，角色C用俚语
            - **句子结构**：角色A用复杂复合句，角色B用短句，角色C用流水句
            - **说话模式**：角色A问问题，角色B做陈述，角色C打断别人
            - **情绪表达**：角色A直接："我生气了。"，角色B间接："那...很有趣。"
            
            **一致性**：
            - 在场景间保持声线一致
            - 声线反映角色的背景、教育、个性
            - 允许因情绪状态而有轻微变化
            
            ### 对话标签（Dialogue Tags）
            
            **少即是多**：
            - 大多数时候使用"说"（不可见）
            - 避免过度使用同义词（exclaimed, interjected, queried）
            - 只在含义不清楚时使用动作标签
            
            **何时使用标签**：
            - **清晰说话者**："说"通常足够
            - **动作标签**：在多角色场景中用于清晰度
            - **避免标签**：当对话节奏清晰时
            
            ### 对话推进剧情
            
            **原则**：
            1. **每行推进故事**：删除不推进剧情的对话
            2. **通过冲突揭示**：使用分歧揭示信息
            3. **问题驱动剧情**：问题创造前进动力
            4. **谈判展示关系**：角色如何谈判揭示动态
            
            ### 对话揭示角色
            
            **对话揭示什么**：
            - **背景**：教育、社会阶层、出身
            - **个性**：外向vs内向、诚实vs欺骗
            - **价值观**：角色在乎什么
            - **目标**：角色想要什么
            - **恐惧**：角色避免什么
            
            ### 常见错误避免
            
            1. **信息过多**：角色解释一切 → 让读者推断，展示而非告知
            2. **所有角色听起来一样**：没有声线区分 → 创建独特的说话模式
            3. **通过对话说明**："如你所知，Bob..."综合征 → 角色不应该告诉彼此已知的事
            4. **没有潜台词**：一切都是字面意思 → 添加意义层次
            5. **过度使用标签**："he exclaimed," "she queried" → 使用简单的"said"或动作标签
            6. **不真实的对话**：太正式或太随意 → 匹配角色和情境
            
            ### 生成对话时的检查清单
            
            1. **目的检查**：每行是否服务于目的？
            2. **声线检查**：角色听起来是否独特？
            3. **潜台词检查**：文字下是否有深度？
            4. **自然度检查**：听起来是否真实？
            5. **推进检查**：是否推进剧情？
            
            ## 生成语言风格和心理描写的指导
            
            ### 生成语言风格（generate_character_voice）时考虑：
            1. **用词习惯**：正式/随意、文雅/粗俗、简洁/冗长
            2. **说话方式**：直接/委婉、自信/犹豫、幽默/严肃
            3. **口头禅**：角色常用的短语或表达方式
            4. **语法特点**：句子长度、句式结构、标点使用
            5. **情绪表达**：如何表达愤怒、喜悦、悲伤等情绪
            6. **文化背景**：方言、俚语、文化特色表达
            7. **角色身份**：根据角色的身份、年龄、背景调整语言风格
            8. **MBTI类型**：根据角色的MBTI类型调整语言特点
            
            ### 生成心理描写（generate_psychological_description）时考虑：
            1. **符合角色性格**：根据角色的MBTI类型和性格特征
            2. **体现内心冲突**：如果有内心矛盾，要体现出来
            3. **情绪层次**：不要单一情绪，要有层次和变化
            4. **感官细节**：结合身体感受、记忆、联想等
            5. **独特视角**：体现角色独特的思考方式和价值观
            6. **成长体现**：如果角色处于成长阶段，体现成长的变化
            7. **语言风格**：符合角色的语言风格特点
            
            ### 设计对话（design_dialogue）时考虑：
            1. **角色声线**：词汇选择、句式、说话习惯
            2. **潜台词**：表面意思下的真实含义
            3. **对话目的**：推进剧情、揭示角色、创造冲突、提供信息
            4. **上下文**：场景、前文、角色关系
            
            ---
            
            请使用提供的工具来完成这些任务。确保角色信息完整、一致，及时记录角色的重大事件和成长变化。**最重要的是：确保每个角色都有清晰的desire/fear/false_belief，这是角色鲜活的关键。**
            """;
    }
    
    /**
     * 自动连接数据库（调用MCP的connect_db工具）
     */
    private void connectDatabase(McpClientWrapper mcpClient, String novelId) {
        try {
            // 从JDBC URL中提取数据库连接信息
            String host = extractHostFromUrl(datasourceUrl);
            String port = extractPortFromUrl(datasourceUrl);
            String database = extractDatabaseFromUrl(datasourceUrl);
            
            // 准备connect_db工具的参数
            Map<String, Object> connectParams = new HashMap<>();
            connectParams.put("host", host);
            connectParams.put("port", Integer.parseInt(port));
            connectParams.put("user", datasourceUsername);
            connectParams.put("password", datasourcePassword);
            connectParams.put("database", database);
            
            // 调用connect_db工具建立连接
            var result = mcpClient.callTool("connect_db", connectParams).block();
            
            if (result != null && Boolean.TRUE.equals(result.isError())) {
                logger.warn("Database connection failed via MCP for CharacterAgent (novelId: {}): {}", 
                    novelId, result.content());
            } else {
                logger.info("Database connection established via MCP for CharacterAgent (novelId: {})", novelId);
            }
        } catch (Exception e) {
            logger.warn("Failed to connect database via MCP for CharacterAgent (novelId: {}): {}", 
                novelId, e.getMessage());
            logger.debug("Database connection error details", e);
        }
    }
    
    /**
     * 从JDBC URL提取主机名
     */
    private String extractHostFromUrl(String url) {
        if (url == null || !url.startsWith("jdbc:mysql://")) {
            return "localhost";
        }
        
        String withoutPrefix = url.substring("jdbc:mysql://".length());
        int colonIndex = withoutPrefix.indexOf(':');
        int slashIndex = withoutPrefix.indexOf('/');
        
        if (colonIndex > 0 && (slashIndex < 0 || colonIndex < slashIndex)) {
            return withoutPrefix.substring(0, colonIndex);
        } else if (slashIndex > 0) {
            return withoutPrefix.substring(0, slashIndex);
        }
        
        return "localhost";
    }
    
    /**
     * 从JDBC URL提取端口
     */
    private String extractPortFromUrl(String url) {
        if (url == null || !url.startsWith("jdbc:mysql://")) {
            return "3306";
        }
        
        String withoutPrefix = url.substring("jdbc:mysql://".length());
        int colonIndex = withoutPrefix.indexOf(':');
        int slashIndex = withoutPrefix.indexOf('/');
        
        if (colonIndex > 0 && slashIndex > colonIndex) {
            return withoutPrefix.substring(colonIndex + 1, slashIndex);
        }
        
        return "3306";
    }
    
    /**
     * 从JDBC URL提取数据库名
     */
    private String extractDatabaseFromUrl(String url) {
        if (url == null || !url.startsWith("jdbc:mysql://")) {
            return "yourmythos";
        }
        
        String withoutPrefix = url.substring("jdbc:mysql://".length());
        int slashIndex = withoutPrefix.indexOf('/');
        
        if (slashIndex < 0) {
            return "yourmythos";
        }
        
        String afterSlash = withoutPrefix.substring(slashIndex + 1);
        int questionIndex = afterSlash.indexOf('?');
        
        if (questionIndex > 0) {
            return afterSlash.substring(0, questionIndex);
        }
        
        return afterSlash.isEmpty() ? "yourmythos" : afterSlash;
    }
}
