package io.agentscope.yourmythos.service;

import com.alibaba.nacos.api.naming.NamingFactory;
import com.alibaba.nacos.api.naming.NamingService;
import com.alibaba.nacos.api.naming.pojo.Instance;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.util.HashMap;
import java.util.Map;
import java.util.Properties;

/**
 * Nacos服务注册中心
 * 用于注册和发现虚拟替身Agent服务
 */
@Service
public class NacosServiceRegistry {
    
    @Value("${nacos.server-addr:127.0.0.1:8848}")
    private String serverAddr;
    
    @Value("${nacos.namespace:}")
    private String namespace;
    
    private NamingService namingService;
    
    @PostConstruct
    public void init() {
        try {
            Properties properties = new Properties();
            properties.put("serverAddr", serverAddr);
            if (namespace != null && !namespace.isEmpty()) {
                properties.put("namespace", namespace);
            }
            
            namingService = NamingFactory.createNamingService(properties);
            System.out.println("NacosServiceRegistry initialized: serverAddr=" + serverAddr);
        } catch (Exception e) {
            System.err.println("Failed to initialize NacosServiceRegistry: " + e.getMessage());
            // 如果Nacos不可用，可以继续运行（降级处理）
        }
    }
    
    /**
     * 注册服务
     */
    public void register(String serviceName, String ip, int port, Map<String, String> metadata) {
        if (namingService == null) {
            System.err.println("NacosServiceRegistry not initialized, skip registration: " + serviceName);
            return;
        }
        
        try {
            Instance instance = new Instance();
            instance.setIp(ip);
            instance.setPort(port);
            instance.setHealthy(true);
            instance.setEnabled(true);
            
            if (metadata != null) {
                instance.setMetadata(metadata);
            }
            
            namingService.registerInstance(serviceName, instance);
            System.out.println("Service registered: " + serviceName + " at " + ip + ":" + port);
        } catch (Exception e) {
            System.err.println("Failed to register service: " + serviceName + ", error: " + e.getMessage());
        }
    }
    
    /**
     * 注销服务
     */
    public void deregister(String serviceName, String ip, int port) {
        if (namingService == null) {
            return;
        }
        
        try {
            namingService.deregisterInstance(serviceName, ip, port);
            System.out.println("Service deregistered: " + serviceName + " at " + ip + ":" + port);
        } catch (Exception e) {
            System.err.println("Failed to deregister service: " + serviceName + ", error: " + e.getMessage());
        }
    }
    
    /**
     * 发现服务实例
     */
    public java.util.List<Instance> discover(String serviceName) {
        if (namingService == null) {
            return java.util.Collections.emptyList();
        }
        
        try {
            return namingService.getAllInstances(serviceName);
        } catch (Exception e) {
            System.err.println("Failed to discover service: " + serviceName + ", error: " + e.getMessage());
            return java.util.Collections.emptyList();
        }
    }
    
    /**
     * 选择一个健康的服务实例
     */
    public Instance selectOneHealthyInstance(String serviceName) {
        if (namingService == null) {
            return null;
        }
        
        try {
            return namingService.selectOneHealthyInstance(serviceName);
        } catch (Exception e) {
            System.err.println("Failed to select instance: " + serviceName + ", error: " + e.getMessage());
            return null;
        }
    }
    
    @PreDestroy
    public void destroy() {
        if (namingService != null) {
            try {
                // Nacos客户端会自动关闭，这里可以做一些清理工作
            } catch (Exception e) {
                System.err.println("Error during NacosServiceRegistry destruction: " + e.getMessage());
            }
        }
    }
}
