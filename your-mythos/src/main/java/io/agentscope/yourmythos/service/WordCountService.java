package io.agentscope.yourmythos.service;

import io.agentscope.yourmythos.model.Chapter;
import io.agentscope.yourmythos.repository.ChapterRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 字数统计服务
 * 跟踪小说的总字数和章节字数
 */
@Service
public class WordCountService {
    
    @Autowired
    private ChapterRepository chapterRepository;
    
    /**
     * 计算文本的字数（中文字符数）
     */
    public int countWords(String text) {
        if (text == null || text.isEmpty()) {
            return 0;
        }
        // 中文字符计数（包括中文标点）
        return text.replaceAll("\\s+", "").length();
    }
    
    /**
     * 获取小说的总字数
     */
    public int getTotalWordCount(String novelId) {
        List<Chapter> chapters = chapterRepository.findByNovel_IdOrderByChapterNumberAsc(novelId);
        return chapters.stream()
            .mapToInt(chapter -> countWords(chapter.getContent()))
            .sum();
    }
    
    /**
     * 获取指定章节的字数
     */
    public int getChapterWordCount(String chapterId) {
        return chapterRepository.findById(chapterId)
            .map(chapter -> countWords(chapter.getContent()))
            .orElse(0);
    }
    
    /**
     * 获取指定章节的字数
     */
    public int getChapterWordCount(Chapter chapter) {
        return countWords(chapter.getContent());
    }
    
    /**
     * 获取自上次HITL以来的字数增量
     * 需要配合HITL状态管理使用
     */
    public int getWordsSinceLastHitl(String novelId, int lastHitlWordCount) {
        int currentWordCount = getTotalWordCount(novelId);
        return currentWordCount - lastHitlWordCount;
    }
}
