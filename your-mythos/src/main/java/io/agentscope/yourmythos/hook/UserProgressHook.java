package io.agentscope.yourmythos.hook;

import io.agentscope.core.hook.*;
import io.agentscope.yourmythos.service.CheckpointService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Scope;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

import java.util.HashMap;
import java.util.Map;

/**
 * 用户进度观察Hook
 * 将Agent的内部动作转化为用户可理解的进度消息，并通过WebSocket发送给前端
 * 同时在关键节点触发状态持久化
 */
@Component
@Scope("prototype")
public class UserProgressHook implements Hook {

    @Autowired
    private CheckpointService checkpointService;

    private String novelId;

    public void setNovelId(String novelId) {
        this.novelId = novelId;
    }

    private static final Map<String, String> TOOL_MESSAGES = new HashMap<>();
    static {
        TOOL_MESSAGES.put("define_theme", "正在深度挖掘小说核心母题...");
        TOOL_MESSAGES.put("define_worldview", "正在构建宏大的世界观设定...");
        TOOL_MESSAGES.put("manage_character", "正在塑造鲜活的人物灵魂...");
        TOOL_MESSAGES.put("plan_main_plot", "正在规划扣人心弦的主线剧情...");
        TOOL_MESSAGES.put("generate_plot", "正在运笔书写精彩章节...");
        TOOL_MESSAGES.put("generate_side_plot", "正在丰富支线情节...");
        TOOL_MESSAGES.put("retrieve_knowledge", "正在检索相关文学知识...");
    }

    @Override
    public <T extends HookEvent> Mono<T> onEvent(T event) {
        if (novelId == null) return Mono.just(event);

        // 1. 处理工具调用开始（告知用户系统在干什么）
        if (event instanceof PreActingEvent e) {
            String toolName = e.getToolUse().getName();
            String userMsg = TOOL_MESSAGES.get(toolName);
            if (userMsg != null) {
                broadcastProgress(userMsg, "IN_PROGRESS", toolName);
            }
        }

        // 2. 处理工具调用完成（持久化检查点）
        if (event instanceof PostActingEvent e) {
            String toolName = e.getToolUse().getName();
            if (TOOL_MESSAGES.containsKey(toolName)) {
                // 只有核心工具完成后才持久化，避免频繁IO
                checkpointService.saveCheckpoint(novelId, (io.agentscope.core.ReActAgent) e.getAgent());
                // 告知用户步骤完成
                // broadcastProgress(TOOL_MESSAGES.get(toolName).replace("正在", "") + "已完成", "COMPLETED", toolName);
            }
        }

        // 3. 处理推理完成
        if (event instanceof PostReasoningEvent e) {
            // 当推理请求停止（触发HITL）时，进行持久化
            if (e.isStopRequested()) {
                checkpointService.saveCheckpoint(novelId, (io.agentscope.core.ReActAgent) e.getAgent());
                broadcastProgress("系统已就绪，等待您的决策...", "WAITING_FOR_USER", null);
            }
        }

        return Mono.just(event);
    }

    private void broadcastProgress(String message, String status, String step) {
        Map<String, Object> progress = new HashMap<>();
        progress.put("type", "USER_PROGRESS");
        progress.put("message", message);
        progress.put("status", status);
        progress.put("step", step);
        progress.put("novelId", novelId);
        // WebSocket 已下线：这里不再推送前端，仅保留 checkpoint 行为
    }

    @Override
    public int priority() {
        return 100; // 较高优先级，确保先发送进度
    }
}
