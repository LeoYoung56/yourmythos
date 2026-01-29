package io.agentscope.yourmythos.tool;

import io.agentscope.core.tool.Tool;
import io.agentscope.core.tool.ToolParam;
import io.agentscope.core.message.ToolResultBlock;
import io.agentscope.core.message.TextBlock;
import reactor.core.publisher.Mono;

import java.util.List;

/**
 * 用户确认工具
 * 当HostAgent需要用户确认某个决策时，调用此工具
 * Hook会监听此工具的调用，自动创建HITL选择并暂停Agent
 */
public class UserConfirmationTool {
    
    private final String novelId;
    
    public UserConfirmationTool(String novelId) {
        this.novelId = novelId;
    }
    
    @Tool(name = "request_user_confirmation", 
          description = "请求用户确认。当你需要用户做出选择或确认某个决策时，调用此工具。工具参数包括：prompt（询问用户的问题，需要清晰说明背景和需要确认的内容）、options（选项列表，至少包含两个选项）。调用此工具后，系统会自动暂停并等待用户在前端做出选择。")
    public Mono<ToolResultBlock> requestUserConfirmation(
            @ToolParam(name = "prompt", description = "询问用户的问题，需要清晰说明背景和需要确认的内容", required = true) String prompt,
            @ToolParam(name = "options", description = "选项列表，至少包含两个选项。例如：[\"是\", \"否\"] 或 [\"确认执行\", \"取消执行\", \"修改计划\"]", required = true) List<String> options) {
        
        // 打印日志
        System.out.println("[UserConfirmationTool] Requesting user confirmation:");
        System.out.println("  NovelId: " + novelId);
        System.out.println("  Prompt: " + prompt);
        System.out.println("  Options: " + options);
        
        // 返回简单的确认消息
        // Hook会监听此工具调用，创建PlotChoice并触发HITL
        return Mono.just(ToolResultBlock.of(
            "request_user_confirmation",
            "request_user_confirmation",
            TextBlock.builder()
                .text("用户确认请求已提交，等待用户选择...")
                .build()
        ));
    }
}
