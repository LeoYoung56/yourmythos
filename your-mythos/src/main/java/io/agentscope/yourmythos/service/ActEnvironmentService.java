package io.agentscope.yourmythos.service;

import io.agentscope.yourmythos.model.ActEnvironment;
import io.agentscope.yourmythos.model.Novel;
import io.agentscope.yourmythos.repository.ActEnvironmentRepository;
import io.agentscope.yourmythos.repository.NovelRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

/**
 * 幕环境服务
 * 管理幕的环境元信息
 */
@Service
public class ActEnvironmentService {
    
    @Autowired
    private ActEnvironmentRepository environmentRepository;
    
    @Autowired
    private NovelRepository novelRepository;
    
    /**
     * 创建或更新幕环境
     */
    @Transactional
    public ActEnvironment createOrUpdateActEnvironment(String novelId, String actStructureId,
                                                        String actName, Integer actIndex,
                                                        String primaryLocations, String timeSpan,
                                                        String atmosphere, String environmentRules) {
        Novel novel = novelRepository.findById(novelId)
            .orElseThrow(() -> new RuntimeException("Novel not found: " + novelId));
        
        Optional<ActEnvironment> existing = environmentRepository.findByNovel_IdAndActIndex(novelId, actIndex);
        
        ActEnvironment environment;
        if (existing.isPresent()) {
            environment = existing.get();
            if (environment.getIsLocked()) {
                throw new IllegalStateException("Act environment is locked and cannot be modified");
            }
        } else {
            environment = new ActEnvironment();
            environment.setNovel(novel);
            environment.setActIndex(actIndex);
        }
        
        environment.setActStructureId(actStructureId);
        environment.setActName(actName);
        if (primaryLocations != null) environment.setPrimaryLocations(primaryLocations);
        if (timeSpan != null) environment.setTimeSpan(timeSpan);
        if (atmosphere != null) environment.setAtmosphere(atmosphere);
        if (environmentRules != null) environment.setEnvironmentRules(environmentRules);
        
        return environmentRepository.save(environment);
    }
    
    /**
     * 锁定幕环境
     */
    @Transactional
    public ActEnvironment lockActEnvironment(String actEnvironmentId) {
        ActEnvironment environment = environmentRepository.findById(actEnvironmentId)
            .orElseThrow(() -> new RuntimeException("ActEnvironment not found"));
        environment.setIsLocked(true);
        return environmentRepository.save(environment);
    }
    
    /**
     * 获取幕环境
     */
    public Optional<ActEnvironment> getActEnvironment(String novelId, Integer actIndex) {
        return environmentRepository.findByNovel_IdAndActIndex(novelId, actIndex);
    }
    
    /**
     * 获取所有幕环境
     */
    public List<ActEnvironment> getActEnvironments(String novelId) {
        return environmentRepository.findByNovel_IdOrderByActIndexAsc(novelId);
    }
}
