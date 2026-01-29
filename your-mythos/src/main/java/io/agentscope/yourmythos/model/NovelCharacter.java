package io.agentscope.yourmythos.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

@Entity
@Table(name = "characters")
public class NovelCharacter {
    
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private String id;
    
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "novel_id", nullable = false)
    @JsonIgnore // 避免循环引用导致的JSON嵌套深度问题
    private Novel novel;
    
    @Column(nullable = false)
    private String name;
    
    private Integer age;
    
    private String mbtiType; // MBTI类型
    
    @Column(columnDefinition = "TEXT")
    private String background; // 背景故事
    
    @ElementCollection
    @CollectionTable(name = "character_attributes", joinColumns = @JoinColumn(name = "character_id"))
    @MapKeyColumn(name = "attribute_key")
    @Column(name = "attribute_value", columnDefinition = "TEXT")
    private Map<String, String> attributes = new HashMap<>(); // 性格、能力、背景等
    
    // 角色深度要素（使角色鲜活的关键）
    @Column(name = "desire", columnDefinition = "TEXT")
    private String desire; // 角色的核心欲望（想要什么）
    
    @Column(name = "fear", columnDefinition = "TEXT")
    private String fear; // 角色的核心恐惧（害怕什么）
    
    @Column(name = "false_belief", columnDefinition = "TEXT")
    private String falseBelief; // 角色的错误信念（需要被打破的认知）
    
    @Column(name = "arc_stage")
    private String arcStage; // 成长弧线阶段：未觉察/觉察/挣扎/转变/整合
    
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
    
    public String getName() {
        return name;
    }
    
    public void setName(String name) {
        this.name = name;
    }
    
    public Integer getAge() {
        return age;
    }
    
    public void setAge(Integer age) {
        this.age = age;
    }
    
    public String getMbtiType() {
        return mbtiType;
    }
    
    public void setMbtiType(String mbtiType) {
        this.mbtiType = mbtiType;
    }
    
    public String getBackground() {
        return background;
    }
    
    public void setBackground(String background) {
        this.background = background;
    }
    
    public Map<String, String> getAttributes() {
        return attributes;
    }
    
    public void setAttributes(Map<String, String> attributes) {
        this.attributes = attributes;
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
    
    public String getDesire() {
        return desire;
    }
    
    public void setDesire(String desire) {
        this.desire = desire;
    }
    
    public String getFear() {
        return fear;
    }
    
    public void setFear(String fear) {
        this.fear = fear;
    }
    
    public String getFalseBelief() {
        return falseBelief;
    }
    
    public void setFalseBelief(String falseBelief) {
        this.falseBelief = falseBelief;
    }
    
    public String getArcStage() {
        return arcStage;
    }
    
    public void setArcStage(String arcStage) {
        this.arcStage = arcStage;
    }
}
