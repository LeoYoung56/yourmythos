package io.agentscope.yourmythos.web.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Web configuration for serving static frontend files.
 * Spring Boot automatically handles static resources from classpath:/static/.
 * This configuration only adds view controllers for routing.
 * 
 * Note: ViewControllerHandlerMapping has higher priority than RequestMappingHandlerMapping
 * by default, so GET requests to "/" will be handled by the redirect here before
 * A2aJsonRpcController (which only handles POST) can intercept them.
 */
@Configuration
public class WebConfig implements WebMvcConfigurer {
    
    @Override
    public void addViewControllers(ViewControllerRegistry registry) {
        // 设置高优先级，确保在Controller之前处理
        registry.setOrder(Ordered.HIGHEST_PRECEDENCE);
        
        // 根路径重定向到首页（处理GET请求）
        // A2A的POST请求到"/"仍然会被A2aJsonRpcController处理
        registry.addRedirectViewController("/", "/index.html");
        
        // 动态路径重定向到查询参数形式（兼容旧链接）
        registry.addRedirectViewController("/novels/{novelId}/detail.html", 
            "/novels/detail.html?novelId={novelId}");
    }
}
