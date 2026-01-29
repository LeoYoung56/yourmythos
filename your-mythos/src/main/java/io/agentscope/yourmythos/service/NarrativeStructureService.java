package io.agentscope.yourmythos.service;

import io.agentscope.yourmythos.model.NarrativeStructure;
import io.agentscope.yourmythos.model.Novel;
import io.agentscope.yourmythos.repository.NarrativeStructureRepository;
import io.agentscope.yourmythos.repository.NovelRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

/**
 * 叙事结构服务
 * 管理多层级结构规划的持久化
 */
@Service
public class NarrativeStructureService {
    
    @Autowired
    private NarrativeStructureRepository structureRepository;
    
    @Autowired
    private NovelRepository novelRepository;
    
    /**
     * 创建或更新结构规划
     */
    @Transactional
    public NarrativeStructure createOrUpdateStructure(String novelId, NarrativeStructure.StructureLevel level,
                                                      String structureName, Integer structureIndex,
                                                      String parentStructureId, String goal, String theme,
                                                      String planningDetails) {
        Novel novel = novelRepository.findById(novelId)
            .orElseThrow(() -> new RuntimeException("Novel not found: " + novelId));
        
        // 查找是否已存在
        Optional<NarrativeStructure> existing = structureRepository
            .findByNovel_IdAndStructureLevelAndStructureIndex(novelId, level, structureIndex);
        
        NarrativeStructure structure;
        if (existing.isPresent()) {
            structure = existing.get();
        } else {
            structure = new NarrativeStructure();
            structure.setNovel(novel);
            structure.setStructureLevel(level);
            structure.setStructureIndex(structureIndex);
        }
        
        structure.setStructureName(structureName);
        structure.setParentStructureId(parentStructureId);
        structure.setGoal(goal);
        structure.setTheme(theme);
        structure.setPlanningDetails(planningDetails);
        
        return structureRepository.save(structure);
    }
    
    /**
     * 获取结构
     */
    public Optional<NarrativeStructure> getStructure(String structureId) {
        return structureRepository.findById(structureId);
    }
    
    /**
     * 获取小说的所有结构
     */
    public List<NarrativeStructure> getStructuresByNovel(String novelId) {
        return structureRepository.findByNovel_IdOrderByStructureLevelAscStructureIndexAsc(novelId);
    }
    
    /**
     * 获取指定层级的结构
     */
    public List<NarrativeStructure> getStructuresByLevel(String novelId, NarrativeStructure.StructureLevel level) {
        return structureRepository.findByNovel_IdAndStructureLevelOrderByStructureIndexAsc(novelId, level);
    }
    
    /**
     * 获取子结构
     */
    public List<NarrativeStructure> getChildStructures(String parentStructureId) {
        return structureRepository.findByParentStructureIdOrderByStructureIndexAsc(parentStructureId);
    }
    
    /**
     * 更新结构状态
     */
    @Transactional
    public NarrativeStructure updateStatus(String structureId, NarrativeStructure.StructureStatus status) {
        NarrativeStructure structure = structureRepository.findById(structureId)
            .orElseThrow(() -> new RuntimeException("Structure not found: " + structureId));
        structure.setStatus(status);
        return structureRepository.save(structure);
    }
}
