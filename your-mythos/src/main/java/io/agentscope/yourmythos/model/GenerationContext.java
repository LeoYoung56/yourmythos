package io.agentscope.yourmythos.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

/**
 * 生成上下文
 * 存储不同层次相关的规划信息，避免跑偏，支持持久化和恢复
 */
@Entity
@Table(name = "generation_contexts")
public class GenerationContext {
    
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private String id;
    
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "novel_id", nullable = false)
    private Novel novel;
    
    @Column(name = "current_structure_id")
    private String currentStructureId; // 当前正在生成的结构ID
    
    @Column(name = "current_structure_level", nullable = false)
    @Enumerated(EnumType.STRING)
    private NarrativeStructure.StructureLevel currentStructureLevel; // 当前结构层级
    
    @Column(name = "novel_structure_id")
    private String novelStructureId; // 全书结构ID
    
    @Column(name = "act_structure_id")
    private String actStructureId; // 当前幕结构ID
    
    @Column(name = "chapter_structure_id")
    private String chapterStructureId; // 当前章节结构ID
    
    @Column(name = "scene_structure_id")
    private String sceneStructureId; // 当前场结构ID
    
    @Column(name = "section_structure_id")
    private String sectionStructureId; // 当前节结构ID
    
    @Column(name = "paragraph_structure_id")
    private String paragraphStructureId; // 当前段落结构ID
    
    @Column(name = "context_data", columnDefinition = "TEXT")
    private String contextData; // 上下文数据（JSON格式，存储各层级的规划信息）
    
    @ElementCollection
    @CollectionTable(name = "generation_context_metadata", joinColumns = @JoinColumn(name = "context_id"))
    @MapKeyColumn(name = "metadata_key")
    @Column(name = "metadata_value", columnDefinition = "TEXT")
    private Map<String, String> metadata = new HashMap<>(); // 元数据
    
    @Column(name = "last_sentence")
    private String lastSentence; // 最后生成的句子（用于逐句判断）
    
    @Column(name = "sentence_count")
    private Integer sentenceCount = 0; // 当前结构已生成的句子数

    @Transient
    public Integer getCurrentChapterNumber() {
        String chapterNumStr = metadata.get("chapterNumber");
        if (chapterNumStr != null) {
            try {
                return Integer.parseInt(chapterNumStr);
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return null;
    }

    public void setCurrentChapterNumber(Integer chapterNumber) {
        if (chapterNumber != null) {
            metadata.put("chapterNumber", chapterNumber.toString());
        } else {
            metadata.remove("chapterNumber");
        }
    }
    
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
    
    public String getCurrentStructureId() {
        return currentStructureId;
    }
    
    public void setCurrentStructureId(String currentStructureId) {
        this.currentStructureId = currentStructureId;
    }
    
    public NarrativeStructure.StructureLevel getCurrentStructureLevel() {
        return currentStructureLevel;
    }
    
    public void setCurrentStructureLevel(NarrativeStructure.StructureLevel currentStructureLevel) {
        this.currentStructureLevel = currentStructureLevel;
    }
    
    public String getNovelStructureId() {
        return novelStructureId;
    }
    
    public void setNovelStructureId(String novelStructureId) {
        this.novelStructureId = novelStructureId;
    }
    
    public String getActStructureId() {
        return actStructureId;
    }
    
    public void setActStructureId(String actStructureId) {
        this.actStructureId = actStructureId;
    }
    
    public String getChapterStructureId() {
        return chapterStructureId;
    }
    
    public void setChapterStructureId(String chapterStructureId) {
        this.chapterStructureId = chapterStructureId;
    }
    
    public String getSceneStructureId() {
        return sceneStructureId;
    }
    
    public void setSceneStructureId(String sceneStructureId) {
        this.sceneStructureId = sceneStructureId;
    }
    
    public String getSectionStructureId() {
        return sectionStructureId;
    }
    
    public void setSectionStructureId(String sectionStructureId) {
        this.sectionStructureId = sectionStructureId;
    }
    
    public String getParagraphStructureId() {
        return paragraphStructureId;
    }
    
    public void setParagraphStructureId(String paragraphStructureId) {
        this.paragraphStructureId = paragraphStructureId;
    }
    
    public String getContextData() {
        return contextData;
    }
    
    public void setContextData(String contextData) {
        this.contextData = contextData;
    }
    
    public Map<String, String> getMetadata() {
        return metadata;
    }
    
    public void setMetadata(Map<String, String> metadata) {
        this.metadata = metadata;
    }
    
    public String getLastSentence() {
        return lastSentence;
    }
    
    public void setLastSentence(String lastSentence) {
        this.lastSentence = lastSentence;
    }
    
    public Integer getSentenceCount() {
        return sentenceCount;
    }
    
    public void setSentenceCount(Integer sentenceCount) {
        this.sentenceCount = sentenceCount;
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
