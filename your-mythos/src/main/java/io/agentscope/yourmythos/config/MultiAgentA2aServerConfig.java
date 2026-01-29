package io.agentscope.yourmythos.config;

/**
 * A2A服务器配置
 * 
 * 注意：AgentScope的A2A Spring Boot Starter默认支持暴露一个agent。
 * 对于多agent场景，有两种方案：
 * 
 * 方案1：使用Agent as Tool（当前实现）
 * - HostAgent通过SubAgentTool调用其他agent
 * - 简单直接，适合单应用场景
 * 
 * 方案2：使用A2A协议（未来扩展）
 * - 每个agent作为独立的A2A服务运行在不同端口
 * - 或使用Nacos进行服务发现
 * - HostAgent通过A2aAgent调用远程agent
 * 
 * 当前使用方案1，A2A配置在application.yml中已配置，
 * 可以通过Nacos启用服务发现功能。
 */
public class MultiAgentA2aServerConfig {
    // A2A服务器配置已通过application.yml完成
    // 如需自定义，可以在这里添加Bean配置
}
