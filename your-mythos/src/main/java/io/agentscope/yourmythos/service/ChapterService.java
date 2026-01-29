package io.agentscope.yourmythos.service;

import io.agentscope.yourmythos.exception.EntityNotFoundException;
import io.agentscope.yourmythos.model.Chapter;
import io.agentscope.yourmythos.model.Novel;
import io.agentscope.yourmythos.repository.ChapterRepository;
import io.agentscope.yourmythos.repository.NovelRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Service
public class ChapterService {
    
    private final ChapterRepository chapterRepository;
    private final NovelRepository novelRepository;
    private final NovelService novelService;
    
    @Autowired
    public ChapterService(
            ChapterRepository chapterRepository,
            NovelRepository novelRepository,
            NovelService novelService) {
        this.chapterRepository = chapterRepository;
        this.novelRepository = novelRepository;
        this.novelService = novelService;
    }
    
    public List<Chapter> findAllByNovelId(String novelId) {
        return chapterRepository.findByNovel_IdOrderByChapterNumberAsc(novelId);
    }
    
    public Optional<Chapter> findById(String id) {
        return chapterRepository.findById(id);
    }
    
    public Chapter getById(String id) {
        return findById(id)
            .orElseThrow(() -> new EntityNotFoundException("Chapter", id));
    }
    
    public Optional<Chapter> findByNumber(String novelId, Integer chapterNumber) {
        return chapterRepository.findByNovel_IdAndChapterNumber(novelId, chapterNumber);
    }
    
    @Transactional
    public Chapter create(String novelId, Chapter chapter) {
        Novel novel = novelRepository.findById(novelId)
            .orElseThrow(() -> new EntityNotFoundException("Novel", novelId));
        
        chapter.setNovel(novel);
        Chapter saved = chapterRepository.save(chapter);
        
        // 更新小说统计信息
        novelService.updateNovelStatistics(novelId);
        
        return saved;
    }
    
    @Transactional
    public Chapter update(String id, Chapter chapter) {
        Chapter existing = getById(id);
        
        existing.setTitle(chapter.getTitle());
        existing.setContent(chapter.getContent());
        existing.setStatus(chapter.getStatus());
        existing.setWordCount(chapter.getWordCount());
        existing.setQualityScore(chapter.getQualityScore());
        
        Chapter saved = chapterRepository.save(existing);
        
        // 更新小说统计信息
        novelService.updateNovelStatistics(existing.getNovel().getId());
        
        return saved;
    }
    
    @Transactional
    public void delete(String id) {
        Chapter chapter = getById(id);
        String novelId = chapter.getNovel().getId();
        
        chapterRepository.deleteById(id);
        
        // 更新小说统计信息
        novelService.updateNovelStatistics(novelId);
    }
}
