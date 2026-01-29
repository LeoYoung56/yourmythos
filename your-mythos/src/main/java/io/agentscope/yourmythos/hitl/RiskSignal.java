package io.agentscope.yourmythos.hitl;

import java.util.HashMap;
import java.util.Map;

/**
 * RiskSignal - 风险信号
 * 
 * PlotAgent只检测风险信号，不直接触发HITL
 * 真正的HITL决策由HostAgent/HITLGate决定
 */
public class RiskSignal {
    
    /**
     * 风险类型
     */
    public enum RiskType {
        IRREVERSIBLE_EVENT_DETECTED,    // 检测到不可逆事件（角色死亡、背叛等）
        THEME_DIVERGENCE_DETECTED,     // 检测到主题偏离
        CHARACTER_ARC_VIOLATION,        // 检测到角色弧线违反
        CAUSALITY_BREAK,                // 检测到因果链断裂
        POV_VIOLATION,                  // 检测到POV违规
        STRUCTURE_VIOLATION,            // 检测到结构违规
        CONSISTENCY_VIOLATION,          // 检测到一致性违反
        NEW_ENTITY_DETECTED             // 检测到新实体（角色、重要物品、地点等）引入
    }
    
    private final RiskType type;
    private final String description;
    private final String context;
    private final HitlGate.HitlLevel suggestedLevel; // 建议的HITL级别
    private final Map<String, Object> metadata;
    
    public RiskSignal(RiskType type, String description, String context, HitlGate.HitlLevel suggestedLevel) {
        this.type = type;
        this.description = description;
        this.context = context;
        this.suggestedLevel = suggestedLevel;
        this.metadata = new HashMap<>();
    }
    
    public RiskType getType() { return type; }
    public String getDescription() { return description; }
    public String getContext() { return context; }
    public HitlGate.HitlLevel getSuggestedLevel() { return suggestedLevel; }
    public Map<String, Object> getMetadata() { return metadata; }
    
    public RiskSignal addMetadata(String key, Object value) {
        this.metadata.put(key, value);
        return this;
    }
    
    @Override
    public String toString() {
        return String.format("RiskSignal{type=%s, level=%s, description='%s'}", 
            type, suggestedLevel, description);
    }
}
