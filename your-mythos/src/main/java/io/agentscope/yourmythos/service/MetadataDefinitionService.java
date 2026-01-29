package io.agentscope.yourmythos.service;

import io.agentscope.yourmythos.model.MetadataDefinition;
import io.agentscope.yourmythos.model.Novel;
import io.agentscope.yourmythos.repository.MetadataDefinitionRepository;
import io.agentscope.yourmythos.repository.NovelRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

/**
 * 元信息定义服务
 * 管理元信息的定义过程，支持AI生成和人类输入
 */
@Service
public class MetadataDefinitionService {
    
    @Autowired
    private MetadataDefinitionRepository definitionRepository;
    
    @Autowired
    private NovelRepository novelRepository;
    
    /**
     * 创建元信息定义（AI生成）
     */
    @Transactional
    public MetadataDefinition createAiGenerated(String novelId, MetadataDefinition.MetadataType type,
                                                String metadataKey, String aiValue) {
        Novel novel = novelRepository.findById(novelId)
            .orElseThrow(() -> new RuntimeException("Novel not found: " + novelId));
        
        MetadataDefinition definition = new MetadataDefinition();
        definition.setNovel(novel);
        definition.setMetadataType(type);
        definition.setMetadataKey(metadataKey);
        definition.setAiGeneratedValue(aiValue);
        definition.setFinalValue(aiValue);
        definition.setSource(MetadataDefinition.ValueSource.AI_GENERATED);
        definition.setIsConfirmed(false);
        definition.setIsLocked(false);
        
        return definitionRepository.save(definition);
    }
    
    /**
     * 创建元信息定义（人类输入）
     */
    @Transactional
    public MetadataDefinition createHumanInput(String novelId, MetadataDefinition.MetadataType type,
                                                String metadataKey, String humanValue) {
        Novel novel = novelRepository.findById(novelId)
            .orElseThrow(() -> new RuntimeException("Novel not found: " + novelId));
        
        MetadataDefinition definition = new MetadataDefinition();
        definition.setNovel(novel);
        definition.setMetadataType(type);
        definition.setMetadataKey(metadataKey);
        definition.setHumanInputValue(humanValue);
        definition.setFinalValue(humanValue);
        definition.setSource(MetadataDefinition.ValueSource.HUMAN_INPUT);
        definition.setIsConfirmed(true); // 人类输入默认确认
        definition.setIsLocked(false);
        
        return definitionRepository.save(definition);
    }
    
    /**
     * AI建议，人类可修改
     */
    @Transactional
    public MetadataDefinition createAiSuggested(String novelId, MetadataDefinition.MetadataType type,
                                                 String metadataKey, String aiValue) {
        Novel novel = novelRepository.findById(novelId)
            .orElseThrow(() -> new RuntimeException("Novel not found: " + novelId));
        
        MetadataDefinition definition = new MetadataDefinition();
        definition.setNovel(novel);
        definition.setMetadataType(type);
        definition.setMetadataKey(metadataKey);
        definition.setAiGeneratedValue(aiValue);
        definition.setFinalValue(aiValue);
        definition.setSource(MetadataDefinition.ValueSource.AI_SUGGESTED);
        definition.setIsConfirmed(false);
        definition.setIsLocked(false);
        
        return definitionRepository.save(definition);
    }
    
    /**
     * 更新元信息（人类修改AI建议）
     */
    @Transactional
    public MetadataDefinition updateWithHumanInput(String definitionId, String humanValue) {
        MetadataDefinition definition = definitionRepository.findById(definitionId)
            .orElseThrow(() -> new RuntimeException("MetadataDefinition not found"));
        
        if (definition.getIsLocked()) {
            throw new IllegalStateException("Metadata definition is locked and cannot be modified");
        }
        
        definition.setHumanInputValue(humanValue);
        definition.setFinalValue(humanValue);
        definition.setSource(MetadataDefinition.ValueSource.HUMAN_INPUT);
        definition.setIsConfirmed(true);
        
        return definitionRepository.save(definition);
    }
    
    /**
     * 确认元信息
     */
    @Transactional
    public MetadataDefinition confirmDefinition(String definitionId) {
        MetadataDefinition definition = definitionRepository.findById(definitionId)
            .orElseThrow(() -> new RuntimeException("MetadataDefinition not found"));
        
        definition.setIsConfirmed(true);
        return definitionRepository.save(definition);
    }
    
    /**
     * 锁定元信息（确认后不应随意改变）
     */
    @Transactional
    public MetadataDefinition lockDefinition(String definitionId) {
        MetadataDefinition definition = definitionRepository.findById(definitionId)
            .orElseThrow(() -> new RuntimeException("MetadataDefinition not found"));
        
        if (!definition.getIsConfirmed()) {
            throw new IllegalStateException("Cannot lock unconfirmed definition");
        }
        
        definition.setIsLocked(true);
        return definitionRepository.save(definition);
    }
    
    /**
     * 获取元信息定义
     */
    public Optional<MetadataDefinition> getDefinition(String novelId, String metadataKey) {
        return definitionRepository.findByNovel_IdAndMetadataKey(novelId, metadataKey);
    }
    
    /**
     * 获取所有元信息定义
     */
    public List<MetadataDefinition> getDefinitions(String novelId) {
        return definitionRepository.findByNovel_Id(novelId);
    }
    
    /**
     * 获取已锁定的元信息定义
     */
    public List<MetadataDefinition> getLockedDefinitions(String novelId) {
        return definitionRepository.findByNovel_IdAndIsLockedTrue(novelId);
    }
}
