package io.agentscope.yourmythos.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.JsonNode;
import io.agentscope.core.ReActAgent;
import io.agentscope.core.agent.EventType;
import io.agentscope.core.agent.StreamOptions;
import io.agentscope.core.message.ContentBlock;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.MsgRole;
import io.agentscope.core.message.TextBlock;
import io.agentscope.core.message.ToolUseBlock;
import io.agentscope.core.message.ToolResultBlock;
import io.agentscope.core.message.GenerateReason;
import io.agentscope.yourmythos.agent.HostAgent;
import io.agentscope.yourmythos.model.GenerationChunk;
import io.agentscope.yourmythos.model.Novel;
import io.agentscope.yourmythos.model.Novel.NovelStatus;
import io.agentscope.yourmythos.model.NovelContentResponse;
import io.agentscope.yourmythos.model.PlotChoice;
import io.agentscope.yourmythos.hook.ChatSystemMessageHook;
import io.agentscope.yourmythos.hook.PlanExecutionHitlHook;
import io.agentscope.yourmythos.hook.HostAgentConfirmationHook;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.publisher.Sinks;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.Optional;

/**
 * Legacy generation service (deprecated).
 *
 * <p>This service is kept for backward compatibility with PlanningService.
 * New novel writing flow should use {@link io.agentscope.yourmythos.web.novel.NovelWritingGame}
 * via {@link io.agentscope.yourmythos.web.novel.NovelWebController}.
 *
 * <p>Public entry points ({@code startGeneration}, {@code streamGeneration}) are deprecated.
 * Internal methods ({@code streamChatResponse}, {@code handleUserMessage}) are still used by
 * PlanningService and will be migrated in a future refactor.
 */
@Service
@Deprecated
public class GenerationService {
    
    @Autowired
    @Lazy  // 延迟初始化，打破循环依赖
    private HostAgent hostAgent;
    
    @Autowired
    private NovelService novelService;
    
    @Autowired
    private ObservabilityService observabilityService;
    
    @Autowired
    private PlotChoiceService plotChoiceService;
    
    @Autowired
    private CheckpointService checkpointService;
    
    @Autowired
    private ChatSystemMessageService systemMessageService;
    
    @Autowired
    private ChatSystemMessageHook systemMessageHook;
    
    @Autowired
    private HostAgentConfirmationHook hostAgentConfirmationHook;
    
    @Autowired
    private PlanExecutionHitlHook planExecutionHitlHook;
    
    private final ConcurrentHashMap<String, ReActAgent> activeSessions = new ConcurrentHashMap<>();
    private final ObjectMapper objectMapper = new ObjectMapper();
    
    // 用于累积流式内容
    private final ConcurrentHashMap<String, StringBuilder> contentBuffers = new ConcurrentHashMap<>();
    
    // 存储暂停的agent，等待恢复
    private final ConcurrentHashMap<String, ReActAgent> pausedAgents = new ConcurrentHashMap<>();
    
    /**
     * @deprecated Use {@link io.agentscope.yourmythos.web.novel.NovelWebController#start(String)} instead.
     */
    @Deprecated
    public String startGeneration(String novelId, Integer targetChapters, Integer wordsPerChapter) {
        String sessionId = UUID.randomUUID().toString();
        
        // 记录生成开始
        observabilityService.logGenerationPhase("GENERATION_START", novelId, 
            String.format("Target: %d chapters, %d words per chapter", targetChapters, wordsPerChapter));
        
        // 更新小说状态为生成中
        novelService.updateNovelStatus(novelId, NovelStatus.GENERATING);
        
        // 创建HostAgent实例
        ReActAgent agent = hostAgent.createHostAgent(novelId);
        
        // 尝试从持久化检查点恢复状态
        boolean restored = checkpointService.loadCheckpoint(novelId, agent);
        if (restored) {
            observabilityService.logContextChange("HostAgent", "CHECKPOINT_RESTORED", "Restored agent state from database for novel: " + novelId);
        }
        
        activeSessions.put(sessionId, agent);
        
        return sessionId;
    }
    
    /**
     * @deprecated Use {@link io.agentscope.yourmythos.web.novel.NovelWebController#stream(String)} instead.
     */
    @Deprecated
    public Flux<String> streamGeneration(String novelId, String sessionId) {
        ReActAgent agent = activeSessions.get(sessionId);
        if (agent == null) {
            // Session 不存在，尝试从 checkpoint 恢复或创建新的 agent
            ReActAgent newAgent = hostAgent.createHostAgent(novelId);
            
            // 尝试从持久化检查点恢复状态
            boolean restored = checkpointService.loadCheckpoint(novelId, newAgent);
            if (restored) {
                observabilityService.logContextChange("HostAgent", "CHECKPOINT_RESTORED", 
                    "Restored agent state from checkpoint for novel: " + novelId);
            }
            
            // 将 agent 添加到 activeSessions
            activeSessions.put(sessionId, newAgent);
            
            observabilityService.logContextChange("HostAgent", "SESSION_RECREATED", 
                "Recreated session " + sessionId + " for novel: " + novelId);
            
            agent = newAgent;
        }
        
        final ReActAgent finalAgent = agent;
        Novel novel = novelService.getNovelById(novelId)
            .orElseThrow(() -> new RuntimeException("Novel not found: " + novelId));
        
        // 构建生成请求
        String prompt = String.format(
            "请为小说《%s》生成第%d章。\n" +
            "小说类型：%s\n" +
            "文字风格：%s\n" +
            "目标字数：%d字\n" +
            "请生成完整的章节内容，包括章节标题和正文。",
            novel.getTitle(),
            novel.getTotalChapters() + 1,
            novel.getGenre() != null ? novel.getGenre() : "通用",
            novel.getStyle() != null ? novel.getStyle() : "流畅自然",
            2000
        );
        
        // 检查内存中是否已经有这条消息（如果是恢复生成的）
        boolean hasPrompt = finalAgent.getMemory().getMessages().stream()
            .anyMatch(m -> m.getRole() == MsgRole.USER && m.getTextContent().contains("生成第" + (novel.getTotalChapters() + 1) + "章"));

        // 检查是否有待处理的 tool call
        // 通过检查最后一条 assistant 消息是否包含未完成的 ToolUseBlock 来判断
        boolean hasPendingToolCalls = finalAgent.getMemory().getMessages().stream()
            .filter(m -> m.getRole() == MsgRole.ASSISTANT)
            .reduce((first, second) -> second) // 获取最后一条
            .map(msg -> {
                // 检查是否有 ToolUseBlock
                if (!msg.hasContentBlocks(ToolUseBlock.class)) {
                    return false;
                }
                // 检查这些 ToolUseBlock 是否都有对应的 ToolResultBlock
                List<ToolUseBlock> toolCalls = msg.getContentBlocks(ToolUseBlock.class);
                Set<String> toolCallIds = toolCalls.stream()
                    .map(ToolUseBlock::getId)
                    .collect(java.util.stream.Collectors.toSet());
                // 检查所有消息中是否有对应的 ToolResultBlock
                List<Msg> allMessages = finalAgent.getMemory().getMessages();
                Set<String> resultIds = allMessages.stream()
                    .flatMap(m -> m.getContentBlocks(ToolResultBlock.class).stream())
                    .map(ToolResultBlock::getId)
                    .collect(java.util.stream.Collectors.toSet());
                // 如果有 tool call 但没有对应的 result，说明有待处理的 tool call
                return !resultIds.containsAll(toolCallIds);
            })
            .orElse(false);

        // 如果有待处理的 tool call，必须使用无参数的 stream() 继续执行
        // 不能传入新的 userMsg，因为那会导致验证失败
        Msg userMsg = (hasPendingToolCalls || hasPrompt) ? null : Msg.builder()
            .name("User")
            .role(MsgRole.USER)
            .content(TextBlock.builder().text(prompt).build())
            .build();
        
        StreamOptions streamOptions = StreamOptions.builder()
            .eventTypes(EventType.REASONING, EventType.AGENT_RESULT, EventType.TOOL_RESULT)
            .incremental(true)
            .build();
        
        // 记录章节生成开始
        observabilityService.logGenerationPhase("CHAPTER_GENERATION_START", novelId, 
            String.format("Chapter %d: %s", novel.getTotalChapters() + 1, novel.getTitle()));
        
        // 初始化内容缓冲区
        contentBuffers.put(sessionId, new StringBuilder());
        
        // 使用上下文对象封装变量，避免在 lambda 中使用 final 变量
        GenerationContext context = new GenerationContext(
            novelId, 
            sessionId, 
            novel.getTotalChapters() + 1
        );
        
        // 如果有待处理的 tool call，必须使用无参数的 stream() 继续执行
        // 如果 userMsg 为 null，也使用无参数的 stream()
        // 使用结构化输出，让模型直接输出纯小说内容
        return (userMsg != null 
            ? finalAgent.stream(userMsg, streamOptions, NovelContentResponse.class) 
            : finalAgent.stream(streamOptions, NovelContentResponse.class))
            .doOnNext(event -> {
                // 记录每个事件（用于调试）
                observabilityService.logEvent("HostAgent", event, 
                    String.format("Novel: %s, Chapter: %d", context.getNovelId(), context.getChapterNum()));
                
                // 检测HITL暂停或工具挂起
                if (event.isLast()) {
                    Msg msg = event.getMessage();
                    if (msg != null) {
                        GenerateReason reason = msg.getGenerateReason();
                        if (reason == GenerateReason.REASONING_STOP_REQUESTED ||
                            reason == GenerateReason.ACTING_STOP_REQUESTED) {
                            // Agent因HITL暂停，检查是否有待处理的选择
                            checkAndNotifyHitlPause(context.getNovelId(), context.getSessionId());
                        } else if (reason == GenerateReason.TOOL_SUSPENDED) {
                            // Agent因工具挂起暂停，保存状态并通知
                            ReActAgent pausedAgent = activeSessions.get(context.getSessionId());
                            if (pausedAgent != null) {
                                pausedAgents.put(context.getSessionId(), pausedAgent);
                                checkpointService.saveCheckpoint(context.getNovelId(), pausedAgent);
                            }
                            observabilityService.logGenerationPhase("TOOL_SUSPENDED", context.getNovelId(), 
                                "Agent paused due to suspended tool calls");
                        }
                    }
                }
            })
            .filter(event -> !event.isLast())
            .flatMap(event -> {
                String text = event.getMessage().getTextContent();
                if (text == null || text.trim().isEmpty()) {
                    // 跳过空文本，返回空的Mono
                    return Mono.empty();
                }
                
                // 根据事件类型判断内容类型
                GenerationChunk.ContentType contentType;
                EventType eventType = event.getType();
                
                if (eventType == EventType.AGENT_RESULT) {
                    // AGENT_RESULT是最终的小说内容
                    contentType = GenerationChunk.ContentType.CONTENT;
                    
                    // 尝试从消息中提取结构化数据
                    NovelContentResponse structuredData = null;
                    try {
                        structuredData = event.getMessage().getStructuredData(NovelContentResponse.class);
                    } catch (Exception e) {
                        // 如果提取失败，继续使用文本内容
                    }
                    
                    // 如果成功提取到结构化数据，优先使用 novelContent
                    String contentToUse;
                    String novelContentToUse = null;
                    if (structuredData != null && structuredData.getNovelContent() != null && !structuredData.getNovelContent().trim().isEmpty()) {
                        // 使用结构化输出中的纯小说内容
                        contentToUse = structuredData.getNovelContent();
                        novelContentToUse = structuredData.getNovelContent();
                    } else {
                        // 回退到文本内容（流式过程中的文本）
                        contentToUse = text;
                        novelContentToUse = text; // 如果没有结构化数据，使用文本内容作为novelContent
                    }
                    
                    // 累积内容并增量解析
                    StringBuilder buffer = contentBuffers.get(context.getSessionId());
                    if (buffer == null) {
                        buffer = new StringBuilder();
                        contentBuffers.put(context.getSessionId(), buffer);
                    }
                    
                    // 计算新增的内容（避免重复）
                    buffer.append(contentToUse);
                    String newContent = contentToUse; // 流式过程中，每次都是新增内容
                    
                    // 如果有结构化数据且包含章节标题，处理章节标题
                    if (structuredData != null && structuredData.getChapterTitle() != null) {
                        // 创建章节标题块
                        Map<String, Object> chapterMetadata = new HashMap<>();
                        chapterMetadata.put("chapterNumber", structuredData.getChapterNumber());
                        chapterMetadata.put("title", structuredData.getChapterTitle());
                        
                        GenerationChunk titleChunk = new GenerationChunk(
                            contentType,
                            structuredData.getChapterTitle(),
                            structuredData.getChapterTitle(), // novelContent 也是标题
                            eventType.name(),
                            GenerationChunk.StructureType.CHAPTER_TITLE,
                            chapterMetadata,
                            null
                        );
                        
                        try {
                            String titleJson = objectMapper.writeValueAsString(titleChunk);
                            if (titleJson != null && !titleJson.isEmpty()) {
                                return Mono.just(titleJson);
                            }
                        } catch (Exception e) {
                            e.printStackTrace();
                        }
                    }
                    
                    // 处理正文内容
                    if (newContent != null && !newContent.trim().isEmpty()) {
                        // 直接返回文本内容，不进行解析
                        GenerationChunk chunk = new GenerationChunk(
                            contentType,
                            newContent, // text字段保留原始内容（用于调试）
                            novelContentToUse != null ? novelContentToUse : newContent, // novelContent 是纯小说内容
                            eventType.name(),
                            GenerationChunk.StructureType.TEXT,
                            null,
                            null
                        );
                        
                        try {
                            String json = objectMapper.writeValueAsString(chunk);
                            if (json != null && !json.isEmpty()) {
                                return Mono.just(json);
                            }
                        } catch (Exception e) {
                            e.printStackTrace();
                        }
                    }
                    
                    return Mono.empty();
                } else {
                    // REASONING和TOOL_RESULT是规划信息
                    // PlanNotebook 会自动管理规划信息，这里不需要额外处理
                    // 规划变化会通过 Hook 自动广播
                    return Mono.empty();
                }
            })
            .doFinally(signal -> {
                // 清理缓冲区
                contentBuffers.remove(context.getSessionId());
                
                // 记录生成完成
                observabilityService.logGenerationPhase("CHAPTER_GENERATION_COMPLETE", context.getNovelId(), 
                    String.format("Chapter %d generation finished", context.getChapterNum()));
                
                activeSessions.remove(context.getSessionId());
                pausedAgents.remove(context.getSessionId());
                novelService.updateNovelStatus(context.getNovelId(), NovelStatus.DRAFT);
                
                // 清理规划信息（可选，根据需求决定是否保留）
                // planningService.clearPlanning(context.getNovelId());
            });
    }
    
    /**
     * 处理用户消息并返回 SSE 流（用于交互对话）
     * 返回 HostAgent 的完整响应，包括 REASONING 和 TOOL_RESULT
     */
    public Flux<String> streamChatResponse(String novelId, String sessionId, String message) {
        ReActAgent agent = activeSessions.get(sessionId);
        if (agent == null) {
            // 先检查 pausedAgents
            agent = pausedAgents.get(sessionId);
            
            // 如果 pausedAgents 中也没有，尝试从 checkpoint 恢复或创建新的 agent
            if (agent == null) {
                ReActAgent newAgent = hostAgent.createHostAgent(novelId);
                
                // 尝试从持久化检查点恢复状态
                boolean restored = checkpointService.loadCheckpoint(novelId, newAgent);
                if (restored) {
                    observabilityService.logContextChange("HostAgent", "CHECKPOINT_RESTORED", 
                        "Restored agent state from checkpoint for novel: " + novelId);
                }
                
                // 将 agent 添加到 activeSessions
                activeSessions.put(sessionId, newAgent);
                
                observabilityService.logContextChange("HostAgent", "SESSION_RECREATED", 
                    "Recreated session " + sessionId + " for novel: " + novelId);
                
                agent = newAgent;
            } else {
                // 从 pausedAgents 恢复，移回 activeSessions
                pausedAgents.remove(sessionId);
                activeSessions.put(sessionId, agent);
            }
        }
        
        final ReActAgent finalAgent = agent;
        Msg userMsg = Msg.builder()
            .name("User")
            .role(MsgRole.USER)
            .content(TextBlock.builder().text(message).build())
            .build();
            
        StreamOptions streamOptions = StreamOptions.builder()
            .eventTypes(EventType.REASONING, EventType.AGENT_RESULT, EventType.TOOL_RESULT)
            .incremental(true)
            .build();
        
        // 使用上下文对象封装变量
        // 创建系统消息sink并注册，用于Hook emit系统消息
        Sinks.Many<String> systemMessageSink = Sinks.many().unicast().onBackpressureBuffer();
        systemMessageService.registerSink(sessionId, systemMessageSink);
        
        // 关联agent与sessionId，以便Hook可以找到对应的sink
        systemMessageHook.associateAgent(finalAgent.getAgentId(), sessionId);
        
        // 关联agent与novelId，以便PlanExecutionHitlHook可以拦截finish_plan工具调用
        if (planExecutionHitlHook != null) {
            planExecutionHitlHook.associateAgent(finalAgent.getAgentId(), novelId);
        }
        
        // 关联agent与novelId，以便HostAgentConfirmationHook可以检测确认询问
        if (hostAgentConfirmationHook != null) {
            hostAgentConfirmationHook.associateAgent(finalAgent.getName(), novelId);
        }
        
        // 合并系统消息流和agent响应流
        // 系统消息需要直接作为文本发送（SSE格式），前端会识别[SYSTEM]前缀
        Flux<String> systemMessageFlux = systemMessageSink.asFlux()
            .doFinally(signal -> {
                // 清理：取消注册sink和agent关联
                systemMessageService.unregisterSink(sessionId);
                systemMessageHook.removeAgent(finalAgent.getAgentId());
                if (planExecutionHitlHook != null) {
                    planExecutionHitlHook.removeAgent(finalAgent.getAgentId());
                }
                if (hostAgentConfirmationHook != null) {
                    hostAgentConfirmationHook.associateAgent(finalAgent.getName(), null); // 清除关联
                }
            });
        
        return systemMessageFlux
            .mergeWith(finalAgent.stream(userMsg, streamOptions)
                .doOnNext(event -> {
                    observabilityService.logEvent("HostAgent", event, 
                        String.format("Novel: %s, UserMsg: %s", novelId, message));
                })
                .filter(event -> !event.isLast())
                .map(event -> {
                    Msg msg = event.getMessage();
                    if (msg == null) {
                        return "";
                    }
                    
                    EventType eventType = event.getType();
                    
                    // 对于 TOOL_RESULT 事件，提取工具输出（只显示总结性内容）
                    if (eventType == EventType.TOOL_RESULT) {
                        List<ToolResultBlock> toolResults = msg.getContentBlocks(ToolResultBlock.class);
                        if (!toolResults.isEmpty()) {
                            StringBuilder sb = new StringBuilder();
                            for (ToolResultBlock result : toolResults) {
                                String toolName = result.getName();
                                
                                // 检查是否是子Agent工具调用
                                boolean isSubAgentTool = toolName != null && toolName.endsWith("-agent-tool");
                                
                                List<ContentBlock> outputs = result.getOutput();
                                if (outputs != null) {
                                    for (ContentBlock block : outputs) {
                                        if (block instanceof TextBlock) {
                                            String text = ((TextBlock) block).getText();
                                            if (text != null && !text.trim().isEmpty()) {
                                                if (isSubAgentTool) {
                                                    // 对于子Agent工具调用，解析JSON，只提取最终的AGENT_RESULT文本内容
                                                    String summary = extractSubAgentSummary(text);
                                                    if (summary != null && !summary.isEmpty()) {
                                                        sb.append(summary);
                                                    }
                                                } else {
                                                    // 对于其他工具调用，直接使用文本（但可以进一步过滤）
                                                    // 只显示最终结果，不显示中间过程
                                                    String filtered = filterToolResultSummary(text);
                                                    if (filtered != null && !filtered.isEmpty()) {
                                                        sb.append(filtered);
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            String result = sb.toString();
                            // 如果结果为空，不返回（避免显示空内容）
                            return result.isEmpty() ? "" : result;
                        }
                        return "";
                    }
                    
                    // 对于 REASONING 事件，不显示（只显示总结性内容）
                    if (eventType == EventType.REASONING) {
                        return "";
                    }
                    
                    // 对于 AGENT_RESULT 事件，提取文本内容（这是HostAgent的最终总结）
                    // 同时检查是否包含小说内容，如果有则发送到"小说内容"区域
                    if (eventType == EventType.AGENT_RESULT) {
                        String text = msg.getTextContent();
                        if (text == null || text.trim().isEmpty()) {
                            return "";
                        }
                        
                        // 尝试提取结构化数据，检查是否包含小说内容
                        try {
                            NovelContentResponse structuredData = msg.getStructuredData(NovelContentResponse.class);
                            if (structuredData != null && structuredData.getNovelContent() != null && !structuredData.getNovelContent().trim().isEmpty()) {
                                // 如果包含小说内容，需要同时发送到"小说内容"区域
                                // 这里只返回总结性文本，小说内容会通过streamGeneration方法发送
                                // 或者可以通过特殊的标记让前端识别并处理
                                String novelContent = structuredData.getNovelContent();
                                
                                // 创建包含小说内容的特殊格式消息
                                // 前端需要解析这个格式，将novelContent发送到"小说内容"区域
                                Map<String, Object> contentMessage = new HashMap<>();
                                contentMessage.put("type", "NOVEL_CONTENT");
                                contentMessage.put("content", novelContent);
                                contentMessage.put("summary", text); // HostAgent的总结
                                
                                try {
                                    String json = objectMapper.writeValueAsString(contentMessage);
                                    return json;
                                } catch (Exception e) {
                                    // 如果序列化失败，只返回文本
                                    return text;
                                }
                            }
                        } catch (Exception e) {
                            // 如果提取失败，继续使用文本内容
                        }
                        
                        return text;
                    }
                    
                    return "";
                })
                .filter(text -> text != null && !text.isEmpty())
            );
    }

    /**
     * 处理用户消息并继续生成
     */
    public Flux<String> handleUserMessage(String novelId, String sessionId, String message) {
        ReActAgent agent = activeSessions.get(sessionId);
        if (agent == null) {
            // 先检查 pausedAgents
            agent = pausedAgents.get(sessionId);
            
            // 如果 pausedAgents 中也没有，尝试从 checkpoint 恢复或创建新的 agent
            if (agent == null) {
                ReActAgent newAgent = hostAgent.createHostAgent(novelId);
                
                // 尝试从持久化检查点恢复状态
                boolean restored = checkpointService.loadCheckpoint(novelId, newAgent);
                if (restored) {
                    observabilityService.logContextChange("HostAgent", "CHECKPOINT_RESTORED", 
                        "Restored agent state from checkpoint for novel: " + novelId);
                }
                
                // 将 agent 添加到 activeSessions
                activeSessions.put(sessionId, newAgent);
                
                observabilityService.logContextChange("HostAgent", "SESSION_RECREATED", 
                    "Recreated session " + sessionId + " for novel: " + novelId);
                
                agent = newAgent;
            } else {
                // 从 pausedAgents 恢复，移回 activeSessions
                pausedAgents.remove(sessionId);
                activeSessions.put(sessionId, agent);
            }
        }
        
        final ReActAgent finalAgent = agent;
        Msg userMsg = Msg.builder()
            .name("User")
            .role(MsgRole.USER)
            .content(TextBlock.builder().text(message).build())
            .build();
            
        StreamOptions streamOptions = StreamOptions.builder()
            .eventTypes(EventType.REASONING, EventType.AGENT_RESULT, EventType.TOOL_RESULT)
            .incremental(true)
            .build();
            
        // 使用上下文对象封装变量
        GenerationContext context = new GenerationContext(novelId, sessionId, 0);
        
        // 初始化内容缓冲区
        contentBuffers.put(sessionId, new StringBuilder());
        
        // 创建系统消息sink并注册，用于Hook emit系统消息
        Sinks.Many<String> systemMessageSink = Sinks.many().unicast().onBackpressureBuffer();
        systemMessageService.registerSink(sessionId, systemMessageSink);
        
        // 关联agent与sessionId，以便Hook可以找到对应的sink
        systemMessageHook.associateAgent(finalAgent.getAgentId(), sessionId);
        
        // 关联agent与novelId，以便PlanExecutionHitlHook可以拦截finish_plan工具调用
        if (planExecutionHitlHook != null) {
            planExecutionHitlHook.associateAgent(finalAgent.getAgentId(), novelId);
        }
        
        // 合并系统消息流和agent响应流
        // 系统消息需要格式化为GenerationChunk JSON格式，以便前端统一处理
        Flux<String> systemMessageFlux = systemMessageSink.asFlux()
            .map(systemMsg -> {
                // 系统消息格式为 "[SYSTEM] 消息内容"
                // 需要格式化为GenerationChunk JSON格式
                try {
                    GenerationChunk chunk = new GenerationChunk(
                        GenerationChunk.ContentType.SYSTEM,
                        systemMsg, // 包含[SYSTEM]前缀的完整消息
                        null, // 系统消息不需要novelContent
                        "SYSTEM",
                        GenerationChunk.StructureType.TEXT,
                        null,
                        null
                    );
                    return objectMapper.writeValueAsString(chunk);
                } catch (Exception e) {
                    e.printStackTrace();
                    return systemMsg; // 如果序列化失败，返回原始消息
                }
            })
            .doFinally(signal -> {
                // 清理：取消注册sink和agent关联
                systemMessageService.unregisterSink(sessionId);
                systemMessageHook.removeAgent(finalAgent.getAgentId());
                if (planExecutionHitlHook != null) {
                    planExecutionHitlHook.removeAgent(finalAgent.getAgentId());
                }
                if (hostAgentConfirmationHook != null) {
                    hostAgentConfirmationHook.associateAgent(finalAgent.getName(), null); // 清除关联
                }
            });
        
        // 使用结构化输出，让模型直接输出纯小说内容
        return systemMessageFlux.mergeWith(finalAgent.stream(userMsg, streamOptions, NovelContentResponse.class)
            .doOnNext(event -> {
                observabilityService.logEvent("HostAgent", event, 
                    String.format("Novel: %s, UserMsg: %s", novelId, message));
                
                // 检测HITL暂停或工具挂起
                if (event.isLast()) {
                    Msg msg = event.getMessage();
                    if (msg != null) {
                        GenerateReason reason = msg.getGenerateReason();
                        if (reason == GenerateReason.REASONING_STOP_REQUESTED ||
                            reason == GenerateReason.ACTING_STOP_REQUESTED) {
                            checkAndNotifyHitlPause(context.getNovelId(), context.getSessionId());
                        } else if (reason == GenerateReason.TOOL_SUSPENDED) {
                            // Agent因工具挂起暂停，保存状态
                            ReActAgent pausedAgent = activeSessions.get(context.getSessionId());
                            if (pausedAgent != null) {
                                pausedAgents.put(context.getSessionId(), pausedAgent);
                                checkpointService.saveCheckpoint(context.getNovelId(), pausedAgent);
                            }
                            observabilityService.logGenerationPhase("TOOL_SUSPENDED", context.getNovelId(), 
                                "Agent paused due to suspended tool calls");
                        }
                    }
                }
            })
            .filter(event -> !event.isLast())
            .flatMap(event -> {
                String text = event.getMessage().getTextContent();
                if (text == null || text.trim().isEmpty()) {
                    return Mono.empty();
                }
                
                GenerationChunk.ContentType contentType;
                EventType eventType = event.getType();
                
                if (eventType == EventType.AGENT_RESULT) {
                    contentType = GenerationChunk.ContentType.CONTENT;
                    StringBuilder buffer = contentBuffers.get(context.getSessionId());
                    if (buffer == null) {
                        buffer = new StringBuilder();
                        contentBuffers.put(context.getSessionId(), buffer);
                    }
                    buffer.append(text);
                    String accumulatedContent = buffer.toString();
                    
                    // 直接返回累积的文本内容，不进行解析
                    GenerationChunk chunk = new GenerationChunk(
                        contentType,
                        accumulatedContent,
                        accumulatedContent, // novelContent 就是纯文本
                        eventType.name(),
                        GenerationChunk.StructureType.TEXT,
                        null,
                        null
                    );
                    
                    try {
                        String json = objectMapper.writeValueAsString(chunk);
                        if (json != null && !json.isEmpty()) {
                            return Mono.just(json);
                        }
                    } catch (Exception e) {
                        e.printStackTrace();
                    }
                    return Mono.empty();
                } else {
                    // REASONING和TOOL_RESULT是规划信息
                    // PlanNotebook 会自动管理规划信息，这里不需要额外处理
                    // 规划变化会通过 Hook 自动广播
                    return Mono.empty();
                }
            })
            .doFinally(signal -> {
                contentBuffers.remove(context.getSessionId());
            }));
    }

    /**
     * 检查并通知HITL暂停
     */
    private void checkAndNotifyHitlPause(String novelId, String sessionId) {
        // 检查是否有待处理的选择
        plotChoiceService.getPendingChoice(novelId).ifPresent(choice -> {
            // 保存暂停的agent
            ReActAgent agent = activeSessions.get(sessionId);
            if (agent != null) {
                pausedAgents.put(sessionId, agent);
                // 明确保存持久化检查点
                checkpointService.saveCheckpoint(novelId, agent);
            }
            
            // WebSocket 已下线：HITL 选择将由新的 SSE + /input 流程承接
        });
    }
    
    /**
     * @deprecated Pause/resume functionality is now handled by the new SSE + /input flow.
     */
    @Deprecated
    public boolean pauseGeneration(String novelId, String sessionId) {
        ReActAgent agent = activeSessions.get(sessionId);
        if (agent != null) {
            pausedAgents.put(sessionId, agent);
            activeSessions.remove(sessionId);
            checkpointService.saveCheckpoint(novelId, agent);
            return true;
        }
        // 如果已经在pausedAgents中，也返回true
        if (pausedAgents.containsKey(sessionId)) {
            return true;
        }
        return false;
    }
    
    /**
     * @deprecated Resume functionality is now handled by the new SSE + /input flow.
     */
    @Deprecated
    public Flux<String> resumeGeneration(String novelId, String sessionId) {
        ReActAgent agent = pausedAgents.remove(sessionId);
        if (agent == null) {
            agent = activeSessions.get(sessionId);
        }
        
        // 如果内存中没有，尝试重新创建并恢复
        if (agent == null) {
            agent = hostAgent.createHostAgent(novelId);
            if (!checkpointService.loadCheckpoint(novelId, agent)) {
                return Flux.error(new RuntimeException("Agent state not found for novel: " + novelId));
            }
            activeSessions.put(sessionId, agent);
        }
        
        // 检查是否有plan execution相关的PlotChoice选择
        // 如果用户选择"取消执行"，需要取消finish_plan工具调用
        Optional<PlotChoice> planExecutionChoice = plotChoiceService.getPendingChoices(novelId).stream()
            .filter(choice -> choice.getChoiceType() == PlotChoice.ChoiceType.OTHER 
                && choice.getPrompt() != null 
                && choice.getPrompt().contains("执行规划")
                && choice.getStatus() == PlotChoice.ChoiceStatus.SELECTED)
            .findFirst();
        
        // 使用上下文对象封装变量，避免在 lambda 中使用 final 变量
        final ReActAgent finalAgent = agent; // agent 需要是 final 的
        GenerationContext resumeContext = new GenerationContext(novelId, sessionId, 0, finalAgent);
        
        return Mono.fromCallable(() -> {
                // 如果用户选择"取消执行"，创建取消的ToolResultBlock
                if (planExecutionChoice.isPresent()) {
                    PlotChoice choice = planExecutionChoice.get();
                    if (choice.getSelectedOption() != null && choice.getSelectedOption() == 1) {
                        // 用户选择"取消执行"（索引1）
                        // 需要找到待执行的finish_plan工具调用并取消它
                        // 获取agent的最后一条消息，查找finish_plan工具调用
                        List<Msg> memoryMessages = finalAgent.getMemory().getMessages();
                        for (int i = memoryMessages.size() - 1; i >= 0; i--) {
                            Msg msg = memoryMessages.get(i);
                            List<ToolUseBlock> toolCalls = msg.getContentBlocks(ToolUseBlock.class);
                            for (ToolUseBlock toolCall : toolCalls) {
                                if ("finish_plan".equals(toolCall.getName())) {
                                    // 检查这个工具调用是否已经有结果（如果没有结果，说明是待执行的）
                                    // 通过检查memory中是否有对应的ToolResultBlock来判断
                                    boolean hasResult = false;
                                    for (int j = i + 1; j < memoryMessages.size(); j++) {
                                        Msg nextMsg = memoryMessages.get(j);
                                        List<ToolResultBlock> results = nextMsg.getContentBlocks(ToolResultBlock.class);
                                        for (ToolResultBlock result : results) {
                                            if (toolCall.getId().equals(result.getId())) {
                                                hasResult = true;
                                                break;
                                            }
                                        }
                                        if (hasResult) break;
                                    }
                                    
                                    // 如果没有结果，说明是待执行的，创建取消的ToolResultBlock
                                    if (!hasResult) {
                                        ToolResultBlock cancelResult = ToolResultBlock.of(
                                            toolCall.getId(),
                                            toolCall.getName(),
                                            TextBlock.builder().text("规划执行已取消").build()
                                        );
                                        Msg cancelMsg = Msg.builder()
                                            .role(MsgRole.TOOL)
                                            .content(cancelResult)
                                            .build();
                                        return finalAgent.call(cancelMsg).block();
                                    }
                                }
                            }
                        }
                    }
                }
                // 调用agent.call()继续执行
                return finalAgent.call().block();
            })
            .flatMapMany(response -> {
                // 继续流式执行（无论是否有待处理的工具调用）
                StreamOptions streamOptions = StreamOptions.builder()
                    .eventTypes(EventType.REASONING, EventType.AGENT_RESULT, EventType.TOOL_RESULT)
                    .incremental(true)
                    .build();
                
                // 如果response有内容，先处理它
                Flux<String> responseFlux = Flux.empty();
                if (response != null && response.getTextContent() != null && !response.getTextContent().isEmpty()) {
                    String text = response.getTextContent();
                    StringBuilder buffer = contentBuffers.get(resumeContext.getSessionId());
                    if (buffer == null) {
                        buffer = new StringBuilder();
                        contentBuffers.put(resumeContext.getSessionId(), buffer);
                    }
                    buffer.append(text);
                    
                    String accumulatedContent = buffer.toString();
                    // 直接返回累积的文本内容，不进行解析
                    GenerationChunk chunk = new GenerationChunk(
                        GenerationChunk.ContentType.CONTENT,
                        accumulatedContent,
                        accumulatedContent, // novelContent 就是纯文本
                        EventType.AGENT_RESULT.name(),
                        GenerationChunk.StructureType.TEXT,
                        null,
                        null
                    );
                    
                    try {
                        String json = objectMapper.writeValueAsString(chunk);
                        if (json != null && !json.isEmpty()) {
                            responseFlux = Flux.just(json);
                        }
                    } catch (Exception e) {
                        e.printStackTrace();
                        responseFlux = Flux.empty();
                    }
                }
                
                // 继续流式执行（无参数表示基于当前状态继续）
                // 使用结构化输出，让模型直接输出纯小说内容
                Flux<String> continuationStream = resumeContext.getAgent().stream(streamOptions, NovelContentResponse.class)
                    .doOnNext(event -> {
                        observabilityService.logEvent("HostAgent", event, 
                            String.format("Novel: %s, Resumed", resumeContext.getNovelId()));
                    })
                    .filter(event -> !event.isLast())
                    .flatMap(event -> {
                        String text = event.getMessage().getTextContent();
                        if (text == null || text.trim().isEmpty()) {
                            return Mono.empty();
                        }
                        
                        GenerationChunk.ContentType contentType;
                        EventType eventType = event.getType();
                        
                        if (eventType == EventType.AGENT_RESULT) {
                            contentType = GenerationChunk.ContentType.CONTENT;
                            
                            StringBuilder buffer = contentBuffers.get(resumeContext.getSessionId());
                            if (buffer == null) {
                                buffer = new StringBuilder();
                                contentBuffers.put(resumeContext.getSessionId(), buffer);
                            }
                            
                            buffer.append(text);
                            String accumulatedContent = buffer.toString();
                            
                            // 直接返回累积的文本内容，不进行解析
                            GenerationChunk chunk = new GenerationChunk(
                                contentType,
                                accumulatedContent,
                                accumulatedContent, // novelContent 就是纯文本
                                eventType.name(),
                                GenerationChunk.StructureType.TEXT,
                                null,
                                null
                            );
                            
                            try {
                                String json = objectMapper.writeValueAsString(chunk);
                                if (json != null && !json.isEmpty()) {
                                    return Mono.just(json);
                                }
                            } catch (Exception e) {
                                e.printStackTrace();
                            }
                            return Mono.empty();
                        } else {
                            // REASONING和TOOL_RESULT是规划信息
                            // PlanNotebook 会自动管理规划信息，这里不需要额外处理
                            // 规划变化会通过 Hook 自动广播
                            return Mono.empty();
                        }
                    });
                
                // 合并初始响应和后续流
                return Flux.concat(responseFlux, continuationStream)
                    .doFinally(signal -> {
                        contentBuffers.remove(resumeContext.getSessionId());
                        pausedAgents.remove(resumeContext.getSessionId());
                    });
            });
    }
    
    /**
     * 从子Agent工具调用的结果中提取总结性内容
     * 子Agent工具调用的output是JSON字符串，包含REASONING和AGENT_RESULT事件
     * 只提取最终的AGENT_RESULT文本内容，过滤掉thinking过程
     */
    private String extractSubAgentSummary(String toolOutputText) {
        try {
            // 尝试解析JSON
            JsonNode jsonNode = objectMapper.readTree(toolOutputText);
            
            // 查找type为"AGENT_RESULT"的节点
            if (jsonNode.has("type") && "AGENT_RESULT".equals(jsonNode.get("type").asText())) {
                JsonNode messageNode = jsonNode.get("message");
                if (messageNode != null && messageNode.has("content")) {
                    JsonNode contentArray = messageNode.get("content");
                    if (contentArray.isArray()) {
                        StringBuilder summary = new StringBuilder();
                        for (JsonNode contentItem : contentArray) {
                            // 跳过thinking类型的内容
                            if (contentItem.has("type") && "thinking".equals(contentItem.get("type").asText())) {
                                continue;
                            }
                            // 提取text类型的内容
                            if (contentItem.has("type") && "text".equals(contentItem.get("type").asText())) {
                                if (contentItem.has("text")) {
                                    String text = contentItem.get("text").asText();
                                    if (text != null && !text.trim().isEmpty()) {
                                        summary.append(text);
                                    }
                                }
                            }
                        }
                        return summary.toString();
                    }
                }
            }
            
            // 如果不是JSON格式，或者没有找到AGENT_RESULT，尝试提取session_id后的文本
            // 这是SubAgentTool返回的最终结果格式：session_id: xxx\n\n最终文本内容
            int sessionIdIndex = toolOutputText.indexOf("session_id:");
            if (sessionIdIndex >= 0) {
                int newlineIndex = toolOutputText.indexOf("\n\n", sessionIdIndex);
                if (newlineIndex >= 0) {
                    return toolOutputText.substring(newlineIndex + 2).trim();
                }
            }
            
            // 如果都没有找到，返回空字符串（不显示）
            return "";
        } catch (Exception e) {
            // 解析失败，尝试提取session_id后的文本
            int sessionIdIndex = toolOutputText.indexOf("session_id:");
            if (sessionIdIndex >= 0) {
                int newlineIndex = toolOutputText.indexOf("\n\n", sessionIdIndex);
                if (newlineIndex >= 0) {
                    return toolOutputText.substring(newlineIndex + 2).trim();
                }
            }
            // 如果解析失败且没有session_id格式，返回空（不显示thinking过程）
            return "";
        }
    }
    
    /**
     * 过滤工具调用结果的总结性内容
     * 对于非子Agent工具调用，只显示最终结果，不显示中间过程
     */
    private String filterToolResultSummary(String toolOutputText) {
        // 如果输出包含JSON格式的子Agent事件，尝试提取总结
        if (toolOutputText.contains("\"type\":\"AGENT_RESULT\"") || 
            toolOutputText.contains("\"type\":\"REASONING\"")) {
            return extractSubAgentSummary(toolOutputText);
        }
        
        // 对于其他工具调用，如果输出很长，只显示最后一部分（假设是总结）
        // 或者如果包含明显的总结标记，提取总结部分
        if (toolOutputText.length() > 500) {
            // 尝试查找总结性标记
            String[] summaryMarkers = {"总结", "结果", "完成", "成功", "失败"};
            for (String marker : summaryMarkers) {
                int index = toolOutputText.lastIndexOf(marker);
                if (index >= 0 && index < toolOutputText.length() - 100) {
                    // 返回标记后的内容
                    return toolOutputText.substring(index).trim();
                }
            }
            // 如果没有找到标记，返回最后200个字符（假设是总结）
            return toolOutputText.substring(Math.max(0, toolOutputText.length() - 200)).trim();
        }
        
        // 如果输出较短，直接返回
        return toolOutputText;
    }
}
