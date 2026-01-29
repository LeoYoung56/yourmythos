package io.agentscope.yourmythos.service;

import io.agentscope.yourmythos.model.Novel;
import io.agentscope.yourmythos.model.Novel.NovelStatus;
import io.agentscope.yourmythos.repository.NovelRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Service
public class NovelService {
    
    @Autowired
    private NovelRepository novelRepository;
    
    @PersistenceContext
    private EntityManager entityManager;
    
    public List<Novel> getAllNovels() {
        return novelRepository.findAll();
    }
    
    public List<Novel> getNovelsByStatus(NovelStatus status) {
        return novelRepository.findByStatus(status);
    }
    
    public List<Novel> getNovelsByGenre(String genre) {
        return novelRepository.findByGenre(genre);
    }
    
    public Optional<Novel> getNovelById(String id) {
        return novelRepository.findById(id);
    }
    
    @Transactional
    public Novel createNovel(Novel novel) {
        return novelRepository.save(novel);
    }
    
    @Transactional
    public Novel updateNovel(String id, Novel novel) {
        Novel existing = novelRepository.findById(id)
            .orElseThrow(() -> new RuntimeException("Novel not found: " + id));
        
        existing.setTitle(novel.getTitle());
        existing.setDescription(novel.getDescription());
        existing.setGenre(novel.getGenre());
        existing.setStyle(novel.getStyle());
        existing.setStatus(novel.getStatus());
        
        return novelRepository.save(existing);
    }
    
    @Transactional
    public void deleteNovel(String id) {
        // 删除所有关联数据（按依赖顺序删除）
        
        // 1. 删除 CharacterEvent（依赖 NovelCharacter）
        entityManager.createNativeQuery("DELETE FROM character_events WHERE novel_id = :novelId")
            .setParameter("novelId", id).executeUpdate();
        
        // 2. 删除 StructureEntityAssociation
        entityManager.createNativeQuery("DELETE FROM structure_entity_associations WHERE novel_id = :novelId")
            .setParameter("novelId", id).executeUpdate();
        
        // 3. 删除 KnowledgeGraphNode
        entityManager.createNativeQuery("DELETE FROM knowledge_graph_nodes WHERE novel_id = :novelId")
            .setParameter("novelId", id).executeUpdate();
        
        // 4. 删除 PlotChoice
        entityManager.createNativeQuery("DELETE FROM plot_choices WHERE novel_id = :novelId")
            .setParameter("novelId", id).executeUpdate();
        
        // 5. 删除 ReviewFeedback
        entityManager.createNativeQuery("DELETE FROM review_feedbacks WHERE novel_id = :novelId")
            .setParameter("novelId", id).executeUpdate();
        
        // 6. 删除 GenerationContext 的关联表（先删子表 generation_context_metadata，再删主表）
        @SuppressWarnings("unchecked")
        List<Object> contextIds = entityManager.createNativeQuery(
                "SELECT id FROM generation_contexts WHERE novel_id = :novelId")
            .setParameter("novelId", id).getResultList();
        if (!contextIds.isEmpty()) {
            for (Object ctxId : contextIds) {
                entityManager.createNativeQuery("DELETE FROM generation_context_metadata WHERE context_id = :ctxId")
                    .setParameter("ctxId", ctxId).executeUpdate();
            }
        }
        entityManager.createNativeQuery("DELETE FROM generation_contexts WHERE novel_id = :novelId")
            .setParameter("novelId", id).executeUpdate();
        
        // 7. 删除 NarrativeStructure
        entityManager.createNativeQuery("DELETE FROM narrative_structures WHERE novel_id = :novelId")
            .setParameter("novelId", id).executeUpdate();
        
        // 8. 删除 ActEnvironment
        entityManager.createNativeQuery("DELETE FROM act_environments WHERE novel_id = :novelId")
            .setParameter("novelId", id).executeUpdate();
        
        // 9. 删除 WorldRule
        entityManager.createNativeQuery("DELETE FROM world_rules WHERE novel_id = :novelId")
            .setParameter("novelId", id).executeUpdate();
        
        // 10. 删除 NovelTheme
        entityManager.createNativeQuery("DELETE FROM novel_themes WHERE novel_id = :novelId")
            .setParameter("novelId", id).executeUpdate();
        
        // 11. 删除 MetadataDefinition
        entityManager.createNativeQuery("DELETE FROM metadata_definitions WHERE novel_id = :novelId")
            .setParameter("novelId", id).executeUpdate();
        
        // 12. 删除 NovelWorldview
        entityManager.createNativeQuery("DELETE FROM novel_worldviews WHERE novel_id = :novelId")
            .setParameter("novelId", id).executeUpdate();
        
        // 13. 删除 generation_history（若表存在），再删 Chapter
        try {
            entityManager.createNativeQuery("DELETE FROM generation_history WHERE chapter_id IN (SELECT id FROM chapters WHERE novel_id = :novelId)")
                .setParameter("novelId", id).executeUpdate();
        } catch (Exception ignored) { /* 表可能已移除 */ }
        entityManager.createNativeQuery("DELETE FROM chapters WHERE novel_id = :novelId")
            .setParameter("novelId", id).executeUpdate();
        
        // 14. 删除 characters 的关联表 character_attributes，再删 characters（实体表名为 characters）
        @SuppressWarnings("unchecked")
        List<Object> characterIds = entityManager.createNativeQuery(
                "SELECT id FROM characters WHERE novel_id = :novelId")
            .setParameter("novelId", id).getResultList();
        if (!characterIds.isEmpty()) {
            for (Object cid : characterIds) {
                entityManager.createNativeQuery("DELETE FROM character_attributes WHERE character_id = :cid")
                    .setParameter("cid", cid).executeUpdate();
            }
        }
        entityManager.createNativeQuery("DELETE FROM characters WHERE novel_id = :novelId")
            .setParameter("novelId", id).executeUpdate();
        
        // 15. 删除 Location
        entityManager.createNativeQuery("DELETE FROM locations WHERE novel_id = :novelId")
            .setParameter("novelId", id).executeUpdate();
        
        // 最后删除小说本身
        novelRepository.deleteById(id);
    }
    
    @Transactional
    public void updateNovelStatus(String id, NovelStatus status) {
        Novel novel = novelRepository.findById(id)
            .orElseThrow(() -> new RuntimeException("Novel not found: " + id));
        novel.setStatus(status);
        novelRepository.save(novel);
    }
    
    @Transactional
    public void updateNovelStatistics(String id) {
        Novel novel = novelRepository.findById(id)
            .orElseThrow(() -> new RuntimeException("Novel not found: " + id));
        
        int totalChapters = novel.getChapters().size();
        int totalWords = novel.getChapters().stream()
            .mapToInt(c -> c.getWordCount() != null ? c.getWordCount() : 0)
            .sum();
        
        novel.setTotalChapters(totalChapters);
        novel.setTotalWords(totalWords);
        
        // 计算完成度（已完成章节数 / 总章节数）
        long completedChapters = novel.getChapters().stream()
            .filter(c -> c.getStatus() == io.agentscope.yourmythos.model.Chapter.ChapterStatus.COMPLETED)
            .count();
        
        double completionRate = totalChapters > 0 
            ? (completedChapters * 100.0 / totalChapters) 
            : 0.0;
        novel.setCompletionRate(completionRate);
        
        novelRepository.save(novel);
    }
}
