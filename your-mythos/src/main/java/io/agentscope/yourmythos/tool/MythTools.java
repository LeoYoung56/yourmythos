package io.agentscope.yourmythos.tool;

import io.agentscope.core.tool.Tool;
import io.agentscope.core.tool.ToolParam;
import io.agentscope.core.message.ToolResultBlock;
import io.agentscope.core.message.TextBlock;
import io.agentscope.yourmythos.service.NovelThemeService;
import reactor.core.publisher.Mono;

/**
 * MythAgent的工具集
 * 用于管理小说的母题和核心问题
 */
public class MythTools {
    
    private final NovelThemeService themeService;
    private final String novelId;
    
    public MythTools(NovelThemeService themeService, String novelId) {
        this.themeService = themeService;
        this.novelId = novelId;
    }
    
    @Tool(name = "define_theme", description = "定义小说的母题。支持设置作用范围：GLOBAL（全文）或 CHAPTER（仅本章）。章节母题仅对当前章节有效，下一章将不再生效。")
    public Mono<ToolResultBlock> defineTheme(
            @ToolParam(name = "theme", description = "核心母题，例如：'权力是否必然腐蚀善意'、'信任与背叛'", required = true) String theme,
            @ToolParam(name = "coreQuestion", description = "反复回访的问题句，例如：'当你拥有改变世界的能力，你还能否保持善良？'", required = true) String coreQuestion,
            @ToolParam(name = "themeDescription", description = "母题详细描述（可选）") String themeDescription,
            @ToolParam(name = "scope", description = "母题范围：GLOBAL 或 CHAPTER，默认为 GLOBAL") String scope,
            @ToolParam(name = "chapterNumber", description = "如果是章节母题，请提供章节号") Integer chapterNumber) {
        
        try {
            io.agentscope.yourmythos.model.NovelTheme.ThemeScope themeScope = 
                "CHAPTER".equalsIgnoreCase(scope) ? io.agentscope.yourmythos.model.NovelTheme.ThemeScope.CHAPTER : io.agentscope.yourmythos.model.NovelTheme.ThemeScope.GLOBAL;
            
            var saved = themeService.addTheme(novelId, theme, coreQuestion, themeDescription, themeScope, chapterNumber);
            
            StringBuilder result = new StringBuilder();
            result.append("母题定义成功！\n\n");
            result.append("核心母题：").append(theme).append("\n");
            result.append("核心问题：").append(coreQuestion).append("\n");
            result.append("作用范围：").append(themeScope == io.agentscope.yourmythos.model.NovelTheme.ThemeScope.GLOBAL ? "全文" : "第 " + chapterNumber + " 章").append("\n");
            if (themeDescription != null) {
                result.append("详细描述：").append(themeDescription).append("\n");
            }
            result.append("\n");
            
            if (themeScope == io.agentscope.yourmythos.model.NovelTheme.ThemeScope.GLOBAL) {
                result.append("这个母题将在整个小说中反复回访，确保小说有深度和意义。\n");
            } else {
                result.append("这个母题仅对第 ").append(chapterNumber).append(" 章生效，用于增加本章的叙事张力。\n");
            }
            
            return Mono.just(ToolResultBlock.of(
                "define_theme",
                "define_theme",
                TextBlock.builder().text(result.toString()).build()
            ));
        } catch (Exception e) {
            return Mono.just(ToolResultBlock.of(
                "define_theme",
                "define_theme",
                TextBlock.builder().text("定义母题失败: " + e.getMessage()).build()
            ));
        }
    }
    
    @Tool(name = "get_themes", description = "获取当前生效的所有母题（包括全文母题和当前章节母题）")
    public Mono<ToolResultBlock> getThemes(
            @ToolParam(name = "chapterNumber", description = "当前章节号", required = true) Integer chapterNumber) {
        try {
            var themes = themeService.getActiveThemes(novelId, chapterNumber);
            if (themes.isEmpty()) {
                return Mono.just(ToolResultBlock.of(
                    "get_themes",
                    "get_themes",
                    TextBlock.builder().text("当前没有生效的母题。").build()
                ));
            }
            
            StringBuilder result = new StringBuilder();
            result.append("当前生效的母题：\n\n");
            for (var theme : themes) {
                result.append("--- ").append(theme.getScope() == io.agentscope.yourmythos.model.NovelTheme.ThemeScope.GLOBAL ? "[全文]" : "[第 " + theme.getChapterNumber() + " 章]").append(" ---\n");
                result.append("核心母题：").append(theme.getTheme()).append("\n");
                result.append("核心问题：").append(theme.getCoreQuestion()).append("\n");
                if (theme.getThemeDescription() != null) {
                    result.append("详细描述：").append(theme.getThemeDescription()).append("\n");
                }
                result.append("\n");
            }
            
            return Mono.just(ToolResultBlock.of(
                "get_themes",
                "get_themes",
                TextBlock.builder().text(result.toString()).build()
            ));
        } catch (Exception e) {
            return Mono.just(ToolResultBlock.of(
                "get_themes",
                "get_themes",
                TextBlock.builder().text("获取母题失败: " + e.getMessage()).build()
            ));
        }
    }
    
    @Tool(name = "check_theme_resonance", description = "检查章节内容是否呼应生效的母题")
    public Mono<ToolResultBlock> checkThemeResonance(
            @ToolParam(name = "chapterContent", description = "章节内容", required = true) String chapterContent,
            @ToolParam(name = "chapterNumber", description = "当前章节号", required = true) Integer chapterNumber) {
        
        try {
            var themes = themeService.getActiveThemes(novelId, chapterNumber);
            if (themes.isEmpty()) {
                return Mono.just(ToolResultBlock.of(
                    "check_theme_resonance",
                    "check_theme_resonance",
                    TextBlock.builder().text("小说尚未定义生效的母题，无法检查呼应").build()
                ));
            }
            
            StringBuilder analysis = new StringBuilder();
            analysis.append("母题呼应检查：\n\n");
            for (var theme : themes) {
                analysis.append("--- ").append(theme.getScope() == io.agentscope.yourmythos.model.NovelTheme.ThemeScope.GLOBAL ? "[全文]" : "[第 " + theme.getChapterNumber() + " 章]").append(" ---\n");
                analysis.append("核心母题：").append(theme.getTheme()).append("\n");
                analysis.append("核心问题：").append(theme.getCoreQuestion()).append("\n\n");
            }
            
            analysis.append("章节内容摘要：\n").append(chapterContent.substring(0, Math.min(500, chapterContent.length()))).append("...\n\n");
            
            analysis.append("请分析：\n");
            analysis.append("1. 章节内容是否以某种方式回应了上述核心问题？\n");
            analysis.append("2. 角色行为是否与这些母题相关？\n");
            analysis.append("3. 冲突是否体现了母题的核心？\n");
            analysis.append("4. 如何增强与母题的呼应？\n");
            
            return Mono.just(ToolResultBlock.of(
                "check_theme_resonance",
                "check_theme_resonance",
                TextBlock.builder().text(analysis.toString()).build()
            ));
        } catch (Exception e) {
            return Mono.just(ToolResultBlock.of(
                "check_theme_resonance",
                "check_theme_resonance",
                TextBlock.builder().text("检查母题呼应失败: " + e.getMessage()).build()
            ));
        }
    }
}
