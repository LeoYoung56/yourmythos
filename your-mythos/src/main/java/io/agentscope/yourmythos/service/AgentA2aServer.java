package io.agentscope.yourmythos.service;

import com.sun.net.httpserver.HttpServer;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.agentscope.core.ReActAgent;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.MsgRole;
import io.agentscope.core.message.TextBlock;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.Executors;

/**
 * Agent A2A服务器服务
 * 为每个Agent提供A2A协议兼容的HTTP服务端点
 */
public class AgentA2aServer {
    
    private final String agentName;
    private final String agentType;
    private final int port;
    private final ReActAgent agent;
    private HttpServer httpServer;
    private volatile boolean running = false;
    
    private final ObjectMapper objectMapper = new ObjectMapper();
    
    public AgentA2aServer(String agentName, String agentType, int port, ReActAgent agent) {
        this.agentName = agentName;
        this.agentType = agentType;
        this.port = port;
        this.agent = agent;
    }
    
    /**
     * 启动服务器
     */
    public void start() {
        if (running) {
            return;
        }
        
        try {
            httpServer = HttpServer.create(new InetSocketAddress(port), 0);
            
            // 注册路由
            registerRoutes();
            
            // 设置线程池
            httpServer.setExecutor(Executors.newFixedThreadPool(10));
            
            // 启动服务器
            httpServer.start();
            running = true;
            
            System.out.println("Agent A2A server started: " + agentName + " (type: " + agentType + ", port: " + port + ")");
        } catch (IOException e) {
            throw new RuntimeException("Failed to start Agent A2A server", e);
        }
    }
    
    /**
     * 停止服务器
     */
    public void stop() {
        if (!running) {
            return;
        }
        
        if (httpServer != null) {
            httpServer.stop(0);
            running = false;
            System.out.println("Agent A2A server stopped: " + agentName);
        }
    }
    
    /**
     * 注册路由
     */
    private void registerRoutes() {
        // 健康检查
        httpServer.createContext("/health", exchange -> {
            String response = "OK";
            exchange.getResponseHeaders().set("Content-Type", "text/plain");
            exchange.sendResponseHeaders(200, response.length());
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(response.getBytes(StandardCharsets.UTF_8));
            }
        });
        
        // Agent信息（A2A协议兼容）
        httpServer.createContext("/.well-known/agent-card.json", exchange -> {
            try {
                Map<String, Object> agentCard = new HashMap<>();
                agentCard.put("name", agentName);
                agentCard.put("type", agentType);
                agentCard.put("version", "1.0.0");
                agentCard.put("description", "Agent: " + agentName);
                
                // A2A协议端点
                Map<String, String> endpoints = new HashMap<>();
                endpoints.put("call", "http://localhost:" + port + "/a2a/call");
                agentCard.put("endpoints", endpoints);
                
                String jsonResponse = objectMapper.writeValueAsString(agentCard);
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, jsonResponse.length());
                try (OutputStream os = exchange.getResponseBody()) {
                    os.write(jsonResponse.getBytes(StandardCharsets.UTF_8));
                }
            } catch (Exception e) {
                String errorResponse = "{\"error\":\"" + e.getMessage() + "\"}";
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(500, errorResponse.length());
                try (OutputStream os = exchange.getResponseBody()) {
                    os.write(errorResponse.getBytes(StandardCharsets.UTF_8));
                }
            }
        });
        
        // A2A调用端点
        httpServer.createContext("/a2a/call", exchange -> {
            if (!"POST".equals(exchange.getRequestMethod())) {
                exchange.sendResponseHeaders(405, 0);
                exchange.close();
                return;
            }
            
            try {
                // 读取请求体
                String requestBody = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
                @SuppressWarnings("unchecked")
                Map<String, Object> request = objectMapper.readValue(requestBody, Map.class);
                
                // 构建消息
                String content = (String) request.getOrDefault("content", "");
                Msg userMsg = Msg.builder()
                    .role(MsgRole.USER)
                    .content(TextBlock.builder().text(content).build())
                    .build();
                
                // 调用Agent
                Msg response = agent.call(userMsg).block();
                
                // 构建响应
                Map<String, Object> responseMap = new HashMap<>();
                responseMap.put("agentName", agentName);
                responseMap.put("content", response != null ? response.getContent() : "");
                
                String jsonResponse = objectMapper.writeValueAsString(responseMap);
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, jsonResponse.length());
                try (OutputStream os = exchange.getResponseBody()) {
                    os.write(jsonResponse.getBytes(StandardCharsets.UTF_8));
                }
            } catch (Exception e) {
                String errorResponse = "{\"error\":\"" + e.getMessage() + "\"}";
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(500, errorResponse.length());
                try (OutputStream os = exchange.getResponseBody()) {
                    os.write(errorResponse.getBytes(StandardCharsets.UTF_8));
                }
            }
        });
    }
    
    public int getPort() {
        return port;
    }
    
    public boolean isRunning() {
        return running;
    }
}
