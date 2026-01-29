# Your Mythos — 多智能体协作写小说

多智能体小说写作系统，支持实时 UI 与人工参与（HITL）。

---

## 1. 模型提供商切换

在 `application.yml` 中统一配置 `yourmythos.model`：

```yaml
yourmythos:
  model:
    api-key: ${LLM_API_KEY:your-api-key}
    provider: openai   # 或 dashscope
    default-model: openai/gpt-oss-20b
    base-url: http://10.164.22.61:8100
    endpoint-path: /v1/chat/completions
```

- **OpenAI 兼容**：`provider: openai`，配置 `base-url`、`endpoint-path`。
- **阿里百炼**：`provider: dashscope`，配置 `api-key`、`default-model`。
- API Key 优先级：配置文件 > `LLM_API_KEY` > `DASHSCOPE_API_KEY` / `OPENAI_API_KEY`。

---

## 2. 数据库与 Session

- **Hibernate 懒加载**：需要访问关联/懒加载属性时，在 Service 方法上使用 `@Transactional`，避免 `LazyInitializationException`。
- **AgentScope Session**：框架侧 Agent 状态管理，与 Hibernate 无关；通过 `session_id` 控制新对话或继续对话。

---

## 3. 数据库 MCP（可选）

CharacterAgent 可配置 MySQL MCP，通过自然语言查询数据库。

- 安装：`npm install -g @f4ww4z/mcp-mysql-server`（或只读的 `@matpb/mysql-mcp-server`）。
- 配置从 `application.yml` 的 `spring.datasource` 读取；`connect_db` 由 Agent 注册 MCP 后自动调用。
- 工具：`show_tables`、`describe_table`、`execute_query`。优先使用专用 API（如 `query_character`），MCP 用于复杂查询。

为其他 Agent 添加 MCP：注入 `@Qualifier("databaseMcpClient")` 的 `Mono<McpClientWrapper>`，在 `createAgent` 中 `toolkit.registerMcpClient(mcpClient)`，并在 system prompt 中说明 MCP 工具用途。

---

## 4. UI 与 HITL 设计要点

- **世界观/幕环境**：每项支持「AI 生成」与「手动输入」，确认后可锁定。
- **HITL 统一格式**：3 个 AI 选项 + 1 个「随机重新生成」+ 1 个「自定义输入」；选择后调用 `POST /api/hitl/choices/{choiceId}/select`（含 `optionIndex`、可选 `regenerateIndex` 或 `customInput`）。
- **状态**：元信息为未定义 → 待确认 → 已确认 → 已锁定；HITL 为 PENDING → SELECTED → APPLIED。

---

## 5. Agent 工具原则

- 名称：snake_case，表意清晰（如 `save_chapter`、`rag_query`）。
- 描述：说明「做什么」「何时用」；参数用 `@ToolCallParam`，标清 `required`。
- 实现：返回 `Mono<ToolResultBlock>`，用 `onErrorResume` 处理异常。
- 保留有实际读写/持久化的工具；仅返回提示文本、无持久化的可考虑移除或合并到 prompt。

---

## 6. 运行与构建

- 依赖：Java 21，Spring Boot，AgentScope。
- 启动后访问前端页面进行小说创建、世界观设定与章节生成。
- 删除小说时，Service 会按依赖顺序清理关联表（含 `world_rules`、`generation_history` 等），兼容已有库表。

---

*将原 MODEL_PROVIDER_SWITCH、TOOL_ANALYSIS、DATABASE_MCP_SETUP、SESSION_ANALYSIS、UI_INTERACTION_DESIGN、TOOLS_IMPLEMENTATION_GUIDE 等内容合并为本 README。*
