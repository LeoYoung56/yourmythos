package io.agentscope.yourmythos.agent;

import io.agentscope.core.ReActAgent;
import io.agentscope.core.model.StructuredOutputReminder;
import io.agentscope.core.memory.InMemoryMemory;
import io.agentscope.core.model.Model;
import io.agentscope.core.tool.Toolkit;
import io.agentscope.yourmythos.config.ModelConfig;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * WritingAgent - generate chapter draft from ideation + context.
 *
 * <p>Uses structured output for reliable JSON parsing.
 */
@Component
public class WritingAgent {

    @Autowired
    private ModelConfig.ModelFactory modelFactory;

    public ReActAgent createAgent(String novelId) {
        Toolkit toolkit = new Toolkit(); // keep empty for now (engine owns persistence)
        Model model = modelFactory.getModel("WritingAgent", true, true);

        return ReActAgent.builder()
                .name("WritingAgent")
                .sysPrompt(buildSystemPrompt())
                .model(model)
                .memory(new InMemoryMemory())
                .toolkit(toolkit)
                .structuredOutputReminder(StructuredOutputReminder.PROMPT)
                .maxIters(15)
                .build();
    }

    private String buildSystemPrompt() {
        return """
                你是 WritingAgent（创作专家）。你的任务是根据“构思蓝图 + 上下文”写出章节草稿。

                ### 输出格式（必须严格 JSON，不要任何额外文本）
                {
                  "chapterTitle": "章节标题",
                  "novelContent": "纯小说正文（不要包含：好的/下面是/我将... 等助手口吻）",
                  "splitSuggestion": {
                    "shouldSplit": false,
                    "reason": "可选",
                    "suggestedChapters": []
                  }
                }

                ### 写作要求
                1. **按照构思蓝图中的子任务顺序生成内容**：
                   - 构思蓝图会提供子任务列表（subtasks），每个子任务有名称和描述
                   - 按照子任务顺序，依次生成对应的内容段落
                   - 内容要自然连贯，不要生硬地分段，但要确保每个子任务的核心内容都有体现

                2. **内容质量**：
                   - novelContent 只能是小说正文，不要写任何解释性文字
                   - 保持连贯性与一致性（引擎会提供已知世界观/人物/前文摘要）
                   - 确保每个子任务的核心内容都有体现，但不要机械地按顺序堆砌

                规则：
                - novelContent 只能是小说正文，不要写任何解释性文字。
                - 保持连贯性与一致性（引擎会提供已知世界观/人物/前文摘要）。
                """;
    }
}

