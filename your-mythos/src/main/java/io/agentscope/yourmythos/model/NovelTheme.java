package io.agentscope.yourmythos.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * 小说母题（Theme）
 * 定义小说的核心问题和意义
 */
@Entity
@Table(name = "novel_themes")
public class NovelTheme {
    
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private String id;
    
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "novel_id", nullable = false)
    private Novel novel;
    
    @Column(nullable = false, columnDefinition = "TEXT")
    private String theme; // 核心母题，例如："权力是否必然腐蚀善意"
    
    @Column(name = "core_question", nullable = false, columnDefinition = "TEXT")
    private String coreQuestion; // 反复回访的问题句，例如："当你拥有改变世界的能力，你还能否保持善良？"
    
    @Column(name = "theme_description", columnDefinition = "TEXT")
    private String themeDescription; // 母题详细描述

    public enum ThemeScope {
        GLOBAL,   // 全文母题
        CHAPTER   // 章节母题
    }

    @Enumerated(EnumType.STRING)
    @Column(name = "theme_scope", nullable = false)
    private ThemeScope scope = ThemeScope.GLOBAL;

    @Column(name = "chapter_number")
    private Integer chapterNumber; // 如果是章节母题，记录其生效的章节号

    @Column(name = "is_applied")
    private Boolean isApplied = false; // 是否已经应用到创作中，已应用的不能删除
    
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
    
    public Novel getNovel() {
        return novel;
    }
    
    public void setNovel(Novel novel) {
        this.novel = novel;
    }
    
    public String getTheme() {
        return theme;
    }
    
    public void setTheme(String theme) {
        this.theme = theme;
    }
    
    public String getCoreQuestion() {
        return coreQuestion;
    }
    
    public void setCoreQuestion(String coreQuestion) {
        this.coreQuestion = coreQuestion;
    }
    
    public String getThemeDescription() {
        return themeDescription;
    }
    
    public void setThemeDescription(String themeDescription) {
        this.themeDescription = themeDescription;
    }

    public ThemeScope getScope() {
        return scope;
    }

    public void setScope(ThemeScope scope) {
        this.scope = scope;
    }

    public Integer getChapterNumber() {
        return chapterNumber;
    }

    public void setChapterNumber(Integer chapterNumber) {
        this.chapterNumber = chapterNumber;
    }

    public Boolean getIsApplied() {
        return isApplied;
    }

    public void setIsApplied(Boolean isApplied) {
        this.isApplied = isApplied;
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
