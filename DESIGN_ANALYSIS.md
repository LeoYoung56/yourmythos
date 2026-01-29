# AgentScope Java 设计原理分析

本文档基于代码分析，详细说明 AgentScope Java 各个核心亮点的实现原理和关键伪代码。

## 目录

1. [自主且可控 - ReAct 范式与运行时控制](#1-自主且可控---react-范式与运行时控制)
2. [内置工具 - PlanNotebook、结构化输出、长期记忆、RAG](#2-内置工具)
3. [无缝集成 - MCP 协议、A2A 协议](#3-无缝集成)
4. [生产就绪 - 高性能、安全沙箱、可观测性](#4-生产就绪)

---

## 1. 自主且可控 - ReAct 范式与运行时控制

### 1.1 ReAct 核心循环

**实现原理：**

ReActAgent 实现了经典的 Reasoning-Acting 循环，通过 Project Reactor 实现非阻塞响应式执行。

**关键伪代码：**

```java
// ReActAgent.java - 核心执行流程
class ReActAgent {
    Mono<Msg> executeIteration(int iter) {
        return reasoning(iter, false);
    }
    
    Mono<Msg> reasoning(int iter, boolean ignoreMaxIters) {
        // 1. 检查迭代限制
        if (!ignoreMaxIters && iter >= maxIters) {
            return summarizing();
        }
        
        // 2. 准备上下文和消息
        ReasoningContext context = new ReasoningContext(getName());
        
        // 3. 检查中断状态
        return checkInterruptedAsync()
            // 4. 触发 PreReasoningEvent Hook
            .then(notifyPreReasoningEvent(prepareMessages()))
            // 5. 流式调用模型
            .flatMapMany(event -> {
                return model.stream(
                    event.getInputMessages(),
                    toolkit.getToolSchemas(),
                    options
                ).concatMap(chunk -> 
                    checkInterruptedAsync().thenReturn(chunk)
                );
            })
            // 6. 累积流式响应块
            .doOnNext(chunk -> {
                List<Msg> chunkMsgs = context.processChunk(chunk);
                // 通知流式 Hook
                for (Msg msg : chunkMsgs) {
                    notifyReasoningChunk(msg, context).subscribe();
                }
            })
            // 7. 构建最终消息
            .then(Mono.defer(() -> 
                Mono.justOrEmpty(context.buildFinalMessage())
            ))
            // 8. 处理中断异常
            .onErrorResume(InterruptedException.class, error -> {
                Msg msg = context.buildFinalMessage();
                if (msg != null) memory.addMessage(msg);
                return Mono.error(error);
            })
            // 9. 触发 PostReasoningEvent Hook
            .flatMap(this::notifyPostReasoning)
            .flatMap(event -> {
                Msg msg = event.getReasoningMessage();
                if (msg != null) memory.addMessage(msg);
                
                // HITL 停止
                if (event.isStopRequested()) {
                    return Mono.just(msg);
                }
                
                // 结构化输出重试
                if (event.isGotoReasoningRequested()) {
                    return reasoning(iter + 1, true);
                }
                
                // 检查是否完成
                if (isFinished(msg)) {
                    return Mono.just(msg);
                }
                
                // 继续到 Acting 阶段
                return checkInterruptedAsync().then(acting(iter));
            });
    }
    
    Mono<Msg> acting(int iter) {
        List<ToolUseBlock> toolCalls = extractRecentToolCalls();
        if (toolCalls.isEmpty()) {
            return executeIteration(iter + 1);
        }
        
        // 设置流式工具响应回调
        toolkit.setChunkCallback((toolUse, chunk) -> 
            notifyActingChunk(toolUse, chunk).subscribe()
        );
        
        // 执行工具调用
        return notifyPreActingHooks(toolCalls)
            .flatMap(this::executeToolCalls)
            .flatMap(results -> {
                // 分离成功和挂起的工具结果
                List<Pair> successPairs = filterSuccess(results);
                List<Pair> pendingPairs = filterPending(results);
                
                if (successPairs.isEmpty()) {
                    if (!pendingPairs.isEmpty()) {
                        return Mono.just(buildSuspendedMsg(pendingPairs));
                    }
                    return executeIteration(iter + 1);
                }
                
                // 处理成功结果
                return Flux.fromIterable(successPairs)
                    .concatMap(this::notifyPostActingHook)
                    .last()
                    .flatMap(event -> {
                        if (event.isStopRequested()) {
                            return Mono.just(event.getToolResultMsg());
                        }
                        if (!pendingPairs.isEmpty()) {
                            return Mono.just(buildSuspendedMsg(pendingPairs));
                        }
                        return executeIteration(iter + 1);
                    });
            });
    }
}
```

### 1.2 安全中断机制

**实现原理：**

通过 `AtomicBoolean interruptFlag` 和 `checkInterruptedAsync()` 在关键检查点检查中断状态，抛出 `InterruptedException` 并通过 Mono 链传播。

**关键伪代码：**

```java
// AgentBase.java - 中断机制
class AgentBase {
    private final AtomicBoolean interruptFlag = new AtomicBoolean(false);
    private final AtomicReference<Msg> userInterruptMessage = new AtomicReference<>();
    
    // 外部调用中断
    public void interrupt(Msg msg) {
        interruptFlag.set(true);
        userInterruptMessage.set(msg);
    }
    
    // 在 Mono 链中检查中断
    protected Mono<Void> checkInterruptedAsync() {
        return Mono.fromCallable(() -> {
            if (interruptFlag.get()) {
                throw new InterruptedException("Agent interrupted");
            }
            return null;
        }).subscribeOn(Schedulers.boundedElastic());
    }
    
    // 在 call() 中捕获中断异常
    public Mono<Msg> call(List<Msg> msgs) {
        return notifyPreCall(msgs)
            .flatMap(this::doCall)
            .onErrorResume(error -> {
                if (error instanceof InterruptedException) {
                    InterruptContext context = InterruptContext.builder()
                        .source(InterruptSource.USER)
                        .userMessage(userInterruptMessage.get())
                        .pendingToolCalls(extractPendingToolCalls())
                        .build();
                    return handleInterrupt(context, msgs.toArray(new Msg[0]));
                }
                return Mono.error(error);
            });
    }
    
    // ReActAgent 处理中断
    protected Mono<Msg> handleInterrupt(InterruptContext context, Msg... args) {
        String recoveryText = "I noticed that you have interrupted me. What can I do for you?";
        Msg recoveryMsg = Msg.builder()
            .name(getName())
            .role(MsgRole.ASSISTANT)
            .content(TextBlock.builder().text(recoveryText).build())
            .build();
        memory.addMessage(recoveryMsg);
        return Mono.just(recoveryMsg);
    }
}
```

**设计要点：**
- 中断状态保存在内存中，支持无损恢复
- 在流式处理的关键检查点（每个 chunk 后）检查中断
- 中断时保存已累积的消息到 memory，保证上下文完整性

### 1.3 优雅取消

**实现原理：**

工具执行支持 `ToolSuspendException`，允许工具返回挂起状态，智能体可以等待外部结果或立即恢复。

**关键伪代码：**

```java
// ReActAgent.java - 工具挂起处理
Mono<Msg> acting(int iter) {
    return executeToolCalls(toolCalls)
        .flatMap(results -> {
            // 分离成功和挂起的工具结果
            List<Pair> successPairs = results.stream()
                .filter(e -> !e.getValue().isSuspended())
                .toList();
            List<Pair> pendingPairs = results.stream()
                .filter(e -> e.getValue().isSuspended())
                .toList();
            
            // 如果有挂起的工具，构建挂起消息
            if (!pendingPairs.isEmpty()) {
                return Mono.just(buildSuspendedMsg(pendingPairs));
            }
            
            // 处理成功结果并继续迭代
            return processSuccessResults(successPairs);
        });
}

Msg buildSuspendedMsg(List<Pair> pendingPairs) {
    List<ContentBlock> content = new ArrayList<>();
    for (Pair pair : pendingPairs) {
        content.add(pair.getKey());      // ToolUseBlock
        content.add(pair.getValue());     // 挂起的 ToolResultBlock
    }
    return Msg.builder()
        .name(getName())
        .role(MsgRole.ASSISTANT)
        .content(content)
        .generateReason(GenerateReason.TOOL_SUSPENDED)
        .build();
}

// 恢复执行：当用户提供工具结果时
protected Mono<Msg> doCall(List<Msg> msgs) {
    Set<String> pendingIds = getPendingToolUseIds();
    
    if (pendingIds.isEmpty()) {
        // 正常处理
        addToMemory(msgs);
        return executeIteration(0);
    }
    
    // 验证并添加工具结果
    validateAndAddToolResults(msgs, pendingIds);
    return hasPendingToolUse() ? acting(0) : executeIteration(0);
}
```

### 1.4 人机协同 Hook 系统

**实现原理：**

通过统一的 Hook 接口和事件系统，在任意推理步骤注入修正、补充上下文或指导。

**关键伪代码：**

```java
// Hook.java - Hook 接口
interface Hook {
    <T extends HookEvent> Mono<T> onEvent(T event);
    default int priority() { return 100; }  // 优先级，值越小越先执行
}

// Hook 事件类型
- PreReasoningEvent      // 推理前，可修改输入消息
- PostReasoningEvent     // 推理后，可修改结果，支持 stopAgent() 和 gotoReasoning()
- PreActingEvent         // 执行工具前，可修改工具参数
- PostActingEvent        // 执行工具后，可修改结果，支持 stopAgent()
- ReasoningChunkEvent    // 流式推理块
- ActingChunkEvent       // 流式工具执行块

// ReActAgent.java - Hook 通知机制
private <T extends HookEvent> Mono<T> notifyHooks(T event) {
    Mono<T> result = Mono.just(event);
    for (Hook hook : getSortedHooks()) {  // 按优先级排序
        result = result.flatMap(hook::onEvent);
    }
    return result;
}

// PostReasoningEvent - 支持 HITL 停止和重定向
class PostReasoningEvent extends HookEvent {
    private boolean stopRequested = false;
    private boolean gotoReasoningRequested = false;
    private List<Msg> gotoReasoningMsgs;
    
    public void stopAgent() {
        this.stopRequested = true;
    }
    
    public void gotoReasoning(List<Msg> msgs) {
        this.gotoReasoningRequested = true;
        this.gotoReasoningMsgs = msgs;
    }
}

// 使用示例：在 PostReasoningEvent 中注入人工指导
Hook humanInLoopHook = new Hook() {
    @Override
    public <T extends HookEvent> Mono<T> onEvent(T event) {
        if (event instanceof PostReasoningEvent e) {
            Msg reasoningMsg = e.getReasoningMessage();
            // 检查是否需要人工审核
            if (needsHumanReview(reasoningMsg)) {
                // 停止智能体，等待人工输入
                e.stopAgent();
                // 或者注入修正消息并重定向到推理
                e.gotoReasoning(List.of(
                    Msg.builder()
                        .role(MsgRole.USER)
                        .content(TextBlock.builder()
                            .text("Please reconsider: ...")
                            .build())
                        .build()
                ));
            }
        }
        return Mono.just(event);
    }
};
```

---

## 2. 内置工具

### 2.1 PlanNotebook - 结构化任务管理

**实现原理：**

PlanNotebook 作为工具注册到 Toolkit，同时通过 Hook 在每次推理前注入计划提示（hint），引导智能体按计划执行。

**关键伪代码：**

```java
// PlanNotebook.java - 计划管理工具
class PlanNotebook implements StateModule {
    private Plan currentPlan;  // 当前计划
    private PlanToHint planToHint;  // 计划转提示的转换器
    private PlanStorage storage;  // 计划存储
    
    // 工具：创建计划
    @Tool(name = "create_plan")
    public Mono<String> createPlan(
        String name,
        String description,
        String expectedOutcome,
        List<Map<String, Object>> subtasks
    ) {
        Plan plan = new Plan(name, description, expectedOutcome, 
            convertToSubTasks(subtasks));
        currentPlan = plan;
        return triggerPlanChangeHooks().thenReturn("Plan created");
    }
    
    // 工具：更新子任务状态
    @Tool(name = "update_subtask_state")
    public Mono<String> updateSubtaskState(int subtaskIdx, String stateStr) {
        validateCurrentPlan();
        SubTaskState state = SubTaskState.valueOf(stateStr.toUpperCase());
        
        // 状态转换规则：IN_PROGRESS 前所有前置任务必须完成
        if (state == SubTaskState.IN_PROGRESS) {
            for (int i = 0; i < subtaskIdx; i++) {
                if (subtasks.get(i).getState() != SubTaskState.DONE) {
                    return Mono.just("Previous subtasks must be done");
                }
            }
        }
        
        subtasks.get(subtaskIdx).setState(state);
        return triggerPlanChangeHooks().thenReturn("State updated");
    }
    
    // 获取当前提示消息（由 Hook 调用）
    public Mono<Msg> getCurrentHint() {
        String hintContent = planToHint.generateHint(currentPlan, needUserConfirm);
        if (hintContent != null && !hintContent.isEmpty()) {
            return Mono.just(Msg.builder()
                .role(MsgRole.USER)
                .content(TextBlock.builder().text(hintContent).build())
                .build());
        }
        return Mono.empty();
    }
}

// ReActAgent.Builder - 集成 PlanNotebook
private void configurePlan(Toolkit agentToolkit) {
    // 1. 注册计划管理工具
    agentToolkit.registerTool(planNotebook);
    
    // 2. 添加计划提示 Hook
    Hook planHintHook = new Hook() {
        @Override
        public <T extends HookEvent> Mono<T> onEvent(T event) {
            if (event instanceof PreReasoningEvent e) {
                return planNotebook.getCurrentHint()
                    .map(hintMsg -> {
                        List<Msg> modifiedMsgs = new ArrayList<>(e.getInputMessages());
                        modifiedMsgs.add(hintMsg);  // 注入提示
                        e.setInputMessages(modifiedMsgs);
                        return (T) e;
                    })
                    .defaultIfEmpty(event);
            }
            return Mono.just(event);
        }
    };
    hooks.add(planHintHook);
}
```

**设计要点：**
- 计划状态通过 `StateModule` 持久化到 Session
- 提示消息通过 Hook 注入，不污染正常对话历史
- 状态转换有严格规则，确保计划执行的顺序性

### 2.2 结构化输出

**实现原理：**

通过 `StructuredOutputHook` 强制模型调用 `generate_response` 工具，工具内部解析 JSON 并映射到 Java POJO。如果解析失败，通过 `gotoReasoning()` 重试。

**关键伪代码：**

```java
// StructuredOutputHook.java - 结构化输出 Hook
class StructuredOutputHook implements Hook {
    private static final String TOOL_NAME = "generate_response";
    private static final int MAX_RETRIES = 3;
    private int retryCount = 0;
    private boolean completed = false;
    
    @Override
    public <T extends HookEvent> Mono<T> onEvent(T event) {
        if (event instanceof PreReasoningEvent e) {
            handlePreReasoning(e);
        } else if (event instanceof PostReasoningEvent e) {
            handlePostReasoning(e);
        } else if (event instanceof PostActingEvent e) {
            handlePostActing(e);
        } else if (event instanceof PostCallEvent e) {
            handlePostCall(e);
        }
        return Mono.just(event);
    }
    
    // PreReasoning: 在 TOOL_CHOICE 模式下强制工具选择
    private void handlePreReasoning(PreReasoningEvent event) {
        if (reminderMode == StructuredOutputReminder.TOOL_CHOICE) {
            List<Msg> inputMessages = event.getInputMessages();
            Msg lastMsg = inputMessages.get(inputMessages.size() - 1);
            if (isToolChoiceReminderMessage(lastMsg)) {
                GenerateOptions options = GenerateOptions.builder()
                    .toolChoice(new ToolChoice.Specific(TOOL_NAME))
                    .build();
                event.setGenerateOptions(options);
            }
        }
    }
    
    // PostReasoning: 检查是否调用了工具，如果没有则重试
    private void handlePostReasoning(PostReasoningEvent event) {
        Msg msg = event.getReasoningMessage();
        boolean hasCall = !msg.getContentBlocks(ToolUseBlock.class).isEmpty();
        
        if (!hasCall && retryCount < MAX_RETRIES) {
            retryCount++;
            // 添加提醒消息并重定向到推理
            event.gotoReasoning(createReminderMessage(reminderMode));
        }
    }
    
    // PostActing: 检查 generate_response 是否成功
    private void handlePostActing(PostActingEvent event) {
        ToolUseBlock toolUse = event.getToolUse();
        if (TOOL_NAME.equals(toolUse.getName())) {
            ToolResultBlock result = event.getToolResult();
            if (result.getMetadata().get("success").equals(true)) {
                completed = true;
                resultMsg = event.getToolResultMsg();
                event.stopAgent();  // 停止智能体
            }
        }
    }
    
    // PostCall: 压缩内存，移除中间消息
    private void handlePostCall(PostCallEvent event) {
        if (completed) {
            compressMemory();  // 移除 generate_response 相关消息
        }
    }
}

// StructuredOutputCapableAgent.java - 结构化输出工具生成
class StructuredOutputCapableAgent extends AgentBase {
    // 动态生成 generate_response 工具
    protected void registerStructuredOutputTool(Class<?> outputClass) {
        Tool generateResponseTool = Tool.builder()
            .name("generate_response")
            .description("Generate structured response")
            .parameters(buildParametersSchema(outputClass))
            .callAsync(param -> {
                Map<String, Object> input = param.getInput();
                // 解析 JSON 到 POJO
                Object parsed = parseJsonToObject(input, outputClass);
                // 验证类型
                if (parsed == null || !outputClass.isInstance(parsed)) {
                    return Mono.just(ToolResultBlock.error("Invalid format"));
                }
                // 返回成功结果
                return Mono.just(ToolResultBlock.success(
                    Map.of("success", true, "response_msg", buildResponseMsg(parsed))
                ));
            })
            .build();
        toolkit.registerTool(generateResponseTool);
    }
}
```

**设计要点：**
- 通过 Hook 机制实现，无需修改核心 ReAct 循环
- 支持两种提醒模式：TOOL_CHOICE（强制工具选择）和 PROMPT（提示文本）
- 内存压缩：完成后移除中间消息，只保留最终结果

### 2.3 长期记忆

**实现原理：**

通过 `LongTermMemory` 接口和 `StaticLongTermMemoryHook` 实现自动检索和记录，或通过 `LongTermMemoryTools` 让智能体主动控制。

**关键伪代码：**

```java
// LongTermMemory.java - 长期记忆接口
interface LongTermMemory {
    Mono<Void> record(List<Msg> msgs);  // 记录消息
    Mono<String> retrieve(Msg msg);      // 检索相关记忆
}

// StaticLongTermMemoryHook.java - 自动记忆管理 Hook
class StaticLongTermMemoryHook implements Hook {
    private final LongTermMemory longTermMemory;
    private final Memory shortTermMemory;
    
    @Override
    public <T extends HookEvent> Mono<T> onEvent(T event) {
        if (event instanceof PreReasoningEvent e) {
            // 检索相关记忆并注入到系统提示
            return longTermMemory.retrieve(extractQuery(e.getInputMessages()))
                .map(memoryText -> {
                    if (!memoryText.isEmpty()) {
                        List<Msg> msgs = new ArrayList<>(e.getInputMessages());
                        msgs.add(0, Msg.builder()
                            .role(MsgRole.SYSTEM)
                            .content(TextBlock.builder()
                                .text("<long_term_memory>" + memoryText + "</long_term_memory>")
                                .build())
                            .build());
                        e.setInputMessages(msgs);
                    }
                    return (T) e;
                })
                .defaultIfEmpty(event);
        } else if (event instanceof PostCallEvent e) {
            // 记录对话到长期记忆
            return longTermMemory.record(shortTermMemory.getMessages())
                .thenReturn(event);
        }
        return Mono.just(event);
    }
}

// LongTermMemoryTools.java - 智能体控制的记忆工具
class LongTermMemoryTools {
    @Tool(name = "record_memory")
    public Mono<String> recordMemory(String content) {
        return longTermMemory.record(List.of(
            Msg.builder()
                .role(MsgRole.USER)
                .content(TextBlock.builder().text(content).build())
                .build()
        )).thenReturn("Memory recorded");
    }
    
    @Tool(name = "search_memory")
    public Mono<String> searchMemory(String query) {
        return longTermMemory.retrieve(
            Msg.builder()
                .role(MsgRole.USER)
                .content(TextBlock.builder().text(query).build())
                .build()
        ).map(memory -> "Found: " + memory);
    }
}

// ReActAgent.Builder - 配置长期记忆
private void configureLongTermMemory(Toolkit agentToolkit) {
    if (longTermMemoryMode == LongTermMemoryMode.AGENT_CONTROL 
        || longTermMemoryMode == LongTermMemoryMode.BOTH) {
        // 注册记忆工具
        agentToolkit.registerTool(new LongTermMemoryTools(longTermMemory));
    }
    
    if (longTermMemoryMode == LongTermMemoryMode.STATIC_CONTROL 
        || longTermMemoryMode == LongTermMemoryMode.BOTH) {
        // 注册自动记忆 Hook
        hooks.add(new StaticLongTermMemoryHook(longTermMemory, memory));
    }
}
```

**设计要点：**
- 支持三种模式：AGENT_CONTROL（智能体控制）、STATIC_CONTROL（框架自动）、BOTH（混合）
- 检索结果注入到系统提示，不污染对话历史
- 记录在 PostCall 时自动执行，确保完整对话被记录

### 2.4 RAG（检索增强生成）

**实现原理：**

通过 `GenericRAGHook` 在 PreCall 时自动检索知识库，或通过 `KnowledgeRetrievalTools` 让智能体主动检索。

**关键伪代码：**

```java
// GenericRAGHook.java - 通用 RAG Hook
class GenericRAGHook implements Hook {
    private final Knowledge knowledge;
    private final RetrieveConfig defaultConfig;
    
    @Override
    public <T extends HookEvent> Mono<T> onEvent(T event) {
        if (event instanceof PreCallEvent preCallEvent) {
            return handlePreCall(preCallEvent);
        }
        return Mono.just(event);
    }
    
    private Mono<PreCallEvent> handlePreCall(PreCallEvent event) {
        List<Msg> inputMessages = event.getInputMessages();
        
        // 提取查询文本（最后一个用户消息）
        String query = extractQueryFromMessages(inputMessages);
        if (query == null || query.trim().isEmpty()) {
            return Mono.just(event);
        }
        
        // 检索相关文档
        return knowledge.retrieve(query, defaultConfig)
            .flatMap(retrievedDocs -> {
                if (retrievedDocs == null || retrievedDocs.isEmpty()) {
                    return Mono.just(event);
                }
                
                // 构建知识内容
                String knowledgeContent = buildKnowledgeContent(retrievedDocs);
                
                // 注入知识到消息列表
                List<Msg> enhancedMessages = new ArrayList<>(inputMessages);
                enhancedMessages.add(Msg.builder()
                    .role(MsgRole.SYSTEM)
                    .content(TextBlock.builder()
                        .text("<retrieved_knowledge>" + knowledgeContent + "</retrieved_knowledge>")
                        .build())
                    .build());
                
                event.setInputMessages(enhancedMessages);
                return Mono.just(event);
            })
            .onErrorResume(error -> {
                log.warn("RAG retrieval failed", error);
                return Mono.just(event);  // 失败不影响主流程
            });
    }
    
    private String buildKnowledgeContent(List<Document> documents) {
        StringBuilder sb = new StringBuilder();
        sb.append("Use the following content from the knowledge base(s):\n\n");
        for (Document doc : documents) {
            sb.append("- Score: ").append(doc.getScore())
              .append(", Content: ").append(doc.getMetadata().getContentText())
              .append("\n");
        }
        return sb.toString();
    }
}

// KnowledgeRetrievalTools.java - 智能体控制的检索工具
class KnowledgeRetrievalTools {
    @Tool(name = "search_knowledge")
    public Mono<String> searchKnowledge(String query, RetrieveConfig config) {
        return knowledge.retrieve(query, config)
            .map(docs -> formatDocuments(docs));
    }
}

// ReActAgent.Builder - 配置 RAG
private void configureRAG(Toolkit agentToolkit) {
    switch (ragMode) {
        case GENERIC -> {
            // 添加自动检索 Hook
            hooks.add(new GenericRAGHook(aggregatedKnowledge, retrieveConfig));
        }
        case AGENTIC -> {
            // 注册检索工具
            agentToolkit.registerTool(new KnowledgeRetrievalTools(aggregatedKnowledge));
        }
        case NONE -> {
            // 不配置 RAG
        }
    }
}
```

**设计要点：**
- 检索在 PreCall 时执行，确保每次推理都有最新知识
- 知识注入为系统消息，不影响对话历史
- 支持多知识库聚合，自动去重和排序

---

## 3. 无缝集成

### 3.1 MCP 协议集成

**实现原理：**

通过 `McpTool` 将 MCP 工具包装为 AgentScope 工具，通过 `McpClientWrapper` 与 MCP 服务器通信。

**关键伪代码：**

```java
// McpTool.java - MCP 工具包装器
class McpTool implements AgentTool {
    private final String name;
    private final String description;
    private final Map<String, Object> parameters;
    private final McpClientWrapper clientWrapper;
    private final Map<String, Object> presetArguments;
    
    @Override
    public Mono<ToolResultBlock> callAsync(ToolCallParam param) {
        // 合并预设参数和输入参数
        Map<String, Object> mergedArgs = mergeArguments(param.getInput());
        
        // 调用 MCP 客户端
        return clientWrapper.callTool(name, mergedArgs)
            .map(McpContentConverter::convertCallToolResult)
            .onErrorResume(e -> {
                return Mono.just(ToolResultBlock.error("MCP tool error: " + e.getMessage()));
            });
    }
    
    // 转换 MCP JsonSchema 到 AgentScope 参数格式
    public static Map<String, Object> convertMcpSchemaToParameters(
        McpSchema.JsonSchema inputSchema
    ) {
        Map<String, Object> parameters = new HashMap<>();
        parameters.put("type", inputSchema.type());
        parameters.put("properties", inputSchema.properties());
        parameters.put("required", inputSchema.required());
        return parameters;
    }
}

// McpClientManager.java - MCP 客户端管理
class McpClientManager {
    // 从 MCP 服务器发现工具并注册
    public Mono<List<McpTool>> discoverAndRegisterTools(
        String serverName,
        McpClientConfig config
    ) {
        return McpClientBuilder.builder()
            .config(config)
            .build()
            .flatMap(client -> {
                // 列出工具
                return client.listTools()
                    .map(tools -> {
                        List<McpTool> mcpTools = new ArrayList<>();
                        for (McpSchema.Tool tool : tools) {
                            mcpTools.add(new McpTool(
                                tool.name(),
                                tool.description(),
                                convertMcpSchemaToParameters(tool.inputSchema()),
                                client
                            ));
                        }
                        return mcpTools;
                    });
            });
    }
}
```

**设计要点：**
- MCP 工具无缝集成到 AgentScope 工具系统
- 支持预设参数，简化工具配置
- 错误处理：MCP 调用失败返回错误结果，不中断智能体执行

### 3.2 A2A 协议集成

**实现原理：**

通过 `A2aAgent` 将远程智能体包装为本地智能体，通过 A2A 客户端与服务发现机制实现分布式智能体协作。

**关键伪代码：**

```java
// A2aAgent.java - A2A 智能体包装器
class A2aAgent extends AgentBase {
    private final AgentCardResolver agentCardResolver;
    private final A2aAgentConfig a2aAgentConfig;
    private Client a2aClient;
    private String currentRequestId;
    private ClientEventContext clientEventContext;
    
    @Override
    protected Mono<Msg> doCall(List<Msg> msgs) {
        if (msgs != null && !msgs.isEmpty()) {
            msgs.forEach(memory::addMessage);
        }
        
        // 转换消息格式
        Message message = MessageConvertUtil.convertFromMsg(memory.getMessages());
        
        return checkInterruptedAsync()
            .then(doExecute(message))
            .doOnNext(this.memory::addMessage);
    }
    
    private Mono<Msg> doExecute(Message message) {
        return Mono.create(sink -> {
            clientEventContext.setSink(sink);
            
            // A2A 事件处理器
            BiConsumer<ClientEvent, AgentCard> eventConsumer = (event, agentCard) -> {
                clientEventHandlerRouter.handle(event, clientEventContext);
            };
            
            // 发送消息到远程智能体
            a2aClient.sendMessage(message, List.of(eventConsumer), sink::error);
        });
    }
    
    @Override
    public void interrupt(Msg msg) {
        super.interrupt(msg);
        handleInterrupt(InterruptContext.builder().userMessage(msg).build())
            .block();
    }
    
    @Override
    protected Mono<Msg> handleInterrupt(InterruptContext context, Msg... args) {
        String taskId = clientEventContext.getTask().getId();
        TaskIdParams taskIdParams = new TaskIdParams(taskId);
        
        // 取消远程任务
        a2aClient.cancelTask(taskIdParams, null);
        return Mono.just(Msg.builder()
            .content(TextBlock.builder()
                .text("Task " + taskId + " interrupt successfully.")
                .build())
            .build());
    }
    
    // 生命周期 Hook：构建和释放 A2A 客户端
    private class A2aClientLifecycleHook implements Hook {
        @Override
        public <T extends HookEvent> Mono<T> onEvent(T event) {
            if (event instanceof PreCallEvent) {
                currentRequestId = UUID.randomUUID().toString();
                clientEventContext = new ClientEventContext(currentRequestId, A2aAgent.this);
                a2aClient = buildA2aClient(getName());
            } else if (event instanceof PostCallEvent || event instanceof ErrorEvent) {
                tryReleaseResource();
            }
            return Mono.just(event);
        }
        
        private void tryReleaseResource() {
            clientEventContext = null;
            if (a2aClient != null) {
                a2aClient.close();
                a2aClient = null;
            }
        }
    }
    
    private Client buildA2aClient(String name) {
        // 从 AgentCardResolver 获取 AgentCard
        AgentCard agentCard = agentCardResolver.getAgentCard(name);
        
        // 构建 A2A 客户端
        ClientBuilder builder = Client.builder(agentCard);
        
        // 配置传输层（默认 JSON-RPC）
        if (a2aAgentConfig.clientTransports().isEmpty()) {
            builder.withTransport(JSONRPCTransport.class, new JSONRPCTransportConfig());
        } else {
            a2aAgentConfig.clientTransports().forEach(builder::withTransport);
        }
        
        return builder.build();
    }
}

// AgentCardResolver.java - AgentCard 解析器接口
interface AgentCardResolver {
    AgentCard getAgentCard(String agentName);
}

// WellKnownAgentCardResolver.java - 从服务发现获取 AgentCard
class WellKnownAgentCardResolver implements AgentCardResolver {
    private final String baseUrl;
    private final String wellKnownPath;
    
    @Override
    public AgentCard getAgentCard(String agentName) {
        // 从 Nacos 或其他注册中心发现服务
        ServiceInstance instance = serviceDiscovery.discover(agentName);
        
        // 获取 AgentCard
        String agentCardUrl = instance.getUrl() + wellKnownPath;
        return httpClient.get(agentCardUrl, AgentCard.class);
    }
}
```

**设计要点：**
- A2A 智能体完全兼容 AgentScope Agent 接口
- 通过 AgentCard 实现服务发现和协议协商
- 支持中断和取消远程任务
- 客户端生命周期由 Hook 管理，确保资源释放

---

## 4. 生产就绪

### 4.1 高性能 - 响应式架构

**实现原理：**

基于 Project Reactor 实现非阻塞响应式执行，支持流式处理和背压控制。

**关键伪代码：**

```java
// ReActAgent.java - 响应式执行
class ReActAgent {
    // 流式推理
    private Mono<Msg> reasoning(int iter, boolean ignoreMaxIters) {
        ReasoningContext context = new ReasoningContext(getName());
        
        return checkInterruptedAsync()
            .then(notifyPreReasoningEvent(prepareMessages()))
            .flatMapMany(event -> {
                // 流式调用模型，支持背压
                return model.stream(
                    event.getInputMessages(),
                    toolkit.getToolSchemas(),
                    options
                )
                .concatMap(chunk -> checkInterruptedAsync().thenReturn(chunk))
                .onBackpressureBuffer();  // 背压缓冲
            })
            .doOnNext(chunk -> {
                // 实时处理每个 chunk
                List<Msg> chunkMsgs = context.processChunk(chunk);
                for (Msg msg : chunkMsgs) {
                    notifyReasoningChunk(msg, context).subscribe();
                }
            })
            .then(Mono.defer(() -> Mono.justOrEmpty(context.buildFinalMessage())));
    }
    
    // 并行工具执行
    private Mono<List<ToolResultBlock>> executeToolCalls(
        List<ToolUseBlock> toolCalls
    ) {
        return toolkit.callTools(
            toolCalls,
            toolExecutionConfig,
            this,
            toolExecutionContext
        );
    }
}

// Toolkit.java - 工具并行执行
class Toolkit {
    Mono<List<ToolResultBlock>> callTools(
        List<ToolUseBlock> toolCalls,
        ExecutionConfig config,
        Agent agent,
        ToolExecutionContext context
    ) {
        return Flux.fromIterable(toolCalls)
            .flatMap(toolCall -> {
                Tool tool = getTool(toolCall.getName());
                return tool.callAsync(new ToolCallParam(toolCall, context))
                    .onErrorResume(e -> Mono.just(ToolResultBlock.error(e.getMessage())))
                    .subscribeOn(Schedulers.boundedElastic());  // 异步执行
            }, 10)  // 并发度：10
            .collectList();
    }
}
```

**设计要点：**
- 流式处理：模型响应和工具执行都支持流式，降低延迟
- 非阻塞：所有 I/O 操作使用 Mono/Flux，不阻塞线程
- 背压控制：通过 `onBackpressureBuffer()` 处理生产速度 > 消费速度的情况
- 并发执行：工具可以并行执行，提高吞吐量

### 4.2 安全沙箱

**实现原理：**

通过 `ToolExecutionContext` 传递沙箱配置，工具执行在隔离环境中进行。

**关键伪代码：**

```java
// ToolExecutionContext.java - 工具执行上下文
class ToolExecutionContext {
    private SandboxConfig sandboxConfig;
    private UserIdentity userIdentity;
    private Map<String, Object> permissions;
    
    public SandboxConfig getSandboxConfig() {
        return sandboxConfig;
    }
}

// SandboxConfig.java - 沙箱配置
class SandboxConfig {
    private SandboxType type;  // DOCKER, PROCESS, NONE
    private Map<String, String> resourceLimits;  // CPU, Memory, Disk
    private List<String> allowedOperations;  // 允许的操作列表
    private List<String> blockedPaths;  // 禁止访问的路径
}

// ToolExecutor.java - 沙箱执行器
class ToolExecutor {
    Mono<ToolResultBlock> executeInSandbox(
        Tool tool,
        ToolCallParam param,
        SandboxConfig config
    ) {
        if (config.getType() == SandboxType.DOCKER) {
            return executeInDocker(tool, param, config);
        } else if (config.getType() == SandboxType.PROCESS) {
            return executeInProcess(tool, param, config);
        } else {
            return tool.callAsync(param);
        }
    }
    
    private Mono<ToolResultBlock> executeInDocker(
        Tool tool,
        ToolCallParam param,
        SandboxConfig config
    ) {
        // 创建 Docker 容器
        DockerContainer container = dockerClient.createContainer(
            config.getImage(),
            config.getResourceLimits()
        );
        
        // 执行工具代码
        return container.execute(tool.getCode(), param.getInput())
            .map(result -> ToolResultBlock.success(result))
            .doFinally(signalType -> container.remove())
            .timeout(Duration.ofSeconds(config.getTimeout()));
    }
}
```

**设计要点：**
- 支持多种沙箱类型：Docker、进程隔离、无沙箱
- 资源限制：CPU、内存、磁盘、网络
- 权限控制：基于用户身份和权限列表
- 超时控制：防止工具执行时间过长

### 4.3 可观测性 - OpenTelemetry 集成

**实现原理：**

通过 `TracerRegistry` 集成 OpenTelemetry，在关键执行点记录追踪数据。

**关键伪代码：**

```java
// AgentBase.java - 追踪集成
class AgentBase {
    @Override
    public final Mono<Msg> call(List<Msg> msgs) {
        return TracerRegistry.get()
            .callAgent(this, msgs, () -> {
                return notifyPreCall(msgs)
                    .flatMap(this::doCall)
                    .flatMap(this::notifyPostCall)
                    .onErrorResume(createErrorHandler(msgs.toArray(new Msg[0])));
            })
            .doFinally(signalType -> running.set(false));
    }
}

// TracerRegistry.java - 追踪注册表
class TracerRegistry {
    private static final TracerRegistry INSTANCE = new TracerRegistry();
    private Tracer tracer;
    
    public static TracerRegistry get() {
        return INSTANCE;
    }
    
    public <T> Mono<T> callAgent(
        Agent agent,
        List<Msg> msgs,
        Supplier<Mono<T>> operation
    ) {
        Span span = tracer.spanBuilder("agent.call")
            .setAttribute("agent.name", agent.getName())
            .setAttribute("agent.id", agent.getAgentId())
            .setAttribute("messages.count", msgs.size())
            .startSpan();
        
        return Mono.fromCallable(() -> {
                try (Scope scope = span.makeCurrent()) {
                    return operation.get().block();
                } finally {
                    span.end();
                }
            })
            .subscribeOn(Schedulers.boundedElastic());
    }
}

// ReActAgent.java - 推理和行动追踪
class ReActAgent {
    private Mono<Msg> reasoning(int iter, boolean ignoreMaxIters) {
        return TracerRegistry.get()
            .span("react.reasoning", span -> {
                span.setAttribute("iteration", iter);
                span.setAttribute("model", model.getModelName());
                
                return executeReasoningLogic(iter, ignoreMaxIters)
                    .doOnNext(msg -> {
                        span.setAttribute("tool_calls.count", 
                            msg.getContentBlocks(ToolUseBlock.class).size());
                    });
            });
    }
    
    private Mono<Msg> acting(int iter) {
        return TracerRegistry.get()
            .span("react.acting", span -> {
                span.setAttribute("iteration", iter);
                
                return executeToolCalls(toolCalls)
                    .doOnNext(results -> {
                        span.setAttribute("tools.executed", results.size());
                        span.setAttribute("tools.success", 
                            results.stream().filter(r -> !r.isError()).count());
                    });
            });
    }
}
```

**设计要点：**
- 分布式追踪：每个 Agent 调用、推理、行动都有独立的 Span
- 属性记录：记录关键指标（迭代次数、工具调用数、成功/失败数）
- 错误追踪：错误事件自动记录到追踪系统
- 性能分析：通过追踪数据分析性能瓶颈

---

## 总结

AgentScope Java 通过以下设计实现了生产级 AI 智能体框架：

1. **响应式架构**：基于 Project Reactor，支持流式处理和并发执行
2. **Hook 系统**：统一的扩展点，支持运行时介入和功能增强
3. **状态管理**：通过 StateModule 实现状态持久化和恢复
4. **工具系统**：灵活的工具体系，支持 MCP、A2A 等协议集成
5. **内存管理**：短期记忆和长期记忆分离，支持多种记忆模式
6. **可观测性**：原生 OpenTelemetry 集成，完整的追踪和监控

这些设计使得 AgentScope Java 既能支持快速原型开发，又能满足企业级生产环境的需求。
