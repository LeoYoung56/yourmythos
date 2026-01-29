package io.agentscope.yourmythos.tool;

import io.agentscope.core.tool.Tool;
import io.agentscope.core.tool.ToolParam;
import io.agentscope.core.message.ToolResultBlock;
import io.agentscope.core.message.TextBlock;
import io.agentscope.yourmythos.model.Chapter;
import io.agentscope.yourmythos.model.NovelCharacter;
import io.agentscope.yourmythos.service.ChapterService;
import io.agentscope.yourmythos.service.NovelKnowledgeService;
import io.agentscope.yourmythos.service.CharacterService;
import io.agentscope.yourmythos.service.CharacterEventService;
import io.agentscope.yourmythos.service.ContextService;
import io.agentscope.yourmythos.service.NovelThemeService;
import reactor.core.publisher.Mono;

/**
 * PlotAgent的工具集
 */
public class PlotTools {
    
    private final ChapterService chapterService;
    private final NovelKnowledgeService knowledgeService;
    private final CharacterService characterService;
    private final CharacterEventService eventService;
    private final ContextService contextService;
    private final NovelThemeService themeService;
    private final String novelId;
    
    public PlotTools(ChapterService chapterService, 
                     NovelKnowledgeService knowledgeService,
                     CharacterService characterService,
                     CharacterEventService eventService,
                     ContextService contextService,
                     NovelThemeService themeService,
                     String novelId) {
        this.chapterService = chapterService;
        this.knowledgeService = knowledgeService;
        this.characterService = characterService;
        this.eventService = eventService;
        this.contextService = contextService;
        this.themeService = themeService;
        this.novelId = novelId;
    }
    
    @Tool(name = "save_chapter", description = "保存章节内容")
    public Mono<ToolResultBlock> saveChapter(
            @ToolParam(name = "chapterNumber", description = "章节编号", required = true) Integer chapterNumber,
            @ToolParam(name = "title", description = "章节标题", required = true) String title,
            @ToolParam(name = "content", description = "章节内容", required = true) String content) {
        
        try {
            Chapter chapter = new Chapter();
            chapter.setChapterNumber(chapterNumber);
            chapter.setTitle(title);
            chapter.setContent(content);
            chapter.setStatus(Chapter.ChapterStatus.COMPLETED);
            
            Chapter saved = chapterService.create(novelId, chapter);
            
            // 标记当前章节生效的母题为已应用
            themeService.markThemesAsApplied(novelId, chapterNumber);
            
            return Mono.just(ToolResultBlock.of(
                "save_chapter",
                "save_chapter",
                TextBlock.builder()
                    .text("章节保存成功！第" + saved.getChapterNumber() + "章: " + saved.getTitle())
                    .build()
            ));
        } catch (Exception e) {
            return Mono.just(ToolResultBlock.of(
                "save_chapter",
                "save_chapter",
                TextBlock.builder().text("保存章节失败: " + e.getMessage()).build()
            ));
        }
    }
    
    @Tool(name = "rag_query", description = "RAG检索：查询之前生成的小说内容、角色信息、重大事件等，确保剧情连贯性")
    public Mono<ToolResultBlock> ragQuery(
            @ToolParam(name = "query", description = "查询内容，例如：'张三的角色设定'、'第一章发生了什么'、'重要事件'等", required = true) String query,
            @ToolParam(name = "limit", description = "返回结果数量限制（默认5）") Integer limit) {
        
        try {
            int resultLimit = limit != null ? limit : 5;
            String results = knowledgeService.retrieve(query, resultLimit);
            
            // 获取当前结构的规划信息（避免跑偏）
            String structureContext = contextService.getCurrentStructureContext(novelId);
            
            StringBuilder resultText = new StringBuilder();
            resultText.append("RAG检索结果：\n\n").append(results);
            if (structureContext != null && !structureContext.isEmpty()) {
                resultText.append("\n\n当前结构规划上下文（避免跑偏）：\n").append(structureContext);
            }
            
            return Mono.just(ToolResultBlock.of(
                "rag_query",
                "rag_query",
                TextBlock.builder()
                    .text(resultText.toString())
                    .build()
            ));
        } catch (Exception e) {
            return Mono.just(ToolResultBlock.of(
                "rag_query",
                "rag_query",
                TextBlock.builder().text("RAG检索失败: " + e.getMessage()).build()
            ));
        }
    }
    
    @Tool(name = "get_structure_context", description = "获取当前结构的规划上下文，包括各层级的目标，用于避免跑偏")
    public Mono<ToolResultBlock> getStructureContext() {
        try {
            String context = contextService.getCurrentStructureContext(novelId);
            
            if (context == null || context.isEmpty()) {
                return Mono.just(ToolResultBlock.of(
                    "get_structure_context",
                    "get_structure_context",
                    TextBlock.builder().text("当前没有结构规划上下文").build()
                ));
            }
            
            return Mono.just(ToolResultBlock.of(
                "get_structure_context",
                "get_structure_context",
                TextBlock.builder()
                    .text("当前结构规划上下文（避免跑偏）：\n\n" + context)
                    .build()
            ));
        } catch (Exception e) {
            return Mono.just(ToolResultBlock.of(
                "get_structure_context",
                "get_structure_context",
                TextBlock.builder().text("获取结构上下文失败: " + e.getMessage()).build()
            ));
        }
    }
    
    @Tool(name = "query_character_info", description = "查询角色详细信息，包括背景、属性、重大事件等")
    public Mono<ToolResultBlock> queryCharacterInfo(
            @ToolParam(name = "characterName", description = "角色姓名", required = true) String characterName) {
        
        try {
            var character = characterService.findByName(novelId, characterName);
            if (character.isEmpty()) {
                return Mono.just(ToolResultBlock.of(
                    "query_character_info",
                    "query_character_info",
                    TextBlock.builder().text("未找到角色: " + characterName).build()
                ));
            }
            
            NovelCharacter c = character.get();
            var events = eventService.findAllByCharacterId(c.getId());
            
            StringBuilder info = new StringBuilder();
            info.append("角色信息：").append(c.getName()).append("\n");
            info.append("ID: ").append(c.getId()).append("\n");
            if (c.getAge() != null) {
                info.append("年龄: ").append(c.getAge()).append("\n");
            }
            if (c.getMbtiType() != null) {
                info.append("MBTI: ").append(c.getMbtiType()).append("\n");
            }
            if (c.getBackground() != null) {
                info.append("背景: ").append(c.getBackground()).append("\n");
            }
            
            if (!events.isEmpty()) {
                info.append("\n重大事件（共").append(events.size()).append("条）：\n");
                for (var event : events) {
                    info.append("- ").append(event.getTitle());
                    if (event.getEventTime() != null) {
                        info.append(" (").append(event.getEventTime()).append(")");
                    }
                    info.append("\n");
                }
            }
            
            return Mono.just(ToolResultBlock.of(
                "query_character_info",
                "query_character_info",
                TextBlock.builder().text(info.toString()).build()
            ));
        } catch (Exception e) {
            return Mono.just(ToolResultBlock.of(
                "query_character_info",
                "query_character_info",
                TextBlock.builder().text("查询失败: " + e.getMessage()).build()
            ));
        }
    }
    
    @Tool(name = "get_timeline_summary", description = "获取小说时间线摘要，包括所有重大事件，用于确保剧情连贯性")
    public Mono<ToolResultBlock> getTimelineSummary() {
        try {
            var events = eventService.findTimelineEvents(novelId);
            
            if (events.isEmpty()) {
                return Mono.just(ToolResultBlock.of(
                    "get_timeline_summary",
                    "get_timeline_summary",
                    TextBlock.builder().text("时间线上暂无事件").build()
                ));
            }
            
            StringBuilder summary = new StringBuilder();
            summary.append("小说时间线摘要（共").append(events.size()).append("个重大事件）：\n\n");
            
            for (var event : events) {
                summary.append("[").append(event.getEventTime() != null ? event.getEventTime() : "时间未定").append("] ");
                summary.append(event.getCharacter().getName()).append(" - ");
                summary.append(event.getTitle()).append("\n");
                summary.append("  ").append(event.getDescription()).append("\n");
                if (event.getImportanceLevel() != null && event.getImportanceLevel() >= 8) {
                    summary.append("  ⭐ 重要事件\n");
                }
                summary.append("\n");
            }
            
            return Mono.just(ToolResultBlock.of(
                "get_timeline_summary",
                "get_timeline_summary",
                TextBlock.builder().text(summary.toString()).build()
            ));
        } catch (Exception e) {
            return Mono.just(ToolResultBlock.of(
                "get_timeline_summary",
                "get_timeline_summary",
                TextBlock.builder().text("获取时间线摘要失败: " + e.getMessage()).build()
            ));
        }
    }
    
}
