package io.agentscope.yourmythos.config;

import io.agentscope.core.tool.mcp.McpClientBuilder;
import io.agentscope.core.tool.mcp.McpClientWrapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import reactor.core.publisher.Mono;

import java.util.HashMap;
import java.util.Map;

/**
 * 数据库MCP配置
 * 配置MySQL MCP服务器，使Agent能够通过MCP协议灵活查询数据库
 */
@Configuration
public class DatabaseMcpConfig {
    
    private static final Logger logger = LoggerFactory.getLogger(DatabaseMcpConfig.class);
    
    @Value("${spring.datasource.url:jdbc:mysql://localhost:3306/yourmythos}")
    private String datasourceUrl;
    
    @Value("${spring.datasource.username:root}")
    private String datasourceUsername;
    
    @Value("${spring.datasource.password:123456}")
    private String datasourcePassword;
    
    /**
     * 创建MySQL MCP客户端
     * 使用 @f4ww4z/mcp-mysql-server 或 @matpb/mysql-mcp-server
     * 
     * 注意：需要先安装MCP服务器：
     * npm install -g @f4ww4z/mcp-mysql-server
     * 或
     * npm install -g @matpb/mysql-mcp-server
     */
    @Bean(name = "databaseMcpClient")
    public Mono<McpClientWrapper> createDatabaseMcpClient() {
        return Mono.fromCallable(() -> {
            try {
                // 从JDBC URL中提取数据库连接信息
                String host = extractHostFromUrl(datasourceUrl);
                String port = extractPortFromUrl(datasourceUrl);
                String database = extractDatabaseFromUrl(datasourceUrl);
                
                // 设置环境变量供MCP服务器使用
                Map<String, String> env = new HashMap<>();
                env.put("MYSQL_HOST", host);
                env.put("MYSQL_PORT", port != null ? port : "3306");
                env.put("MYSQL_USER", datasourceUsername);
                env.put("MYSQL_PASSWORD", datasourcePassword);
                env.put("MYSQL_DATABASE", database);
                
                logger.info("Creating MySQL MCP client: host={}, port={}, database={}", 
                    host, port != null ? port : "3306", database);
                
                // 使用 @f4ww4z/mcp-mysql-server (推荐，功能完整)
                // 如果使用 @matpb/mysql-mcp-server (只读，更安全)，替换包名即可
                McpClientWrapper client = McpClientBuilder.create("mysql-database")
                    .stdioTransport("npx", 
                        java.util.Arrays.asList("-y", "@f4ww4z/mcp-mysql-server"), 
                        env)
                    .buildAsync()
                    .block();
                
                if (client == null) {
                    logger.error("Failed to create MCP client: buildAsync returned null");
                    return null;
                }
                
                // 初始化客户端
                try {
                    client.initialize().block();
                    logger.info("MySQL MCP client initialized successfully");
                    return client;
                } catch (Exception initException) {
                    logger.error("Failed to initialize MCP client", initException);
                    // 尝试关闭客户端
                    try {
                        client.close();
                    } catch (Exception closeException) {
                        logger.warn("Failed to close MCP client after initialization failure", closeException);
                    }
                    return null;
                }
                
            } catch (Exception e) {
                logger.error("Failed to create MySQL MCP client", e);
                logger.warn("MySQL MCP client creation failed. " +
                    "Make sure to install: npm install -g @f4ww4z/mcp-mysql-server");
                logger.warn("Database MCP features will be unavailable. " +
                    "Agents will continue to work but without database MCP tools.");
                // 返回null，让调用方处理
                return null;
            }
        });
    }
    
    /**
     * 从JDBC URL提取主机名
     */
    private String extractHostFromUrl(String url) {
        // jdbc:mysql://localhost:3306/yourmythos?...
        if (url == null || !url.startsWith("jdbc:mysql://")) {
            return "localhost";
        }
        
        String withoutPrefix = url.substring("jdbc:mysql://".length());
        int colonIndex = withoutPrefix.indexOf(':');
        int slashIndex = withoutPrefix.indexOf('/');
        
        if (colonIndex > 0 && (slashIndex < 0 || colonIndex < slashIndex)) {
            return withoutPrefix.substring(0, colonIndex);
        } else if (slashIndex > 0) {
            return withoutPrefix.substring(0, slashIndex);
        }
        
        return "localhost";
    }
    
    /**
     * 从JDBC URL提取端口
     */
    private String extractPortFromUrl(String url) {
        if (url == null || !url.startsWith("jdbc:mysql://")) {
            return "3306";
        }
        
        String withoutPrefix = url.substring("jdbc:mysql://".length());
        int colonIndex = withoutPrefix.indexOf(':');
        int slashIndex = withoutPrefix.indexOf('/');
        
        if (colonIndex > 0 && slashIndex > colonIndex) {
            return withoutPrefix.substring(colonIndex + 1, slashIndex);
        }
        
        return "3306";
    }
    
    /**
     * 从JDBC URL提取数据库名
     */
    private String extractDatabaseFromUrl(String url) {
        if (url == null || !url.startsWith("jdbc:mysql://")) {
            return "yourmythos";
        }
        
        String withoutPrefix = url.substring("jdbc:mysql://".length());
        int slashIndex = withoutPrefix.indexOf('/');
        
        if (slashIndex < 0) {
            return "yourmythos";
        }
        
        String afterSlash = withoutPrefix.substring(slashIndex + 1);
        int questionIndex = afterSlash.indexOf('?');
        
        if (questionIndex > 0) {
            return afterSlash.substring(0, questionIndex);
        }
        
        return afterSlash.isEmpty() ? "yourmythos" : afterSlash;
    }
}
