package io.agentscope.yourmythos.service;

import io.agentscope.core.ReActAgent;

/**
 * 生成上下文
 * 封装生成过程中需要的变量，避免在 lambda 中使用 final 变量
 */
public class GenerationContext {
    private final String novelId;
    private final String sessionId;
    private final int chapterNum;
    private final ReActAgent agent;
    
    public GenerationContext(String novelId, String sessionId, int chapterNum) {
        this(novelId, sessionId, chapterNum, null);
    }
    
    public GenerationContext(String novelId, String sessionId, int chapterNum, ReActAgent agent) {
        this.novelId = novelId;
        this.sessionId = sessionId;
        this.chapterNum = chapterNum;
        this.agent = agent;
    }
    
    public String getNovelId() {
        return novelId;
    }
    
    public String getSessionId() {
        return sessionId;
    }
    
    public int getChapterNum() {
        return chapterNum;
    }
    
    public ReActAgent getAgent() {
        return agent;
    }
}
