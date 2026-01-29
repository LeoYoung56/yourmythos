package io.agentscope.yourmythos.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * HITL（Human-in-the-Loop）配置
 * 控制随机HITL触发的频率和类型
 */
@Component
@ConfigurationProperties(prefix = "yourmythos.hitl")
public class HitlConfig {
    
    /**
     * 是否启用HITL
     */
    private boolean enabled = true;
    
    /**
     * 至少生成多少字时引入一次HITL（默认5000字）
     */
    private int minWordsBeforeHitl = 5000;
    
    /**
     * HITL触发概率（0.0-1.0，默认0.3，即30%概率）
     */
    private double triggerProbability = 0.3;
    
    /**
     * 是否在生成新章节时强制触发HITL
     */
    private boolean forceOnNewChapter = false;
    
    /**
     * 是否在加入新角色时强制触发HITL
     */
    private boolean forceOnNewCharacter = true;
    
    /**
     * 是否在重大剧情转折时强制触发HITL
     */
    private boolean forceOnMajorPlotTurn = true;
    
    public boolean isEnabled() {
        return enabled;
    }
    
    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }
    
    public int getMinWordsBeforeHitl() {
        return minWordsBeforeHitl;
    }
    
    public void setMinWordsBeforeHitl(int minWordsBeforeHitl) {
        this.minWordsBeforeHitl = minWordsBeforeHitl;
    }
    
    public double getTriggerProbability() {
        return triggerProbability;
    }
    
    public void setTriggerProbability(double triggerProbability) {
        if (triggerProbability < 0.0 || triggerProbability > 1.0) {
            throw new IllegalArgumentException("Trigger probability must be between 0.0 and 1.0");
        }
        this.triggerProbability = triggerProbability;
    }
    
    public boolean isForceOnNewChapter() {
        return forceOnNewChapter;
    }
    
    public void setForceOnNewChapter(boolean forceOnNewChapter) {
        this.forceOnNewChapter = forceOnNewChapter;
    }
    
    public boolean isForceOnNewCharacter() {
        return forceOnNewCharacter;
    }
    
    public void setForceOnNewCharacter(boolean forceOnNewCharacter) {
        this.forceOnNewCharacter = forceOnNewCharacter;
    }
    
    public boolean isForceOnMajorPlotTurn() {
        return forceOnMajorPlotTurn;
    }
    
    public void setForceOnMajorPlotTurn(boolean forceOnMajorPlotTurn) {
        this.forceOnMajorPlotTurn = forceOnMajorPlotTurn;
    }
}
