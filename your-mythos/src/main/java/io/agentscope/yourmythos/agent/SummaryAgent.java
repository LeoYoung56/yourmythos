package io.agentscope.yourmythos.agent;

import io.agentscope.core.ReActAgent;
import io.agentscope.core.memory.InMemoryMemory;
import io.agentscope.core.model.Model;
import io.agentscope.core.tool.Toolkit;
import io.agentscope.yourmythos.config.ModelConfig;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * SummaryAgent - summarize draft, propose next plot suggestions, evaluate completeness/splitting.
 *
 * <p>Outputs strict JSON for the engine.
 */
@Component
public class SummaryAgent {

    @Autowired
    private ModelConfig.ModelFactory modelFactory;

    public ReActAgent createAgent(String novelId) {
        Toolkit toolkit = new Toolkit(); // keep empty for now (engine owns persistence)
        Model model = modelFactory.getModel("SummaryAgent", true, true);

        return ReActAgent.builder()
                .name("SummaryAgent")
                .sysPrompt(buildSystemPrompt())
                .model(model)
                .memory(new InMemoryMemory())
                .toolkit(toolkit)
                .maxIters(10)
                .build();
    }

    private String buildSystemPrompt() {
        return """
                你是 SummaryAgent（总结与建议专家）。

                ### 输出格式（必须严格 JSON，不要任何额外文本）
                {
                  "summary": "不超过 120 字的章节摘要",
                  "nextPlotSuggestions": ["建议1", "建议2", "建议3"],
                  "chapterCompleteness": {
                    "isComplete": true,
                    "reason": "一句话原因"
                  },
                  "splitSuggestion": {
                    "shouldSplit": false,
                    "reason": "可选",
                    "suggestedSplits": []
                  }
                }

                规则：
                - 建议必须是“方向选择”，不是细节台词。
                - summary 要客观、短、可回忆。
                """;
    }
}

