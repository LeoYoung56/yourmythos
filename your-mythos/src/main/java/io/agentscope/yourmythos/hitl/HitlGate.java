package io.agentscope.yourmythos.hitl;

import io.agentscope.yourmythos.model.PlotChoice;
import io.agentscope.yourmythos.service.PlotChoiceService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * HITLGate - HITL统一管理组件
 * 
 * 职责：
 * 1. 汇总所有Agent的HITL请求
 * 2. 做「去重/降频/合并」
 * 3. 决定是否真的打断人类
 * 
 * 设计原则：
 * - 避免用户被频繁打断
 * - 避免无脑点"默认推荐"
 * - 确保关键决策点不被遗漏
 */
@Component
public class HitlGate {
    
    @Autowired
    private PlotChoiceService choiceService;
    
    // 存储每个小说的HITL请求队列
    private final ConcurrentMap<String, Queue<HitlRequest>> requestQueues = new ConcurrentHashMap<>();
    
    // 存储每个小说的最近HITL时间（用于降频）
    private final ConcurrentMap<String, LocalDateTime> lastHitlTime = new ConcurrentHashMap<>();
    
    // 最小HITL间隔（秒），避免频繁打断
    private static final long MIN_HITL_INTERVAL_SECONDS = 30;
    
    /**
     * HITL请求
     */
    public static class HitlRequest {
        private final String sourceAgent;      // 来源Agent
        private final HitlLevel level;         // HITL级别
        private final String reason;          // 触发原因
        private final Map<String, Object> context; // 上下文信息
        private final LocalDateTime timestamp; // 请求时间
        
        public HitlRequest(String sourceAgent, HitlLevel level, String reason, Map<String, Object> context) {
            this.sourceAgent = sourceAgent;
            this.level = level;
            this.reason = reason;
            this.context = context != null ? new HashMap<>(context) : new HashMap<>();
            this.timestamp = LocalDateTime.now();
        }
        
        public String getSourceAgent() { return sourceAgent; }
        public HitlLevel getLevel() { return level; }
        public String getReason() { return reason; }
        public Map<String, Object> getContext() { return context; }
        public LocalDateTime getTimestamp() { return timestamp; }
    }
    
    /**
     * HITL级别
     */
    public enum HitlLevel {
        STRONG,   // 必须HITL：不可逆点、母题分叉、命运曲线转折
        MEDIUM,   // 应该HITL：章级方向选择
        WEAK      // 可选HITL：可交给Agent（默认推荐）
    }
    
    /**
     * 提交HITL请求
     * 
     * @param novelId 小说ID
     * @param request HITL请求
     * @return 是否应该立即触发HITL
     */
    public boolean submitRequest(String novelId, HitlRequest request) {
        // 检查是否有待处理的选择
        if (choiceService.getPendingChoice(novelId).isPresent()) {
            // 已有待处理选择，加入队列但不立即触发
            enqueueRequest(novelId, request);
            return false;
        }
        
        // STRONG级别：立即触发
        if (request.getLevel() == HitlLevel.STRONG) {
            return shouldTriggerImmediately(novelId, request);
        }
        
        // MEDIUM级别：检查降频
        if (request.getLevel() == HitlLevel.MEDIUM) {
            if (shouldThrottle(novelId)) {
                // 降频：加入队列，稍后处理
                enqueueRequest(novelId, request);
                return false;
            }
            return shouldTriggerImmediately(novelId, request);
        }
        
        // WEAK级别：加入队列，不立即触发
        enqueueRequest(novelId, request);
        return false;
    }
    
    /**
     * 检查是否应该立即触发HITL
     */
    private boolean shouldTriggerImmediately(String novelId, HitlRequest request) {
        // 检查降频
        if (shouldThrottle(novelId)) {
            // 如果STRONG级别被降频，提升优先级
            if (request.getLevel() == HitlLevel.STRONG) {
                // STRONG级别即使降频也要触发，但记录警告
                updateLastHitlTime(novelId);
                return true;
            }
            // MEDIUM级别被降频，加入队列
            enqueueRequest(novelId, request);
            return false;
        }
        
        // 更新最后HITL时间
        updateLastHitlTime(novelId);
        return true;
    }
    
    /**
     * 检查是否应该降频（避免频繁打断）
     */
    private boolean shouldThrottle(String novelId) {
        LocalDateTime lastTime = lastHitlTime.get(novelId);
        if (lastTime == null) {
            return false; // 第一次，不降频
        }
        
        long secondsSinceLastHitl = java.time.Duration.between(lastTime, LocalDateTime.now()).getSeconds();
        return secondsSinceLastHitl < MIN_HITL_INTERVAL_SECONDS;
    }
    
    /**
     * 将请求加入队列
     */
    private void enqueueRequest(String novelId, HitlRequest request) {
        Queue<HitlRequest> queue = requestQueues.computeIfAbsent(novelId, k -> new LinkedList<>());
        queue.offer(request);
        
        // 限制队列大小，避免内存泄漏
        if (queue.size() > 10) {
            queue.poll(); // 移除最旧的请求
        }
    }
    
    /**
     * 更新最后HITL时间
     */
    private void updateLastHitlTime(String novelId) {
        lastHitlTime.put(novelId, LocalDateTime.now());
    }
    
    /**
     * 获取待处理的请求队列
     */
    public Queue<HitlRequest> getPendingRequests(String novelId) {
        return requestQueues.getOrDefault(novelId, new LinkedList<>());
    }
    
    /**
     * 清空请求队列（用户做出选择后调用）
     */
    public void clearRequests(String novelId) {
        requestQueues.remove(novelId);
        // 保留lastHitlTime，用于降频
    }
    
    /**
     * 合并相同类型的请求（去重）
     * 
     * @param novelId 小说ID
     * @return 合并后的请求列表
     */
    public List<HitlRequest> mergeRequests(String novelId) {
        Queue<HitlRequest> queue = getPendingRequests(novelId);
        if (queue.isEmpty()) {
            return Collections.emptyList();
        }
        
        // 按级别分组
        Map<HitlLevel, List<HitlRequest>> grouped = new HashMap<>();
        for (HitlRequest request : queue) {
            grouped.computeIfAbsent(request.getLevel(), k -> new ArrayList<>()).add(request);
        }
        
        // 合并：每个级别只保留最新的请求
        List<HitlRequest> merged = new ArrayList<>();
        for (HitlLevel level : Arrays.asList(HitlLevel.STRONG, HitlLevel.MEDIUM, HitlLevel.WEAK)) {
            List<HitlRequest> requests = grouped.get(level);
            if (requests != null && !requests.isEmpty()) {
                // 保留最新的请求
                requests.sort((a, b) -> b.getTimestamp().compareTo(a.getTimestamp()));
                merged.add(requests.get(0));
            }
        }
        
        return merged;
    }
    
    /**
     * 检查是否有STRONG级别的请求
     */
    public boolean hasStrongRequest(String novelId) {
        Queue<HitlRequest> queue = getPendingRequests(novelId);
        return queue.stream().anyMatch(r -> r.getLevel() == HitlLevel.STRONG);
    }
}
