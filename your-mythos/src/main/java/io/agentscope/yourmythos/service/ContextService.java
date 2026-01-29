package io.agentscope.yourmythos.service;

import io.agentscope.yourmythos.model.GenerationContext;
import io.agentscope.yourmythos.model.NarrativeStructure;
import io.agentscope.yourmythos.model.Novel;
import io.agentscope.yourmythos.repository.GenerationContextRepository;
import io.agentscope.yourmythos.repository.NovelRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/**
 * 上下文管理服务
 * 负责持久化和恢复生成上下文，避免跑偏
 */
@Service
public class ContextService {
    
    @Autowired
    private GenerationContextRepository contextRepository;
    
    @Autowired
    private NovelRepository novelRepository;
    
    @Autowired
    private NarrativeStructureService structureService;
    
    /**
     * 获取或创建上下文
     */
    @Transactional
    public GenerationContext getOrCreateContext(String novelId) {
        Optional<GenerationContext> existing = contextRepository.findByNovel_Id(novelId);
        if (existing.isPresent()) {
            return existing.get();
        }
        
        Novel novel = novelRepository.findById(novelId)
            .orElseThrow(() -> new RuntimeException("Novel not found: " + novelId));
        
        GenerationContext context = new GenerationContext();
        context.setNovel(novel);
        context.setCurrentStructureLevel(NarrativeStructure.StructureLevel.NOVEL);
        
        return contextRepository.save(context);
    }
    
    /**
     * 更新当前结构层级
     */
    @Transactional
    public GenerationContext updateCurrentStructure(String novelId, String structureId, NarrativeStructure.StructureLevel level) {
        GenerationContext context = getOrCreateContext(novelId);
        context.setCurrentStructureId(structureId);
        context.setCurrentStructureLevel(level);
        
        // 根据层级更新对应的结构ID
        switch (level) {
            case NOVEL:
                context.setNovelStructureId(structureId);
                break;
            case ACT:
                context.setActStructureId(structureId);
                break;
            case CHAPTER:
                context.setChapterStructureId(structureId);
                break;
            case SCENE:
                context.setSceneStructureId(structureId);
                break;
            case SECTION:
                context.setSectionStructureId(structureId);
                break;
            case PARAGRAPH:
                context.setParagraphStructureId(structureId);
                break;
        }
        
        return contextRepository.save(context);
    }
    
    /**
     * 更新最后生成的句子
     */
    @Transactional
    public GenerationContext updateLastSentence(String novelId, String sentence) {
        GenerationContext context = getOrCreateContext(novelId);
        context.setLastSentence(sentence);
        context.setSentenceCount(context.getSentenceCount() + 1);
        return contextRepository.save(context);
    }
    
    /**
     * 获取上下文（用于恢复）
     */
    public Optional<GenerationContext> getContext(String novelId) {
        return contextRepository.findByNovel_Id(novelId);
    }
    
    /**
     * 获取当前结构的规划信息（用于避免跑偏）
     */
    public String getCurrentStructureContext(String novelId) {
        GenerationContext context = getOrCreateContext(novelId);
        StringBuilder sb = new StringBuilder();
        
        // 获取各层级的规划信息
        if (context.getNovelStructureId() != null) {
            structureService.getStructure(context.getNovelStructureId())
                .ifPresent(s -> sb.append("全书目标: ").append(s.getGoal()).append("\n"));
        }
        
        if (context.getActStructureId() != null) {
            structureService.getStructure(context.getActStructureId())
                .ifPresent(s -> sb.append("当前幕目标: ").append(s.getGoal()).append("\n"));
        }
        
        if (context.getChapterStructureId() != null) {
            structureService.getStructure(context.getChapterStructureId())
                .ifPresent(s -> sb.append("当前章节目标: ").append(s.getGoal()).append("\n"));
        }
        
        if (context.getSceneStructureId() != null) {
            structureService.getStructure(context.getSceneStructureId())
                .ifPresent(s -> sb.append("当前场目标: ").append(s.getGoal()).append("\n"));
        }
        
        if (context.getSectionStructureId() != null) {
            structureService.getStructure(context.getSectionStructureId())
                .ifPresent(s -> sb.append("当前节目标: ").append(s.getGoal()).append("\n"));
        }
        
        return sb.toString();
    }
}
