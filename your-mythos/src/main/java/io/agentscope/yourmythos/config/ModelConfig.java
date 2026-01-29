package io.agentscope.yourmythos.config;

import io.agentscope.core.formatter.dashscope.DashScopeChatFormatter;
import io.agentscope.core.formatter.openai.OpenAIChatFormatter;
import io.agentscope.core.model.DashScopeChatModel;
import io.agentscope.core.model.Model;
import io.agentscope.core.model.OpenAIChatModel;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;

/**
 * 模型配置
 * 统一管理所有Agent使用的模型，支持灵活切换模型提供商
 * 
 * 使用方式：
 * 1. 在application.yml中配置模型提供商和每个Agent的模型：
 *    yourmythos:
 *      model:
 *        provider: openai  # 可选值: dashscope 或 openai
 *        default-model: gpt-4  # DashScope使用: qwen3-max-2026-01-23, OpenAI使用: gpt-4
 *        api-key: ${OPENAI_API_KEY:}  # 或 ${DASHSCOPE_API_KEY:}
 *        agent-models:
 *          CharacterAgent: gpt-4
 *          PlotAgent: gpt-3.5-turbo
 * 
 * 2. 在Agent中使用：
 *    @Autowired
 *    private ModelConfig.ModelFactory modelFactory;
 *    
 *    Model model = modelFactory.getModel("CharacterAgent", true, false);
 */
@Configuration
public class ModelConfig {
    
    @Value("${yourmythos.model.api-key:${DASHSCOPE_API_KEY:${OPENAI_API_KEY:}}}")
    private String defaultApiKey;
    
    /**
     * 模型工厂
     * 根据配置的提供商类型动态创建对应的模型实例
     * 相同配置的模型实例会被缓存和共享
     */
    @Component
    public static class ModelFactory {
        
        private final String defaultApiKey;
        private final ModelProperties modelProperties;
        
        // 缓存已创建的模型实例（相同配置共享）
        private final Map<String, Model> modelCache = new HashMap<>();
        
        public ModelFactory(
                @Value("${yourmythos.model.api-key:${DASHSCOPE_API_KEY:${OPENAI_API_KEY:}}}") String defaultApiKey,
                ModelProperties modelProperties) {
            this.defaultApiKey = defaultApiKey;
            this.modelProperties = modelProperties;
        }
        
        /**
         * 为指定Agent类型创建或获取模型实例
         * 
         * @param agentType Agent类型（如 "CharacterAgent", "PlotAgent" 等）
         * @param stream 是否启用流式输出（默认true）
         * @param enableThinking 是否启用思考模式（仅DashScope支持，OpenAI忽略此参数）
         * @return 模型实例（相同配置会共享同一个实例）
         */
        public Model getModel(String agentType, boolean stream, boolean enableThinking) {
            // 获取该Agent类型的模型配置
            String modelName = modelProperties.getAgentModels().getOrDefault(agentType, 
                modelProperties.getDefaultModel());
            String provider = modelProperties.getProvider() != null ? 
                modelProperties.getProvider().toLowerCase() : "dashscope";
            
            // 优先使用 modelProperties.getApiKey()，否则使用注入的 defaultApiKey
            String apiKey = modelProperties.getApiKey() != null ? 
                modelProperties.getApiKey() : defaultApiKey;
            
            // 生成缓存key（相同配置共享实例）
            String cacheKey = String.format("%s:%s:%s:%s:%s", provider, apiKey, modelName, stream, enableThinking);
            
            return modelCache.computeIfAbsent(cacheKey, key -> {
                if ("openai".equals(provider)) {
                    // 创建OpenAI模型（支持OpenAI兼容的API）
                    OpenAIChatModel.Builder builder = OpenAIChatModel.builder()
                        .apiKey(apiKey)
                        .modelName(modelName)
                        .stream(stream)
                        .formatter(new OpenAIChatFormatter());
                    
                    // 支持自定义baseUrl（用于OpenAI兼容的API服务）
                    if (modelProperties.getBaseUrl() != null) {
                        builder.baseUrl(modelProperties.getBaseUrl());
                    }
                    
                    // 支持自定义endpointPath（用于不同路径的兼容API）
                    if (modelProperties.getEndpointPath() != null) {
                        builder.endpointPath(modelProperties.getEndpointPath());
                    }
                    
                    return builder.build();
                } else {
                    // 创建DashScope模型（默认）
                    return DashScopeChatModel.builder()
                        .apiKey(apiKey)
                        .modelName(modelName)
                        .stream(stream)
                        .enableThinking(enableThinking)
                        .formatter(new DashScopeChatFormatter())
                        .build();
                }
            });
        }
        
        /**
         * 获取默认模型（使用默认配置）
         */
        public Model getDefaultModel() {
            return getModel("default", true, false);
        }
        
        /**
         * 清除模型缓存（用于运行时切换模型）
         */
        public void clearCache() {
            modelCache.clear();
        }

        /**
         * 获取默认配置的 API Key
         */
        public String getDefaultApiKey() {
            return modelProperties.getApiKey() != null ? 
                modelProperties.getApiKey() : defaultApiKey;
        }
    }
    
    /**
     * 模型配置属性
     */
    @Component
    @ConfigurationProperties(prefix = "yourmythos.model")
    public static class ModelProperties {
        /**
         * 模型提供商类型：dashscope 或 openai
         * 默认: dashscope
         */
        private String provider = "dashscope";
        
        /**
         * 默认模型名称（当Agent没有单独配置时使用）
         * DashScope默认: qwen3-max-2026-01-23
         * OpenAI默认: gpt-4
         */
        private String defaultModel;
        
        /**
         * API Key（可选，如果不设置则使用对应提供商的默认api-key）
         */
        private String apiKey;
        
        /**
         * 自定义Base URL（仅OpenAI提供商使用）
         * 用于支持OpenAI兼容的API服务，如：
         * - 代理服务: https://api.openai-proxy.com
         * - 本地服务: http://localhost:8000
         * - 其他兼容服务: https://your-compatible-api.com
         * 如果不设置，默认使用 https://api.openai.com
         */
        private String baseUrl;
        
        /**
         * 自定义Endpoint Path（仅OpenAI提供商使用）
         * 用于支持不同路径的兼容API，如：
         * - 标准路径: /v1/chat/completions（默认）
         * - 自定义路径: /api/v1/llm/chat
         * - 其他路径: /v4/chat/completions
         */
        private String endpointPath;
        
        /**
         * 每个Agent的模型配置
         * key: Agent类型（如 "CharacterAgent", "PlotAgent"）
         * value: 模型名称
         *   - DashScope: qwen-plus, qwen-flash, qwen-turbo, qwen3-max-2026-01-23 等
         *   - OpenAI: gpt-4, gpt-3.5-turbo, gpt-4-turbo 等
         * 
         * 示例配置：
         * agent-models:
         *   CharacterAgent: gpt-4
         *   PlotAgent: gpt-3.5-turbo
         */
        private Map<String, String> agentModels = new HashMap<>();
        
        public String getProvider() {
            return provider;
        }
        
        public void setProvider(String provider) {
            this.provider = provider;
        }
        
        public String getDefaultModel() {
            return defaultModel;
        }
        
        public void setDefaultModel(String defaultModel) {
            this.defaultModel = defaultModel;
        }
        
        public String getApiKey() {
            return apiKey;
        }
        
        public void setApiKey(String apiKey) {
            this.apiKey = apiKey;
        }
        
        public Map<String, String> getAgentModels() {
            return agentModels;
        }
        
        public void setAgentModels(Map<String, String> agentModels) {
            this.agentModels = agentModels;
        }
        
        public String getBaseUrl() {
            return baseUrl;
        }
        
        public void setBaseUrl(String baseUrl) {
            this.baseUrl = baseUrl;
        }
        
        public String getEndpointPath() {
            return endpointPath;
        }
        
        public void setEndpointPath(String endpointPath) {
            this.endpointPath = endpointPath;
        }
    }
}
