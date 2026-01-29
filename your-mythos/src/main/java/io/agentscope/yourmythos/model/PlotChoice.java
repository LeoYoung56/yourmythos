package io.agentscope.yourmythos.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 情节选择
 * 用于HITL时让用户选择下一步情节方向
 */
@Entity
@Table(name = "plot_choices")
public class PlotChoice {
    
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private String id;
    
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "novel_id", nullable = false)
    private Novel novel;
    
    @Column(name = "choice_type", nullable = false)
    @Enumerated(EnumType.STRING)
    private ChoiceType choiceType; // 选择类型
    
    @Column(name = "prompt", columnDefinition = "TEXT", nullable = false)
    private String prompt; // 选择提示
    
    @ElementCollection
    @CollectionTable(name = "plot_choice_options", joinColumns = @JoinColumn(name = "choice_id"))
    @Column(name = "option_text", columnDefinition = "TEXT")
    private List<String> options = new ArrayList<>(); // 选项列表
    
    @Column(name = "selected_option")
    private Integer selectedOption; // 用户选择的选项索引（null表示未选择）
    
    @Column(name = "custom_input", columnDefinition = "TEXT")
    private String customInput; // 用户自定义输入（当选择第5个选项时使用）
    
    @Column(name = "word_count_at_trigger")
    private Integer wordCountAtTrigger; // 触发时的总字数
    
    @Column(name = "words_since_last_hitl")
    private Integer wordsSinceLastHitl; // 距离上次HITL的累计字数
    
    @Column(name = "status", nullable = false)
    @Enumerated(EnumType.STRING)
    private ChoiceStatus status = ChoiceStatus.PENDING; // 状态：待选择/已选择/已应用
    
    @Column(name = "option_metadata", columnDefinition = "TEXT")
    private String optionMetadata; // 存储选项的结构化元数据（JSON格式）
    
    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt = LocalDateTime.now();
    
    @Column(nullable = false)
    private LocalDateTime updatedAt = LocalDateTime.now();
    
    @PreUpdate
    public void preUpdate() {
        updatedAt = LocalDateTime.now();
    }
    
    /**
     * 选择类型
     */
    public enum ChoiceType {
        ADD_NEW_CHARACTER,      // 加入新人物
        ADVANCE_PLOT,           // 推动剧情
        DESCRIPTIVE_SCENE,      // 普通描写
        CHARACTER_DEVELOPMENT,  // 角色发展
        CONFLICT_ESCALATION,    // 冲突升级
        WORLD_BUILDING,         // 世界观建设
        SIDE_PLOT,              // 支线剧情
        OTHER                   // 其他
    }
    
    /**
     * 实体类型
     */
    public enum EntityType {
        CHARACTER,  // 角色
        LOCATION    // 地点
    }
    
    @Column(name = "entity_id")
    private String entityId; // 关联触发HITL的实体ID
    
    @Column(name = "entity_type")
    @Enumerated(EnumType.STRING)
    private EntityType entityType; // 实体类型（CHARACTER/LOCATION）
    
    @Column(name = "entity_name")
    private String entityName; // 实体名称
    
    /**
     * 选择状态
     */
    public enum ChoiceStatus {
        PENDING,    // 待选择
        SELECTED,   // 已选择
        APPLIED     // 已应用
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
    
    public ChoiceType getChoiceType() {
        return choiceType;
    }
    
    public void setChoiceType(ChoiceType choiceType) {
        this.choiceType = choiceType;
    }
    
    public String getPrompt() {
        return prompt;
    }
    
    public void setPrompt(String prompt) {
        this.prompt = prompt;
    }
    
    public List<String> getOptions() {
        return options;
    }
    
    public void setOptions(List<String> options) {
        this.options = options;
    }
    
    public Integer getSelectedOption() {
        return selectedOption;
    }
    
    public void setSelectedOption(Integer selectedOption) {
        this.selectedOption = selectedOption;
    }
    
    public Integer getWordCountAtTrigger() {
        return wordCountAtTrigger;
    }
    
    public void setWordCountAtTrigger(Integer wordCountAtTrigger) {
        this.wordCountAtTrigger = wordCountAtTrigger;
    }
    
    public ChoiceStatus getStatus() {
        return status;
    }
    
    public void setStatus(ChoiceStatus status) {
        this.status = status;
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
    
    public String getCustomInput() {
        return customInput;
    }
    
    public void setCustomInput(String customInput) {
        this.customInput = customInput;
    }
    
    public String getEntityId() {
        return entityId;
    }
    
    public void setEntityId(String entityId) {
        this.entityId = entityId;
    }
    
    public EntityType getEntityType() {
        return entityType;
    }
    
    public void setEntityType(EntityType entityType) {
        this.entityType = entityType;
    }
    
    public String getEntityName() {
        return entityName;
    }
    
    public void setEntityName(String entityName) {
        this.entityName = entityName;
    }
    
    public Integer getWordsSinceLastHitl() {
        return wordsSinceLastHitl;
    }
    
    public void setWordsSinceLastHitl(Integer wordsSinceLastHitl) {
        this.wordsSinceLastHitl = wordsSinceLastHitl;
    }

    public String getOptionMetadata() {
        return optionMetadata;
    }

    public void setOptionMetadata(String optionMetadata) {
        this.optionMetadata = optionMetadata;
    }
}
