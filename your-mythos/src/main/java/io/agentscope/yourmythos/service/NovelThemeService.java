package io.agentscope.yourmythos.service;

import io.agentscope.yourmythos.model.Novel;
import io.agentscope.yourmythos.model.NovelTheme;
import io.agentscope.yourmythos.repository.NovelRepository;
import io.agentscope.yourmythos.repository.NovelThemeRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
public class NovelThemeService {
    
    @Autowired
    private NovelThemeRepository themeRepository;
    
    @Autowired
    private NovelRepository novelRepository;
    
    public List<NovelTheme> getThemesByNovelId(String novelId) {
        return themeRepository.findByNovel_Id(novelId);
    }

    /**
     * 获取小说的首选母题（第一个全局母题）
     * 用于向后兼容
     */
    public Optional<NovelTheme> getThemeByNovelId(String novelId) {
        return themeRepository.findByNovel_Id(novelId).stream()
            .filter(t -> t.getScope() == NovelTheme.ThemeScope.GLOBAL)
            .findFirst();
    }

    /**
     * 获取当前章节生效的母题：所有 GLOBAL 母题 + 当前章节的 CHAPTER 母题
     */
    public List<NovelTheme> getActiveThemes(String novelId, int chapterNumber) {
        return themeRepository.findByNovel_Id(novelId).stream()
            .filter(t -> t.getScope() == NovelTheme.ThemeScope.GLOBAL || 
                        (t.getScope() == NovelTheme.ThemeScope.CHAPTER && t.getChapterNumber() != null && t.getChapterNumber() == chapterNumber))
            .collect(Collectors.toList());
    }
    
    public Optional<NovelTheme> getThemeById(String id) {
        return themeRepository.findById(id);
    }
    
    @Transactional
    public NovelTheme addTheme(String novelId, String theme, String coreQuestion, String themeDescription, NovelTheme.ThemeScope scope, Integer chapterNumber) {
        Novel novel = novelRepository.findById(novelId)
            .orElseThrow(() -> new RuntimeException("Novel not found: " + novelId));
        
        NovelTheme novelTheme = new NovelTheme();
        novelTheme.setNovel(novel);
        novelTheme.setTheme(theme);
        novelTheme.setCoreQuestion(coreQuestion);
        novelTheme.setThemeDescription(themeDescription);
        novelTheme.setScope(scope != null ? scope : NovelTheme.ThemeScope.GLOBAL);
        novelTheme.setChapterNumber(chapterNumber);
        novelTheme.setIsApplied(false);
        
        return themeRepository.save(novelTheme);
    }
    
    @Transactional
    public NovelTheme updateTheme(String id, String theme, String coreQuestion, String themeDescription, NovelTheme.ThemeScope scope, Integer chapterNumber) {
        NovelTheme existing = themeRepository.findById(id)
            .orElseThrow(() -> new RuntimeException("Theme not found: " + id));
        
        if (Boolean.TRUE.equals(existing.getIsApplied())) {
            throw new RuntimeException("Cannot update an applied theme");
        }

        existing.setTheme(theme);
        existing.setCoreQuestion(coreQuestion);
        existing.setThemeDescription(themeDescription);
        if (scope != null) {
            existing.setScope(scope);
        }
        existing.setChapterNumber(chapterNumber);
        
        return themeRepository.save(existing);
    }
    
    @Transactional
    public void deleteTheme(String id) {
        NovelTheme existing = themeRepository.findById(id)
            .orElseThrow(() -> new RuntimeException("Theme not found: " + id));

        if (Boolean.TRUE.equals(existing.getIsApplied())) {
            throw new RuntimeException("Cannot delete an applied theme");
        }

        if (existing.getScope() == NovelTheme.ThemeScope.GLOBAL) {
            long globalCount = themeRepository.findByNovel_Id(existing.getNovel().getId()).stream()
                .filter(t -> t.getScope() == NovelTheme.ThemeScope.GLOBAL)
                .count();
            if (globalCount <= 1) {
                throw new RuntimeException("At least one global theme must remain");
            }
        }

        themeRepository.deleteById(id);
    }

    @Transactional
    public void markThemesAsApplied(String novelId, int chapterNumber) {
        List<NovelTheme> activeThemes = getActiveThemes(novelId, chapterNumber);
        for (NovelTheme theme : activeThemes) {
            theme.setIsApplied(true);
        }
        themeRepository.saveAll(activeThemes);
    }
}
