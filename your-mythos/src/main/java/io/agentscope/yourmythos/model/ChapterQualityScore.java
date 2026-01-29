package io.agentscope.yourmythos.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * 章节质量评分
 * 基于八要素评分系统
 */
@Entity
@Table(name = "chapter_quality_scores")
public class ChapterQualityScore {
    
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private String id;
    
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "chapter_id", nullable = false, foreignKey = @ForeignKey(ConstraintMode.NO_CONSTRAINT))
    private Chapter chapter;
    
    // 八要素评分（每个0-2分）
    @Column(name = "theme_score")
    private Integer themeScore; // 母题：是否呼应核心问题 (0-2)
    
    @Column(name = "desire_score")
    private Integer desireScore; // 动机：主角欲望是否清晰 (0-2)
    
    @Column(name = "conflict_score")
    private Integer conflictScore; // 冲突：是否存在真实阻碍 (0-2)
    
    @Column(name = "causality_score")
    private Integer causalityScore; // 因果：是否由前因导致 (0-2)
    
    @Column(name = "arc_score")
    private Integer arcScore; // 弧线：角色是否发生变化 (0-2)
    
    @Column(name = "pacing_score")
    private Integer pacingScore; // 节奏：情绪是否有起伏 (0-2)
    
    @Column(name = "world_score")
    private Integer worldScore; // 世界：是否触发规则 (0-2)
    
    @Column(name = "resonance_score")
    private Integer resonanceScore; // 余波：是否留下思考 (0-2)
    
    @Column(name = "total_score")
    private Integer totalScore; // 总分 (0-16)
    
    @Column(name = "quality_level")
    private String qualityLevel; // 质量等级：文本生成/合格小说/好小说/稀有
    
    @Column(name = "feedback", columnDefinition = "TEXT")
    private String feedback; // 评分反馈和改进建议
    
    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt = LocalDateTime.now();
    
    @Column(nullable = false)
    private LocalDateTime updatedAt = LocalDateTime.now();
    
    @PreUpdate
    public void preUpdate() {
        updatedAt = LocalDateTime.now();
    }
    
    // Getters and Setters
    public String getId() {
        return id;
    }
    
    public void setId(String id) {
        this.id = id;
    }
    
    public Chapter getChapter() {
        return chapter;
    }
    
    public void setChapter(Chapter chapter) {
        this.chapter = chapter;
    }
    
    public Integer getThemeScore() {
        return themeScore;
    }
    
    public void setThemeScore(Integer themeScore) {
        this.themeScore = themeScore;
    }
    
    public Integer getDesireScore() {
        return desireScore;
    }
    
    public void setDesireScore(Integer desireScore) {
        this.desireScore = desireScore;
    }
    
    public Integer getConflictScore() {
        return conflictScore;
    }
    
    public void setConflictScore(Integer conflictScore) {
        this.conflictScore = conflictScore;
    }
    
    public Integer getCausalityScore() {
        return causalityScore;
    }
    
    public void setCausalityScore(Integer causalityScore) {
        this.causalityScore = causalityScore;
    }
    
    public Integer getArcScore() {
        return arcScore;
    }
    
    public void setArcScore(Integer arcScore) {
        this.arcScore = arcScore;
    }
    
    public Integer getPacingScore() {
        return pacingScore;
    }
    
    public void setPacingScore(Integer pacingScore) {
        this.pacingScore = pacingScore;
    }
    
    public Integer getWorldScore() {
        return worldScore;
    }
    
    public void setWorldScore(Integer worldScore) {
        this.worldScore = worldScore;
    }
    
    public Integer getResonanceScore() {
        return resonanceScore;
    }
    
    public void setResonanceScore(Integer resonanceScore) {
        this.resonanceScore = resonanceScore;
    }
    
    public Integer getTotalScore() {
        return totalScore;
    }
    
    public void setTotalScore(Integer totalScore) {
        this.totalScore = totalScore;
    }
    
    public String getQualityLevel() {
        return qualityLevel;
    }
    
    public void setQualityLevel(String qualityLevel) {
        this.qualityLevel = qualityLevel;
    }
    
    public String getFeedback() {
        return feedback;
    }
    
    public void setFeedback(String feedback) {
        this.feedback = feedback;
    }
    
    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
    
    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
    
    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }
    
    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }
}
