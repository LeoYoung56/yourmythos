package io.agentscope.yourmythos.service;

import io.agentscope.yourmythos.model.EntityReference;
import io.agentscope.yourmythos.model.PlotChoice;
import io.agentscope.yourmythos.repository.EntityReferenceRepository;
import io.agentscope.yourmythos.repository.PlotChoiceRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import reactor.core.publisher.Mono;

import java.util.List;

/**
 * 实体引用服务
 * 管理实体引用的保存和查询
 */
@Service
public class EntityReferenceService {
    
    @Autowired
    private EntityReferenceRepository referenceRepository;
    
    @Autowired
    private PlotChoiceRepository plotChoiceRepository;
    
    /**
     * 保存实体引用列表
     */
    @Transactional
    public Mono<List<EntityReference>> saveReferences(String plotChoiceId, List<EntityReference> references) {
        PlotChoice plotChoice = plotChoiceRepository.findById(plotChoiceId)
            .orElseThrow(() -> new RuntimeException("PlotChoice not found: " + plotChoiceId));
        
        for (EntityReference reference : references) {
            reference.setPlotChoice(plotChoice);
            referenceRepository.save(reference);
        }
        
        return Mono.just(references);
    }
    
    /**
     * 获取选择的所有实体引用
     */
    public List<EntityReference> getReferencesByPlotChoice(String plotChoiceId) {
        return referenceRepository.findByPlotChoice_Id(plotChoiceId);
    }
    
    /**
     * 获取已匹配的实体引用
     */
    public List<EntityReference> getMatchedReferences(String plotChoiceId) {
        return referenceRepository.findByPlotChoice_IdAndStatus(
            plotChoiceId, 
            EntityReference.ReferenceStatus.MATCHED
        );
    }
    
    /**
     * 获取未匹配的实体引用
     */
    public List<EntityReference> getUnmatchedReferences(String plotChoiceId) {
        return referenceRepository.findByPlotChoice_IdAndStatus(
            plotChoiceId, 
            EntityReference.ReferenceStatus.UNMATCHED
        );
    }
}
