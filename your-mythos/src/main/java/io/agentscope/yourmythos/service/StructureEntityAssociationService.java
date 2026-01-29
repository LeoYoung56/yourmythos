package io.agentscope.yourmythos.service;

import io.agentscope.yourmythos.model.NarrativeStructure;
import io.agentscope.yourmythos.model.Novel;
import io.agentscope.yourmythos.model.StructureEntityAssociation;
import io.agentscope.yourmythos.repository.StructureEntityAssociationRepository;
import io.agentscope.yourmythos.repository.NovelRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 结构实体关联服务
 * 管理结构层级与实体的关联关系
 */
@Service
public class StructureEntityAssociationService {
    
    @Autowired
    private StructureEntityAssociationRepository associationRepository;
    
    @Autowired
    private NovelRepository novelRepository;
    
    /**
     * 创建结构实体关联
     */
    @Transactional
    public StructureEntityAssociation createAssociation(String novelId, String structureId,
                                                        NarrativeStructure.StructureLevel structureLevel,
                                                        StructureEntityAssociation.EntityType entityType,
                                                        String entityId, String entityName,
                                                        String associationType, String description) {
        Novel novel = novelRepository.findById(novelId)
            .orElseThrow(() -> new RuntimeException("Novel not found: " + novelId));
        
        StructureEntityAssociation association = new StructureEntityAssociation();
        association.setNovel(novel);
        association.setStructureId(structureId);
        association.setStructureLevel(structureLevel);
        association.setEntityType(entityType);
        association.setEntityId(entityId);
        association.setEntityName(entityName);
        association.setAssociationType(associationType);
        association.setDescription(description);
        
        return associationRepository.save(association);
    }
    
    /**
     * 获取结构的实体关联
     */
    public List<StructureEntityAssociation> getAssociationsByStructure(String structureId) {
        return associationRepository.findByStructureId(structureId);
    }
    
    /**
     * 获取结构的特定类型实体关联
     */
    public List<StructureEntityAssociation> getAssociationsByStructureAndType(String structureId,
                                                                               StructureEntityAssociation.EntityType entityType) {
        return associationRepository.findByStructureIdAndEntityType(structureId, entityType);
    }
    
    /**
     * 获取层级的实体关联
     */
    public List<StructureEntityAssociation> getAssociationsByLevel(String novelId,
                                                                     NarrativeStructure.StructureLevel level) {
        return associationRepository.findByNovel_IdAndStructureLevel(novelId, level);
    }
}
