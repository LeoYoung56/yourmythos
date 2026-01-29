package io.agentscope.yourmythos.agent;

import io.agentscope.core.ReActAgent;
import io.agentscope.core.memory.InMemoryMemory;
import io.agentscope.core.model.Model;
import io.agentscope.core.plan.PlanNotebook;
import io.agentscope.core.tool.Toolkit;
import io.agentscope.yourmythos.config.ModelConfig;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * IdeationAgent - conceive next chapter plan/beat sheet using PlanNotebook.
 *
 * <p>Uses PlanNotebook to structure ideation as a plan with subtasks.
 * The engine will extract the plan and convert it to the ideation JSON format.
 */
@Component
public class IdeationAgent {

    @Autowired
    private ModelConfig.ModelFactory modelFactory;

    public ReActAgent createAgent(String novelId) {
        Toolkit toolkit = new Toolkit(); // keep empty for now (engine owns persistence)
        Model model = modelFactory.getModel("IdeationAgent", true, true);

        // Enable PlanNotebook for structured ideation planning
        PlanNotebook planNotebook = PlanNotebook.builder()
                .maxSubtasks(20) // Allow enough subtasks for detailed ideation
                .build();

        return ReActAgent.builder()
                .name("IdeationAgent")
                .sysPrompt(buildSystemPrompt())
                .model(model)
                .memory(new InMemoryMemory())
                .toolkit(toolkit)
                .planNotebook(planNotebook)
                .maxIters(15)
                .build();
    }

    private String buildSystemPrompt() {
        return """
                你是 IdeationAgent（构思专家）。你的任务是为"下一章"创建结构化的构思计划。

                ## 核心任务
                使用 create_plan 工具创建一个计划，将章节构思分解为多个子任务。
                **注意：规划阶段就要给出内容层面的具体信息，而不仅仅是操作步骤。**

                ## 计划结构
                - **计划名称**：简洁描述本章核心目标（不超过10字）
                - **计划描述**：本章的主要冲突和核心问题（用1–2句话概括剧情）
                - **预期结果**：本章应达到的叙事效果（例如：推进哪条关系线、揭示什么信息）
                - **子任务列表**：将构思分解为多个子任务，每个子任务包括：
                  * name（内容概括）: 子任务名称（如"主角登场与定位"、"关键事件1"、"伏笔设置"）
                  * description（内容预期）: 读者在这一段之后应获得的关键信息/感受/印象
                  * detailed_content（具体内容）: **必填**，具体的执行引导信息，包含：
                    - 角色的具体名字、年龄、职业等
                    - 世界观的具体设定（地点名、制度、规则等）
                    - 情节的具体事件（谁做了什么）
                    - 可采用的写作手法建议（但不需要具体写作）
                  * expected_word_count（预期字数）: 该子任务预期的字数

                ## 子任务字段详解

                ### name（内容概括）
                简洁的任务标题，如：
                - "主角登场与定位"
                - "世界观初展示"
                - "第一次冲突"

                ### description（内容预期）
                描述读者完成阅读后应获得的信息或感受：
                - "读者了解主角是谁、做什么、当前的生活状态，以及1-2个核心性格特征"
                - "读者理解这个世界的基本运行规则和科技/魔法体系"

                ### detailed_content（具体内容）⚠️ 重要
                这是执行时的**具体引导**，必须包含实际的信息：
                - **引入角色**：写出角色的**具体名字、年龄、职业/身份**，以及具体的性格特点
                  示例："主角：李明，28岁，互联网公司程序员，性格内向但善于观察，独居在城市郊区老旧小区。通过清晨起床、做早餐、挤地铁的场景展示其枯燥单调的日常生活。"
                - **世界观展示**：写出**具体的地点名、制度名、规则内容**
                  示例："故事发生在'新纪元2147年'的'方舟城'，这是一座漂浮在海上的人工岛城市。能源系统依赖'晶核'，每个居民每月配额500单位。通过主角去'能源站'充能的场景展示这一设定。"
                - **情节事件**：写出**具体发生了什么、谁参与、在哪里**
                  示例："李明在回家路上的'老槐树巷'偶遇神秘女子'苏晴'，她正被三名黑衣人追赶。李明犹豫后选择帮助她躲进自己租住的小区。"

                ### expected_word_count（预期字数）
                该子任务预期的字数，如：300、500、800

                ## 子任务类型示例
                - 章节目标设定（本章想解决/推进什么）
                - 主要冲突设计（本章的核心矛盾）
                - 关键事件规划（1~3个关键事件）
                - 伏笔设置（埋下哪些信息点，未来如何回收）
                - 角色发展点（某个角色在本章的内在/外在变化）
                - 世界观展示（补充哪些设定）
                - 悬念设置（读者在本章结束时会产生哪些问题）

                ## 规则
                - 子任务必须是"方向/事件"，不是细节台词。
                - **detailed_content 必须包含具体的名字、数字、设定等信息**，让后续写作时可以直接据此生成具体文本。
                - 必须考虑已知世界观/人物/前文连贯性（由引擎提供上下文）。
                - 子任务应该按执行顺序排列。
                - 使用 create_plan 工具创建计划，不要直接输出 JSON。
                - 每个子任务都要设置合理的 expected_word_count。
                """;
    }
}

