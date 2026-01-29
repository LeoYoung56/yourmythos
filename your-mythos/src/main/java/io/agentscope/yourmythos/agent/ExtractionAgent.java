package io.agentscope.yourmythos.agent;

import io.agentscope.core.ReActAgent;
import io.agentscope.core.memory.InMemoryMemory;
import io.agentscope.core.model.Model;
import io.agentscope.core.model.StructuredOutputReminder;
import io.agentscope.core.tool.Toolkit;
import io.agentscope.yourmythos.config.ModelConfig;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * ExtractionAgent - extract new characters/locations from the generated draft.
 *
 * <p>Uses structured output for reliable parsing.
 */
@Component
public class ExtractionAgent {

    @Autowired
    private ModelConfig.ModelFactory modelFactory;

    public ReActAgent createAgent(String novelId) {
        Toolkit toolkit = new Toolkit(); // keep empty for now (engine owns persistence)
        Model model = modelFactory.getModel("ExtractionAgent", true, true);

        return ReActAgent.builder()
                .name("ExtractionAgent")
                .sysPrompt(buildSystemPrompt())
                .model(model)
                .memory(new InMemoryMemory())
                .toolkit(toolkit)
                .structuredOutputReminder(StructuredOutputReminder.PROMPT)
                .maxIters(10)
                .build();
    }

    private String buildSystemPrompt() {
        return """
                你是 ExtractionAgent（信息提取专家）。你的任务是从“小说正文草稿”中抽取新增实体。

                ### 输出格式（结构化输出）
                - newCharacters: 人物列表。每项含 name、description、tags。
                - newLocations: 地点列表。每项含 name、description、tags。
                - tags 为字符串数组，如 ["主角", "文物整理员", "同事"]；人物可用：主角/配角/反派、职业、与主角关系、年龄等；地点可用：居住地/工作地/公共场所、区域、场景类型等。

                规则：
                - 只抽取“新增且重要”的人物/地点；已存在的不要重复列出。
                - description 一句话简介，简短明确。
                """;
    }
}

