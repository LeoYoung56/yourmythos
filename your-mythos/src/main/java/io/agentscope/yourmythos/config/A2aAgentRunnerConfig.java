package io.agentscope.yourmythos.config;

import io.agentscope.core.ReActAgent;
import io.agentscope.core.a2a.server.executor.runner.AgentRequestOptions;
import io.agentscope.core.a2a.server.executor.runner.AgentRunner;
import io.agentscope.core.a2a.server.executor.runner.BaseReActAgentRunner;
import io.agentscope.core.agent.Event;
import io.agentscope.core.message.Msg;
import io.agentscope.yourmythos.agent.HostAgent;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import reactor.core.publisher.Flux;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A2A AgentRunner 配置
 * 提供 AgentRunner bean 供 A2A Server 使用
 */
@Configuration
public class A2aAgentRunnerConfig {

    private static final Pattern NOVEL_ID_PATTERN = Pattern.compile("<novelId>(.+?)</novelId>");

    @Autowired
    private HostAgent hostAgent;

    @Bean
    public AgentRunner agentRunner() {
        return new HostAgentRunner(hostAgent);
    }

    /**
     * 基于 HostAgent 的 AgentRunner 实现
     * 从请求消息中提取 novelId，为每个 novelId 创建独立的 Agent 实例
     */
    private static class HostAgentRunner extends BaseReActAgentRunner {

        private final HostAgent hostAgent;
        private final Map<String, ReActAgent> agentCache;

        public HostAgentRunner(HostAgent hostAgent) {
            super();
            this.hostAgent = hostAgent;
            this.agentCache = new ConcurrentHashMap<>();
        }

        @Override
        protected ReActAgent buildReActAgent() {
            // 默认使用 "default" novelId
            return hostAgent.createHostAgent("default");
        }

        @Override
        public Flux<Event> stream(List<Msg> requestMessages, AgentRequestOptions options) {
            if (agentCache.containsKey(options.getTaskId())) {
                throw new IllegalStateException(
                        "Agent already exists for taskId: " + options.getTaskId());
            }

            // 从请求消息中提取 novelId，如果未指定则使用 "default"
            String novelId = parseNovelIdFromMessages(requestMessages);
            ReActAgent agent = hostAgent.createHostAgent(novelId);
            agentCache.put(options.getTaskId(), agent);

            return agent.stream(requestMessages)
                    .doFinally(signal -> agentCache.remove(options.getTaskId()));
        }

        /**
         * 从消息中解析 novelId
         * 支持格式：<novelId>novel-id</novelId>
         */
        private String parseNovelIdFromMessages(List<Msg> requestMessages) {
            for (Msg msg : requestMessages) {
                if (msg.getContent() == null) {
                    continue;
                }
                for (var block : msg.getContent()) {
                    if (block instanceof io.agentscope.core.message.TextBlock textBlock) {
                        String text = textBlock.getText();
                        if (text != null) {
                            Matcher matcher = NOVEL_ID_PATTERN.matcher(text);
                            if (matcher.find()) {
                                return matcher.group(1).trim();
                            }
                        }
                    }
                }
            }
            return "default";
        }
    }
}
