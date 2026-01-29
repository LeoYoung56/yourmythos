package io.agentscope.yourmythos.service;

import io.agentscope.yourmythos.model.MetadataDefinition;
import io.agentscope.yourmythos.model.Novel;
import io.agentscope.yourmythos.model.NovelWorldview;
import io.agentscope.yourmythos.repository.MetadataDefinitionRepository;
import io.agentscope.yourmythos.repository.NovelRepository;
import io.agentscope.yourmythos.repository.NovelWorldviewRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * 世界观服务
 * 管理小说的世界观元信息
 */
@Service
public class WorldviewService {
    
    @Autowired
    private NovelWorldviewRepository worldviewRepository;
    
    @Autowired
    private NovelRepository novelRepository;

    @Autowired
    private MetadataDefinitionRepository metadataRepository;

    @Autowired
    private NovelThemeService themeService;
    
    /**
     * 获取或创建世界观
     */
    @Transactional
    public NovelWorldview getOrCreateWorldview(String novelId) {
        Optional<NovelWorldview> existing = worldviewRepository.findByNovel_Id(novelId);
        if (existing.isPresent()) {
            return existing.get();
        }
        
        Novel novel = novelRepository.findById(novelId)
            .orElseThrow(() -> new RuntimeException("Novel not found: " + novelId));
        
        NovelWorldview worldview = new NovelWorldview();
        worldview.setNovel(novel);
        // 使用小说类型作为默认世界类型，如果未指定则默认为"realistic"
        worldview.setWorldType(novel.getGenre() != null ? novel.getGenre() : "realistic");
        worldview.setIsLocked(false);
        
        return worldviewRepository.save(worldview);
    }
    
    /**
     * 更新世界观（如果未锁定）
     */
    @Transactional
    public NovelWorldview updateWorldview(String novelId, String worldType, String timePeriod,
                                          String geography, String magicSystem, String technologyLevel,
                                          String socialStructure, String culture, String history, String rules) {
        NovelWorldview worldview = getOrCreateWorldview(novelId);
        
        if (worldview.getIsLocked()) {
            throw new IllegalStateException("Worldview is locked and cannot be modified");
        }
        
        if (worldType != null) worldview.setWorldType(worldType);
        if (timePeriod != null) worldview.setTimePeriod(timePeriod);
        if (geography != null) worldview.setGeography(geography);
        if (magicSystem != null) worldview.setMagicSystem(magicSystem);
        if (technologyLevel != null) worldview.setTechnologyLevel(technologyLevel);
        if (socialStructure != null) worldview.setSocialStructure(socialStructure);
        if (culture != null) worldview.setCulture(culture);
        if (history != null) worldview.setHistory(history);
        if (rules != null) worldview.setRules(rules);
        
        return worldviewRepository.save(worldview);
    }
    
    /**
     * 锁定世界观（确认后不应随意改变）
     * 同时将MetadataDefinition中的内容同步到NovelWorldview中
     */
    @Transactional
    public NovelWorldview lockWorldview(String novelId) {
        NovelWorldview worldview = getOrCreateWorldview(novelId);
        
        // 同步元信息定义
        List<MetadataDefinition> definitions = metadataRepository.findByNovel_IdAndMetadataType(
            novelId, MetadataDefinition.MetadataType.WORLDVIEW);
        
        for (MetadataDefinition def : definitions) {
            String key = def.getMetadataKey();
            String value = def.getFinalValue();
            
            if (key.endsWith(".worldType")) worldview.setWorldType(value);
            else if (key.endsWith(".timePeriod")) worldview.setTimePeriod(value);
            else if (key.endsWith(".geography")) worldview.setGeography(value);
            else if (key.endsWith(".magicSystem")) worldview.setMagicSystem(value);
            else if (key.endsWith(".technologyLevel")) worldview.setTechnologyLevel(value);
            else if (key.endsWith(".socialStructure")) worldview.setSocialStructure(value);
            else if (key.endsWith(".culture")) worldview.setCulture(value);
            else if (key.endsWith(".history")) worldview.setHistory(value);
            else if (key.endsWith(".rules")) worldview.setRules(value);
            else if (key.endsWith(".theme")) {
                // 如果是母题，同时也同步到NovelTheme实体中
                syncTheme(novelId, value);
            }
        }
        
        worldview.setIsLocked(true);
        return worldviewRepository.save(worldview);
    }

    /**
     * 将元信息中的母题字符串同步到NovelTheme实体
     * 简单的解析逻辑，尝试提取：母题、核心问题、详细描述
     */
    private void syncTheme(String novelId, String themeContent) {
        if (themeContent == null || themeContent.trim().isEmpty()) return;

        // 检查是否已经存在该小说的母题，避免重复
        if (!themeService.getThemesByNovelId(novelId).isEmpty()) return;

        String theme = "核心母题";
        String coreQuestion = "核心问题是什么？";
        String description = themeContent;

        try {
            // 增强解析逻辑：尝试匹配不同的标题格式
            String[] lines = themeContent.split("\n");
            for (String line : lines) {
                String cleanLine = line.trim().replaceAll("^[*#\\s\\d.]+", "");
                int colonIndex = cleanLine.indexOf(":");
                if (colonIndex == -1) colonIndex = cleanLine.indexOf("：");
                
                String content = colonIndex != -1 ? cleanLine.substring(colonIndex + 1).trim() : cleanLine;
                
                if (cleanLine.contains("核心母题") || cleanLine.startsWith("母题")) {
                    if (!content.isEmpty()) theme = content;
                } else if (cleanLine.contains("核心问题") || cleanLine.startsWith("问题")) {
                    if (!content.isEmpty()) coreQuestion = content;
                } else if (cleanLine.contains("详细描述") || cleanLine.startsWith("描述")) {
                    if (!content.isEmpty()) description = content;
                }
            }
        } catch (Exception e) {
            // 解析失败则使用原始内容作为描述
        }

        // 确保字段不为空以满足数据库约束
        if (theme.isEmpty()) theme = "未命名母题";
        if (coreQuestion.isEmpty()) coreQuestion = "待定义核心问题";

        themeService.addTheme(novelId, theme, coreQuestion, description, io.agentscope.yourmythos.model.NovelTheme.ThemeScope.GLOBAL, null);
    }
    
    /**
     * 获取世界观
     */
    public Optional<NovelWorldview> getWorldview(String novelId) {
        return worldviewRepository.findByNovel_Id(novelId);
    }
}
