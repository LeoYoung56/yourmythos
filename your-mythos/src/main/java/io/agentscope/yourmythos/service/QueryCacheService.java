package io.agentscope.yourmythos.service;

import org.springframework.stereotype.Service;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.Optional;

/**
 * 查询结果缓存服务
 * 用于缓存母题、角色、知识库等查询结果，避免重复调用
 */
@Service
public class QueryCacheService {
    
    // 按novelId缓存查询结果
    private final ConcurrentMap<String, QueryCache> cacheMap = new ConcurrentHashMap<>();
    
    /**
     * 查询缓存
     */
    public static class QueryCache {
        private String themeResult;
        private String characterResult;
        private String knowledgeResult;
        
        public Optional<String> getThemeResult() {
            return Optional.ofNullable(themeResult);
        }
        
        public void setThemeResult(String themeResult) {
            this.themeResult = themeResult;
        }
        
        public Optional<String> getCharacterResult() {
            return Optional.ofNullable(characterResult);
        }
        
        public void setCharacterResult(String characterResult) {
            this.characterResult = characterResult;
        }
        
        public Optional<String> getKnowledgeResult() {
            return Optional.ofNullable(knowledgeResult);
        }
        
        public void setKnowledgeResult(String knowledgeResult) {
            this.knowledgeResult = knowledgeResult;
        }
        
        public boolean isComplete() {
            return themeResult != null && characterResult != null && knowledgeResult != null;
        }
    }
    
    /**
     * 获取或创建缓存
     */
    public QueryCache getOrCreateCache(String novelId) {
        return cacheMap.computeIfAbsent(novelId, k -> new QueryCache());
    }
    
    /**
     * 获取缓存
     */
    public Optional<QueryCache> getCache(String novelId) {
        return Optional.ofNullable(cacheMap.get(novelId));
    }
    
    /**
     * 清除缓存
     */
    public void clearCache(String novelId) {
        cacheMap.remove(novelId);
    }
    
    /**
     * 检查是否已缓存主题查询结果
     */
    public boolean hasThemeResult(String novelId) {
        return getCache(novelId)
            .map(QueryCache::getThemeResult)
            .map(Optional::isPresent)
            .orElse(false);
    }
    
    /**
     * 检查是否已缓存角色查询结果
     */
    public boolean hasCharacterResult(String novelId) {
        return getCache(novelId)
            .map(QueryCache::getCharacterResult)
            .map(Optional::isPresent)
            .orElse(false);
    }
    
    /**
     * 检查是否已缓存知识库查询结果
     */
    public boolean hasKnowledgeResult(String novelId) {
        return getCache(novelId)
            .map(QueryCache::getKnowledgeResult)
            .map(Optional::isPresent)
            .orElse(false);
    }
}
