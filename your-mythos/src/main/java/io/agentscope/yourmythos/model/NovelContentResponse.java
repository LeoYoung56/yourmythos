package io.agentscope.yourmythos.model;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * 小说内容结构化输出 Schema
 * 用于让模型直接输出纯小说内容，不包含助手回复语言
 */
public class NovelContentResponse {
    
    /**
     * 纯小说内容（不包含任何助手回复语言、系统提示等）
     * 只包含实际的小说正文内容
     */
    @JsonProperty("novelContent")
    public String novelContent;
    
    /**
     * 章节标题（如果有）
     */
    @JsonProperty("chapterTitle")
    public String chapterTitle;
    
    /**
     * 章节编号（如果有）
     */
    @JsonProperty("chapterNumber")
    public Integer chapterNumber;
    
    /**
     * 必须有无参构造函数
     */
    public NovelContentResponse() {}
    
    public NovelContentResponse(String novelContent, String chapterTitle, Integer chapterNumber) {
        this.novelContent = novelContent;
        this.chapterTitle = chapterTitle;
        this.chapterNumber = chapterNumber;
    }
    
    public String getNovelContent() {
        return novelContent;
    }
    
    public void setNovelContent(String novelContent) {
        this.novelContent = novelContent;
    }
    
    public String getChapterTitle() {
        return chapterTitle;
    }
    
    public void setChapterTitle(String chapterTitle) {
        this.chapterTitle = chapterTitle;
    }
    
    public Integer getChapterNumber() {
        return chapterNumber;
    }
    
    public void setChapterNumber(Integer chapterNumber) {
        this.chapterNumber = chapterNumber;
    }
}
