package io.agentscope.yourmythos.tool;

import io.agentscope.core.message.ContentBlock;
import io.agentscope.core.message.TextBlock;
import io.agentscope.core.message.ToolResultBlock;
import io.agentscope.core.tool.AgentTool;
import io.agentscope.core.tool.ToolCallParam;
import io.agentscope.core.tool.subagent.SubAgentConfig;
import io.agentscope.core.tool.subagent.SubAgentProvider;
import io.agentscope.core.tool.subagent.SubAgentTool;
import io.agentscope.yourmythos.service.QueryCacheService;
import reactor.core.publisher.Mono;

import java.util.Map;
import java.util.Optional;

/**
 * 带缓存的SubAgentTool包装器
 * 在调用SubAgent前检查缓存，调用后存储结果
 */
public class CachedSubAgentTool implements AgentTool {
    
    private final QueryCacheService cacheService;
    private final SubAgentTool delegate;
    private final String cacheKey; // "theme", "character", "knowledge"
    private final String novelId;
    
    /**
     * 创建带缓存的SubAgentTool
     * 
     * @param cacheService 缓存服务
     * @param agentProvider Agent提供者
     * @param config SubAgent配置
     * @param cacheKey 缓存键（"theme", "character", "knowledge"）
     * @param novelId 小说ID
     */
    public CachedSubAgentTool(
            QueryCacheService cacheService,
            SubAgentProvider<?> agentProvider,
            SubAgentConfig config,
            String cacheKey,
            String novelId) {
        this.cacheService = cacheService;
        this.delegate = new SubAgentTool(agentProvider, config);
        this.cacheKey = cacheKey;
        this.novelId = novelId;
    }
    
    @Override
    public String getName() {
        return delegate.getName();
    }
    
    @Override
    public String getDescription() {
        return delegate.getDescription();
    }
    
    @Override
    public Map<String, Object> getParameters() {
        return delegate.getParameters();
    }
    
    @Override
    public Mono<ToolResultBlock> callAsync(ToolCallParam param) {
        // 检查缓存
        QueryCacheService.QueryCache cache = cacheService.getOrCreateCache(novelId);
        
        // 根据cacheKey检查对应的缓存
        Optional<String> cachedResult = Optional.empty();
        switch (cacheKey) {
            case "theme":
                cachedResult = cache.getThemeResult();
                break;
            case "character":
                cachedResult = cache.getCharacterResult();
                break;
            case "knowledge":
                cachedResult = cache.getKnowledgeResult();
                break;
        }
        
        // 如果缓存存在，直接返回
        if (cachedResult.isPresent()) {
            return Mono.just(ToolResultBlock.builder()
                .output(TextBlock.builder().text(cachedResult.get()).build())
                .metadata(Map.of("cached", "true"))
                .build());
        }
        
        // 缓存不存在，调用实际的SubAgentTool
        return delegate.callAsync(param)
            .doOnNext(result -> {
                // 将结果存入缓存
                String resultText = extractTextFromToolResult(result);
                if (resultText != null && !resultText.isEmpty()) {
                    switch (cacheKey) {
                        case "theme":
                            cache.setThemeResult(resultText);
                            break;
                        case "character":
                            cache.setCharacterResult(resultText);
                            break;
                        case "knowledge":
                            cache.setKnowledgeResult(resultText);
                            break;
                    }
                }
            });
    }
    
    /**
     * 从ToolResultBlock中提取文本内容
     */
    private String extractTextFromToolResult(ToolResultBlock result) {
        if (result == null || result.getOutput() == null || result.getOutput().isEmpty()) {
            return "";
        }
        
        StringBuilder text = new StringBuilder();
        for (ContentBlock block : result.getOutput()) {
            if (block instanceof TextBlock textBlock) {
                text.append(textBlock.getText());
            }
        }
        return text.toString();
    }
}
