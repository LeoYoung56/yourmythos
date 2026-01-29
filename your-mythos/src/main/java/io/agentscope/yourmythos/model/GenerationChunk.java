package io.agentscope.yourmythos.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.Map;

/**
 * 生成内容的数据块
 * 用于区分小说内容和系统信息，并支持结构化输出
 */
public class GenerationChunk {
    
    /**
     * 内容类型
     */
    public enum ContentType {
        /**
         * 小说内容（实际生成的小说文本）
         */
        CONTENT,
        
        /**
         * 系统信息（agent的推理过程、工具调用等）
         */
        SYSTEM
    }
    
    /**
     * 结构化信息类型
     */
    public enum StructureType {
        /**
         * 章节标题（### 第X章：标题）
         */
        CHAPTER_TITLE,
        
        /**
         * Scene标记（#### Scene X: 标题）
         */
        SCENE,
        
        /**
         * Sequel标记（#### Sequel X: 标题）
         */
        SEQUEL,
        
        /**
         * 普通文本内容
         */
        TEXT
    }
    
    @JsonProperty("type")
    private ContentType type;
    
    @JsonProperty("text")
    private String text;
    
    /**
     * 纯小说内容（过滤掉助手回复语言后的纯文本）
     * 只包含实际的小说正文内容
     */
    @JsonProperty("novelContent")
    private String novelContent;
    
    @JsonProperty("eventType")
    private String eventType; // REASONING, AGENT_RESULT, TOOL_RESULT等
    
    /**
     * 结构化信息类型（仅当type为CONTENT时有效）
     */
    @JsonProperty("structureType")
    private StructureType structureType;
    
    /**
     * 结构化元数据
     * - 对于CHAPTER_TITLE: {"chapterNumber": 1, "title": "离别与初战"}
     * - 对于SCENE: {"sceneNumber": 1, "title": "开端"}
     * - 对于SEQUEL: {"sequelNumber": 1, "title": "反应"}
     */
    @JsonProperty("metadata")
    private Map<String, Object> metadata;
    
    /**
     * 原始文本（包含标记的完整文本，用于调试）
     */
    @JsonProperty("rawText")
    private String rawText;
    
    public GenerationChunk() {
    }
    
    public GenerationChunk(ContentType type, String text, String eventType) {
        this.type = type;
        this.text = text;
        this.eventType = eventType;
        this.structureType = StructureType.TEXT;
    }
    
    public GenerationChunk(ContentType type, String text, String eventType, 
                          StructureType structureType, Map<String, Object> metadata, String rawText) {
        this.type = type;
        this.text = text;
        this.eventType = eventType;
        this.structureType = structureType;
        this.metadata = metadata;
        this.rawText = rawText;
        this.novelContent = null; // 默认不设置
    }
    
    public GenerationChunk(ContentType type, String text, String novelContent, String eventType, 
                          StructureType structureType, Map<String, Object> metadata, String rawText) {
        this.type = type;
        this.text = text;
        this.novelContent = novelContent;
        this.eventType = eventType;
        this.structureType = structureType;
        this.metadata = metadata;
        this.rawText = rawText;
    }
    
    public ContentType getType() {
        return type;
    }
    
    public void setType(ContentType type) {
        this.type = type;
    }
    
    public String getText() {
        return text;
    }
    
    public void setText(String text) {
        this.text = text;
    }
    
    public String getEventType() {
        return eventType;
    }
    
    public void setEventType(String eventType) {
        this.eventType = eventType;
    }
    
    public StructureType getStructureType() {
        return structureType;
    }
    
    public void setStructureType(StructureType structureType) {
        this.structureType = structureType;
    }
    
    public Map<String, Object> getMetadata() {
        return metadata;
    }
    
    public void setMetadata(Map<String, Object> metadata) {
        this.metadata = metadata;
    }
    
    public String getRawText() {
        return rawText;
    }
    
    public void setRawText(String rawText) {
        this.rawText = rawText;
    }
    
    public String getNovelContent() {
        return novelContent;
    }
    
    public void setNovelContent(String novelContent) {
        this.novelContent = novelContent;
    }
}
