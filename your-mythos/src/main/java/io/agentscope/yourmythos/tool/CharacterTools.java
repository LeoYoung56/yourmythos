package io.agentscope.yourmythos.tool;

import io.agentscope.core.tool.Tool;
import io.agentscope.core.tool.ToolParam;
import io.agentscope.core.message.ToolResultBlock;
import io.agentscope.core.message.TextBlock;
import io.agentscope.yourmythos.model.NovelCharacter;
import io.agentscope.yourmythos.model.CharacterEvent;
import io.agentscope.yourmythos.service.CharacterService;
import io.agentscope.yourmythos.service.CharacterEventService;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.Map;

/**
 * CharacterAgent的工具集
 */
public class CharacterTools {
    
    private final CharacterService characterService;
    private final CharacterEventService eventService;
    private final String novelId;
    
    public CharacterTools(CharacterService characterService, CharacterEventService eventService, String novelId) {
        this.characterService = characterService;
        this.eventService = eventService;
        this.novelId = novelId;
    }
    
    @Tool(name = "create_character", description = "创建新角色")
    public Mono<ToolResultBlock> createCharacter(
            @ToolParam(name = "name", description = "角色姓名", required = true) String name,
            @ToolParam(name = "age", description = "年龄") Integer age,
            @ToolParam(name = "mbtiType", description = "MBTI类型") String mbtiType,
            @ToolParam(name = "background", description = "背景故事") String background,
            @ToolParam(name = "attributes", description = "角色属性（JSON格式）") Map<String, String> attributes) {
        
        try {
            NovelCharacter character = new NovelCharacter();
            character.setName(name);
            character.setAge(age);
            character.setMbtiType(mbtiType);
            character.setBackground(background);
            if (attributes != null) {
                character.setAttributes(attributes);
            }
            
            NovelCharacter saved = characterService.create(novelId, character);
            
            return Mono.just(ToolResultBlock.of(
                "create_character",
                "create_character",
                TextBlock.builder()
                    .text("角色创建成功！ID: " + saved.getId() + ", 姓名: " + saved.getName())
                    .build()
            ));
        } catch (Exception e) {
            return Mono.just(ToolResultBlock.of(
                "create_character",
                "create_character",
                TextBlock.builder().text("创建角色失败: " + e.getMessage()).build()
            ));
        }
    }
    
    @Tool(name = "query_character", description = "查询角色信息")
    public Mono<ToolResultBlock> queryCharacter(
            @ToolParam(name = "characterId", description = "角色ID") String characterId,
            @ToolParam(name = "name", description = "角色姓名") String name) {
        
        try {
            NovelCharacter character = null;
            if (characterId != null) {
                character = characterService.findById(characterId).orElse(null);
            } else if (name != null) {
                character = characterService.findByName(novelId, name).orElse(null);
            }
            
            if (character == null) {
                return Mono.just(ToolResultBlock.of(
                    "query_character",
                    "query_character",
                    TextBlock.builder().text("未找到角色").build()
                ));
            }
            
            StringBuilder info = new StringBuilder();
            info.append("角色信息：\n");
            info.append("ID: ").append(character.getId()).append("\n");
            info.append("姓名: ").append(character.getName()).append("\n");
            if (character.getAge() != null) {
                info.append("年龄: ").append(character.getAge()).append("\n");
            }
            if (character.getMbtiType() != null) {
                info.append("MBTI: ").append(character.getMbtiType()).append("\n");
            }
            if (character.getBackground() != null) {
                info.append("背景: ").append(character.getBackground()).append("\n");
            }
            
            return Mono.just(ToolResultBlock.of(
                "query_character",
                "query_character",
                TextBlock.builder().text(info.toString()).build()
            ));
        } catch (Exception e) {
            return Mono.just(ToolResultBlock.of(
                "query_character",
                "query_character",
                TextBlock.builder().text("查询失败: " + e.getMessage()).build()
            ));
        }
    }
    
    @Tool(name = "add_character_event", description = "为角色添加重大事件")
    public Mono<ToolResultBlock> addCharacterEvent(
            @ToolParam(name = "characterId", description = "角色ID", required = true) String characterId,
            @ToolParam(name = "title", description = "事件标题", required = true) String title,
            @ToolParam(name = "description", description = "事件描述", required = true) String description,
            @ToolParam(name = "eventTime", description = "事件发生时间（小说内时间线）") String eventTime,
            @ToolParam(name = "eventType", description = "事件类型：BIRTH, DEATH, MEETING, CONFLICT, ACHIEVEMENT等") String eventType,
            @ToolParam(name = "relatedCharacters", description = "相关角色ID列表（逗号分隔）") String relatedCharacters,
            @ToolParam(name = "relatedChapters", description = "相关章节ID列表（逗号分隔）") String relatedChapters,
            @ToolParam(name = "importanceLevel", description = "重要性等级（1-10）") Integer importanceLevel) {
        
        try {
            CharacterEvent event = new CharacterEvent();
            event.setTitle(title);
            event.setDescription(description);
            event.setEventTime(eventTime);
            event.setEventType(eventType);
            event.setRelatedCharacters(relatedCharacters);
            event.setRelatedChapters(relatedChapters);
            event.setImportanceLevel(importanceLevel != null ? importanceLevel : 5);
            
            CharacterEvent saved = eventService.create(novelId, characterId, event);
            
            return Mono.just(ToolResultBlock.of(
                "add_character_event",
                "add_character_event",
                TextBlock.builder()
                    .text("角色重大事件添加成功！事件ID: " + saved.getId() + ", 标题: " + saved.getTitle())
                    .build()
            ));
        } catch (Exception e) {
            return Mono.just(ToolResultBlock.of(
                "add_character_event",
                "add_character_event",
                TextBlock.builder().text("添加事件失败: " + e.getMessage()).build()
            ));
        }
    }
    
    @Tool(name = "query_character_events", description = "查询角色的重大事件")
    public Mono<ToolResultBlock> queryCharacterEvents(
            @ToolParam(name = "characterId", description = "角色ID") String characterId,
            @ToolParam(name = "eventType", description = "事件类型筛选") String eventType) {
        
        try {
            List<CharacterEvent> events;
            if (characterId != null) {
                events = eventService.findAllByCharacterId(characterId);
            } else {
                events = eventService.findAllByNovelId(novelId);
            }
            
            if (events.isEmpty()) {
                return Mono.just(ToolResultBlock.of(
                    "query_character_events",
                    "query_character_events",
                    TextBlock.builder().text("未找到相关事件").build()
                ));
            }
            
            // 如果指定了事件类型，进行筛选
            if (eventType != null && !eventType.isEmpty()) {
                events = events.stream()
                    .filter(e -> eventType.equalsIgnoreCase(e.getEventType()))
                    .toList();
            }
            
            StringBuilder info = new StringBuilder();
            info.append("角色重大事件列表（共").append(events.size()).append("条）：\n\n");
            for (CharacterEvent event : events) {
                info.append("【").append(event.getTitle()).append("】\n");
                info.append("时间: ").append(event.getEventTime() != null ? event.getEventTime() : "未指定").append("\n");
                info.append("类型: ").append(event.getEventType() != null ? event.getEventType() : "未分类").append("\n");
                info.append("重要性: ").append(event.getImportanceLevel() != null ? event.getImportanceLevel() : "未评级").append("\n");
                info.append("描述: ").append(event.getDescription()).append("\n");
                if (event.getRelatedCharacters() != null && !event.getRelatedCharacters().isEmpty()) {
                    info.append("相关角色: ").append(event.getRelatedCharacters()).append("\n");
                }
                info.append("\n");
            }
            
            return Mono.just(ToolResultBlock.of(
                "query_character_events",
                "query_character_events",
                TextBlock.builder().text(info.toString()).build()
            ));
        } catch (Exception e) {
            return Mono.just(ToolResultBlock.of(
                "query_character_events",
                "query_character_events",
                TextBlock.builder().text("查询失败: " + e.getMessage()).build()
            ));
        }
    }
    
    @Tool(name = "get_timeline_events", description = "获取小说时间线上的所有重大事件（按时间顺序）")
    public Mono<ToolResultBlock> getTimelineEvents() {
        try {
            List<CharacterEvent> events = eventService.findTimelineEvents(novelId);
            
            if (events.isEmpty()) {
                return Mono.just(ToolResultBlock.of(
                    "get_timeline_events",
                    "get_timeline_events",
                    TextBlock.builder().text("时间线上暂无事件").build()
                ));
            }
            
            StringBuilder info = new StringBuilder();
            info.append("小说时间线重大事件（共").append(events.size()).append("条）：\n\n");
            for (CharacterEvent event : events) {
                info.append("[").append(event.getEventTime() != null ? event.getEventTime() : "时间未定").append("] ");
                info.append(event.getCharacter().getName()).append(" - ");
                info.append(event.getTitle()).append("\n");
                info.append("   ").append(event.getDescription()).append("\n");
                if (event.getImportanceLevel() != null && event.getImportanceLevel() >= 8) {
                    info.append("   ⭐ 重要事件\n");
                }
                info.append("\n");
            }
            
            return Mono.just(ToolResultBlock.of(
                "get_timeline_events",
                "get_timeline_events",
                TextBlock.builder().text(info.toString()).build()
            ));
        } catch (Exception e) {
            return Mono.just(ToolResultBlock.of(
                "get_timeline_events",
                "get_timeline_events",
                TextBlock.builder().text("查询失败: " + e.getMessage()).build()
            ));
        }
    }
    
    @Tool(name = "create_growth_arc", description = "为角色创建成长曲线，定义角色的成长轨迹和阶段")
    public Mono<ToolResultBlock> createGrowthArc(
            @ToolParam(name = "characterId", description = "角色ID", required = true) String characterId,
            @ToolParam(name = "arcType", description = "成长曲线类型：HERO_JOURNEY（英雄之旅）、REDEMPTION（救赎）、TRAGEDY（悲剧）、COMEDY（喜剧）、TRANSFORMATION（转变）", required = true) String arcType,
            @ToolParam(name = "initialStage", description = "初始阶段：BEGINNING（开始）、DEVELOPMENT（发展）、CLIMAX（高潮）、RESOLUTION（解决）", required = true) String initialStage) {
        
        try {
            StringBuilder result = new StringBuilder();
            result.append("创建成长曲线：\n\n");
            result.append("角色ID：").append(characterId).append("\n");
            result.append("成长曲线类型：").append(arcType).append("\n");
            result.append("初始阶段：").append(initialStage).append("\n\n");
            
            result.append("成长曲线说明：\n");
            switch (arcType.toUpperCase()) {
                case "HERO_JOURNEY":
                    result.append("英雄之旅：角色从平凡到英雄的成长过程\n");
                    result.append("阶段：平凡世界 → 冒险召唤 → 考验 → 磨难 → 奖赏 → 回归\n");
                    break;
                case "REDEMPTION":
                    result.append("救赎曲线：角色从错误到救赎的转变\n");
                    result.append("阶段：错误 → 觉醒 → 挣扎 → 救赎 → 和解\n");
                    break;
                case "TRAGEDY":
                    result.append("悲剧曲线：角色从高位到毁灭的过程\n");
                    result.append("阶段：高位 → 错误 → 下降 → 毁灭\n");
                    break;
                case "COMEDY":
                    result.append("喜剧曲线：角色从困境到幸福的转变\n");
                    result.append("阶段：困境 → 误解 → 混乱 → 解决 → 幸福\n");
                    break;
                case "TRANSFORMATION":
                    result.append("转变曲线：角色的根本性转变\n");
                    result.append("阶段：旧状态 → 触发 → 转变 → 新状态\n");
                    break;
            }
            
            result.append("\n请根据成长曲线类型规划角色的发展。");
            
            return Mono.just(ToolResultBlock.of(
                "create_growth_arc",
                "create_growth_arc",
                TextBlock.builder().text(result.toString()).build()
            ));
        } catch (Exception e) {
            return Mono.just(ToolResultBlock.of(
                "create_growth_arc",
                "create_growth_arc",
                TextBlock.builder().text("创建成长曲线失败: " + e.getMessage()).build()
            ));
        }
    }
    
    @Tool(name = "update_growth_stage", description = "更新角色的成长阶段和进度")
    public Mono<ToolResultBlock> updateGrowthStage(
            @ToolParam(name = "characterId", description = "角色ID", required = true) String characterId,
            @ToolParam(name = "stage", description = "当前阶段：BEGINNING、DEVELOPMENT、CLIMAX、RESOLUTION", required = true) String stage,
            @ToolParam(name = "stageProgress", description = "阶段进度（0-100）", required = true) Integer stageProgress,
            @ToolParam(name = "growthDescription", description = "成长描述") String growthDescription,
            @ToolParam(name = "chapterNumber", description = "当前章节编号") Integer chapterNumber) {
        
        try {
            StringBuilder result = new StringBuilder();
            result.append("更新成长阶段：\n\n");
            result.append("角色ID：").append(characterId).append("\n");
            result.append("当前阶段：").append(stage).append("\n");
            result.append("阶段进度：").append(stageProgress).append("%\n");
            
            if (chapterNumber != null) {
                result.append("章节编号：第").append(chapterNumber).append("章\n");
            }
            
            if (growthDescription != null) {
                result.append("成长描述：").append(growthDescription).append("\n");
            }
            
            result.append("\n阶段说明：\n");
            switch (stage.toUpperCase()) {
                case "BEGINNING":
                    result.append("开始阶段：角色处于初始状态，建立基础设定\n");
                    break;
                case "DEVELOPMENT":
                    result.append("发展阶段：角色面临挑战，逐步成长\n");
                    break;
                case "CLIMAX":
                    result.append("高潮阶段：角色面临最大挑战，成长达到顶点\n");
                    break;
                case "RESOLUTION":
                    result.append("解决阶段：角色完成成长，达到新状态\n");
                    break;
            }
            
            return Mono.just(ToolResultBlock.of(
                "update_growth_stage",
                "update_growth_stage",
                TextBlock.builder().text(result.toString()).build()
            ));
        } catch (Exception e) {
            return Mono.just(ToolResultBlock.of(
                "update_growth_stage",
                "update_growth_stage",
                TextBlock.builder().text("更新成长阶段失败: " + e.getMessage()).build()
            ));
        }
    }
    
    @Tool(name = "generate_character_voice", description = "生成角色的独特语言风格，包括用词习惯、说话方式、口头禅等")
    public Mono<ToolResultBlock> generateCharacterVoice(
            @ToolParam(name = "characterId", description = "角色ID", required = true) String characterId,
            @ToolParam(name = "context", description = "场景上下文（对话场景、情绪状态等）") String context) {
        
        try {
            StringBuilder prompt = new StringBuilder();
            prompt.append("请为以下角色生成独特的语言风格：\n\n");
            prompt.append("角色ID：").append(characterId).append("\n");
            
            if (context != null) {
                prompt.append("场景上下文：").append(context).append("\n");
            }
            
            prompt.append("\n请考虑以下方面：\n");
            prompt.append("1. **用词习惯**：正式/随意、文雅/粗俗、简洁/冗长\n");
            prompt.append("2. **说话方式**：直接/委婉、自信/犹豫、幽默/严肃\n");
            prompt.append("3. **口头禅**：角色常用的短语或表达方式\n");
            prompt.append("4. **语法特点**：句子长度、句式结构、标点使用\n");
            prompt.append("5. **情绪表达**：如何表达愤怒、喜悦、悲伤等情绪\n");
            prompt.append("6. **文化背景**：方言、俚语、文化特色表达\n");
            prompt.append("7. **角色身份**：根据角色的身份、年龄、背景调整语言风格\n");
            prompt.append("8. **MBTI类型**：根据角色的MBTI类型调整语言特点\n\n");
            
            prompt.append("请生成具体的语言风格描述和示例对话。");
            
            return Mono.just(ToolResultBlock.of(
                "generate_character_voice",
                "generate_character_voice",
                TextBlock.builder().text(prompt.toString()).build()
            ));
        } catch (Exception e) {
            return Mono.just(ToolResultBlock.of(
                "generate_character_voice",
                "generate_character_voice",
                TextBlock.builder().text("生成角色语言风格失败: " + e.getMessage()).build()
            ));
        }
    }
    
    @Tool(name = "generate_psychological_description", description = "生成符合角色性格的心理描写，体现角色的内心世界")
    public Mono<ToolResultBlock> generatePsychologicalDescription(
            @ToolParam(name = "characterId", description = "角色ID", required = true) String characterId,
            @ToolParam(name = "scene", description = "场景描述（当前发生的事件、环境等）", required = true) String scene,
            @ToolParam(name = "emotion", description = "目标情绪（如：愤怒、恐惧、喜悦、悲伤等）") String emotion) {
        
        try {
            StringBuilder prompt = new StringBuilder();
            prompt.append("请为以下角色生成心理描写：\n\n");
            prompt.append("角色ID：").append(characterId).append("\n");
            prompt.append("场景：").append(scene).append("\n");
            
            if (emotion != null) {
                prompt.append("目标情绪：").append(emotion).append("\n");
            }
            
            prompt.append("\n心理描写要求：\n");
            prompt.append("1. **符合角色性格**：根据角色的MBTI类型和性格特征\n");
            prompt.append("2. **体现内心冲突**：如果有内心矛盾，要体现出来\n");
            prompt.append("3. **情绪层次**：不要单一情绪，要有层次和变化\n");
            prompt.append("4. **感官细节**：结合身体感受、记忆、联想等\n");
            prompt.append("5. **独特视角**：体现角色独特的思考方式和价值观\n");
            prompt.append("6. **成长体现**：如果角色处于成长阶段，体现成长的变化\n");
            prompt.append("7. **语言风格**：符合角色的语言风格特点\n\n");
            
            prompt.append("请生成具体的心理描写文本。");
            
            return Mono.just(ToolResultBlock.of(
                "generate_psychological_description",
                "generate_psychological_description",
                TextBlock.builder().text(prompt.toString()).build()
            ));
        } catch (Exception e) {
            return Mono.just(ToolResultBlock.of(
                "generate_psychological_description",
                "generate_psychological_description",
                TextBlock.builder().text("生成心理描写失败: " + e.getMessage()).build()
            ));
        }
    }
    
    @Tool(name = "set_character_depth", description = "设置角色的深度要素（desire/fear/false_belief），使角色鲜活且具有内在矛盾")
    public Mono<ToolResultBlock> setCharacterDepth(
            @ToolParam(name = "characterId", description = "角色ID", required = true) String characterId,
            @ToolParam(name = "desire", description = "角色的核心欲望（想要什么），例如：'想要被认可'、'想要保护所爱的人'", required = true) String desire,
            @ToolParam(name = "fear", description = "角色的核心恐惧（害怕什么），例如：'害怕暴露自己的软弱'、'害怕失去控制'", required = true) String fear,
            @ToolParam(name = "falseBelief", description = "角色的错误信念（需要被打破的认知），例如：'力量才能带来尊重'、'只有完美才值得被爱'", required = true) String falseBelief,
            @ToolParam(name = "arcStage", description = "成长弧线阶段：未觉察/觉察/挣扎/转变/整合（默认：未觉察）") String arcStage) {
        
        try {
            var characterOpt = characterService.findById(characterId);
            if (characterOpt.isEmpty()) {
                return Mono.just(ToolResultBlock.of(
                    "set_character_depth",
                    "set_character_depth",
                    TextBlock.builder().text("未找到角色: " + characterId).build()
                ));
            }
            
            var character = characterOpt.get();
            character.setDesire(desire);
            character.setFear(fear);
            character.setFalseBelief(falseBelief);
            character.setArcStage(arcStage != null ? arcStage : "未觉察");
            
            characterService.update(characterId, character);
            
            StringBuilder result = new StringBuilder();
            result.append("角色深度要素设置成功！\n\n");
            result.append("角色：").append(character.getName()).append("\n");
            result.append("核心欲望：").append(desire).append("\n");
            result.append("核心恐惧：").append(fear).append("\n");
            result.append("错误信念：").append(falseBelief).append("\n");
            result.append("成长阶段：").append(character.getArcStage()).append("\n\n");
            
            result.append("内在矛盾分析：\n");
            result.append("- 欲望与恐惧的张力：角色想要").append(desire).append("，但害怕").append(fear).append("\n");
            result.append("- 错误信念的限制：").append(falseBelief).append("阻碍角色实现欲望\n");
            result.append("- 成长潜力：角色需要在故事中打破错误信念，实现成长\n");
            
            return Mono.just(ToolResultBlock.of(
                "set_character_depth",
                "set_character_depth",
                TextBlock.builder().text(result.toString()).build()
            ));
        } catch (Exception e) {
            return Mono.just(ToolResultBlock.of(
                "set_character_depth",
                "set_character_depth",
                TextBlock.builder().text("设置角色深度失败: " + e.getMessage()).build()
            ));
        }
    }
    
    @Tool(name = "analyze_character_psychology", description = "分析角色在当前情境下的心理状态和行为倾向，基于desire/fear/false_belief")
    public Mono<ToolResultBlock> analyzeCharacterPsychology(
            @ToolParam(name = "characterId", description = "角色ID", required = true) String characterId,
            @ToolParam(name = "situation", description = "当前情境描述", required = true) String situation) {
        
        try {
            var characterOpt = characterService.findById(characterId);
            if (characterOpt.isEmpty()) {
                return Mono.just(ToolResultBlock.of(
                    "analyze_character_psychology",
                    "analyze_character_psychology",
                    TextBlock.builder().text("未找到角色: " + characterId).build()
                ));
            }
            
            var character = characterOpt.get();
            
            StringBuilder analysis = new StringBuilder();
            analysis.append("角色心理分析：\n\n");
            analysis.append("角色：").append(character.getName()).append("\n");
            analysis.append("情境：").append(situation).append("\n\n");
            
            if (character.getDesire() != null) {
                analysis.append("核心欲望：").append(character.getDesire()).append("\n");
                analysis.append("- 在此情境下，角色想要：").append(character.getDesire()).append("\n");
            }
            
            if (character.getFear() != null) {
                analysis.append("核心恐惧：").append(character.getFear()).append("\n");
                analysis.append("- 在此情境下，角色害怕：").append(character.getFear()).append("\n");
            }
            
            if (character.getFalseBelief() != null) {
                analysis.append("错误信念：").append(character.getFalseBelief()).append("\n");
                analysis.append("- 此信念如何影响角色在此情境下的行为：").append(character.getFalseBelief()).append("\n");
            }
            
            analysis.append("\n行为预测：\n");
            analysis.append("基于角色的欲望、恐惧和错误信念，分析角色在此情境下：\n");
            analysis.append("1. 会不会做这件事？\n");
            analysis.append("2. 内心是否产生变化？\n");
            analysis.append("3. 会如何应对冲突？\n");
            analysis.append("4. 错误信念如何影响决策？\n");
            
            return Mono.just(ToolResultBlock.of(
                "analyze_character_psychology",
                "analyze_character_psychology",
                TextBlock.builder().text(analysis.toString()).build()
            ));
        } catch (Exception e) {
            return Mono.just(ToolResultBlock.of(
                "analyze_character_psychology",
                "analyze_character_psychology",
                TextBlock.builder().text("分析角色心理失败: " + e.getMessage()).build()
            ));
        }
    }
    
    @Tool(name = "update_arc_stage", description = "更新角色的成长弧线阶段，反映角色的成长变化")
    public Mono<ToolResultBlock> updateArcStage(
            @ToolParam(name = "characterId", description = "角色ID", required = true) String characterId,
            @ToolParam(name = "newStage", description = "新的成长阶段：未觉察/觉察/挣扎/转变/整合", required = true) String newStage,
            @ToolParam(name = "triggerEvent", description = "触发阶段变化的事件描述") String triggerEvent) {
        
        try {
            var characterOpt = characterService.findById(characterId);
            if (characterOpt.isEmpty()) {
                return Mono.just(ToolResultBlock.of(
                    "update_arc_stage",
                    "update_arc_stage",
                    TextBlock.builder().text("未找到角色: " + characterId).build()
                ));
            }
            
            var character = characterOpt.get();
            String oldStage = character.getArcStage() != null ? character.getArcStage() : "未觉察";
            character.setArcStage(newStage);
            
            characterService.update(characterId, character);
            
            StringBuilder result = new StringBuilder();
            result.append("成长阶段更新成功！\n\n");
            result.append("角色：").append(character.getName()).append("\n");
            result.append("原阶段：").append(oldStage).append("\n");
            result.append("新阶段：").append(newStage).append("\n");
            
            if (triggerEvent != null) {
                result.append("触发事件：").append(triggerEvent).append("\n");
            }
            
            result.append("\n阶段说明：\n");
            switch (newStage) {
                case "未觉察":
                    result.append("角色尚未意识到自己的错误信念，行为受其限制\n");
                    break;
                case "觉察":
                    result.append("角色开始意识到问题，但尚未改变\n");
                    break;
                case "挣扎":
                    result.append("角色试图改变，但受到错误信念的阻碍\n");
                    break;
                case "转变":
                    result.append("角色打破错误信念，实现突破\n");
                    break;
                case "整合":
                    result.append("角色整合新的理解，完成成长\n");
                    break;
            }
            
            return Mono.just(ToolResultBlock.of(
                "update_arc_stage",
                "update_arc_stage",
                TextBlock.builder().text(result.toString()).build()
            ));
        } catch (Exception e) {
            return Mono.just(ToolResultBlock.of(
                "update_arc_stage",
                "update_arc_stage",
                TextBlock.builder().text("更新成长阶段失败: " + e.getMessage()).build()
            ));
        }
    }
    
    /**
     * 设计对话，考虑角色声线、潜台词、目的
     */
    @Tool(name = "design_dialogue", description = "设计对话，考虑角色的独特声线（词汇、句式、说话习惯）、潜台词（表面意思下的真实含义）、对话目的（推进剧情、揭示角色、创造冲突）。")
    public Mono<ToolResultBlock> designDialogue(
            @ToolParam(name = "characterName", description = "说话角色名称", required = true) String characterName,
            @ToolParam(name = "dialoguePurpose", description = "对话目的：PLOT（推进剧情）、CHARACTER（揭示角色）、CONFLICT（创造冲突）、INFO（提供信息）", required = true) String dialoguePurpose,
            @ToolParam(name = "surfaceText", description = "表面文本：角色实际说的话", required = true) String surfaceText,
            @ToolParam(name = "subtext", description = "潜台词：角色真正想表达的意思（隐藏在表面文本下）") String subtext,
            @ToolParam(name = "context", description = "对话上下文：场景、前文、角色关系等") String context,
            @ToolParam(name = "voiceNotes", description = "角色声线特点：词汇选择、句式、说话习惯等") String voiceNotes) {
        
        try {
            var characterOpt = characterService.findByName(novelId, characterName);
            if (characterOpt.isEmpty()) {
                return Mono.just(ToolResultBlock.of(
                    "design_dialogue",
                    "design_dialogue",
                    TextBlock.builder().text("未找到角色: " + characterName).build()
                ));
            }
            
            NovelCharacter character = characterOpt.get();
            StringBuilder result = new StringBuilder();
            result.append("对话设计：\n\n");
            result.append("**角色**: ").append(characterName);
            if (character.getMbtiType() != null) {
                result.append(" (").append(character.getMbtiType()).append(")");
            }
            result.append("\n");
            result.append("**对话目的**: ").append(dialoguePurpose).append("\n");
            result.append("**表面文本**: \"").append(surfaceText).append("\"\n");
            
            if (subtext != null && !subtext.isEmpty()) {
                result.append("**潜台词**: ").append(subtext).append("\n");
            } else {
                result.append("**潜台词**: ⚠ 未指定，建议添加潜台词增加深度\n");
            }
            
            if (voiceNotes != null && !voiceNotes.isEmpty()) {
                result.append("**声线特点**: ").append(voiceNotes).append("\n");
            }
            
            if (context != null && !context.isEmpty()) {
                result.append("**上下文**: ").append(context).append("\n");
            }
            
            result.append("\n**检查清单**:\n");
            result.append("- [✓] 对话有明确目的\n");
            result.append("- [").append(subtext != null && !subtext.isEmpty() ? "✓" : " ").append("] 包含潜台词\n");
            result.append("- [").append(voiceNotes != null ? "✓" : " ").append("] 体现角色声线\n");
            result.append("- [✓] 推进剧情或揭示角色\n");
            
            result.append("\n**建议**: ");
            if (subtext == null || subtext.isEmpty()) {
                result.append("添加潜台词，让对话更有深度。");
            } else {
                result.append("对话设计良好，符合角色声线并服务于故事目的。");
            }
            
            return Mono.just(ToolResultBlock.of(
                "design_dialogue",
                "design_dialogue",
                TextBlock.builder().text(result.toString()).build()
            ));
        } catch (Exception e) {
            return Mono.just(ToolResultBlock.of(
                "design_dialogue",
                "design_dialogue",
                TextBlock.builder().text("设计对话失败: " + e.getMessage()).build()
            ));
        }
    }
    
    /**
     * 检查对话质量
     */
    @Tool(name = "check_dialogue_quality", description = "检查对话质量，确保有目的、有潜台词、角色声线独特、推进剧情、避免信息堆砌。")
    public Mono<ToolResultBlock> checkDialogueQuality(
            @ToolParam(name = "dialogueText", description = "对话文本", required = true) String dialogueText,
            @ToolParam(name = "characterName", description = "说话角色名称") String characterName,
            @ToolParam(name = "dialoguePurpose", description = "对话目的") String dialoguePurpose) {
        
        try {
            StringBuilder result = new StringBuilder();
            result.append("对话质量检查：\n\n");
            
            // 检查是否有潜台词（通过对比表面和深层含义）
            boolean hasSubtext = dialogueText.length() > 20 && 
                                 !dialogueText.matches(".*(直接|明确|清楚|显然|当然).*");
            
            // 检查是否推进剧情（包含动作、决定、冲突）
            boolean advancesPlot = dialogueText.matches(".*(要|必须|应该|决定|计划|行动|做|去|来).*") ||
                                   dialogueText.matches(".*(但是|然而|不过|可是|但是).*");
            
            // 检查是否揭示角色（包含情感、价值观、背景）
            boolean revealsCharacter = dialogueText.matches(".*(感觉|认为|相信|觉得|想|希望|害怕|担心).*");
            
            // 检查是否自然（避免过长、过于正式）
            boolean isNatural = dialogueText.length() <= 100 && 
                               !dialogueText.matches(".*(因此|所以|然而|但是|不过|可是).{3,}.*");
            
            result.append("**质量指标**:\n");
            result.append("- 潜台词: ").append(hasSubtext ? "✓" : "⚠").append("\n");
            result.append("- 推进剧情: ").append(advancesPlot ? "✓" : "⚠").append("\n");
            result.append("- 揭示角色: ").append(revealsCharacter ? "✓" : "⚠").append("\n");
            result.append("- 自然度: ").append(isNatural ? "✓" : "⚠").append("\n");
            
            // 检查信息堆砌
            boolean isInfoDump = dialogueText.matches(".*(你知道|记得|之前|当时|曾经).{10,}.*");
            if (isInfoDump) {
                result.append("- 信息堆砌: ⚠ 可能包含过多解释性信息\n");
            } else {
                result.append("- 信息堆砌: ✓ 避免信息堆砌\n");
            }
            
            result.append("\n**总体评估**: ");
            int score = 0;
            if (hasSubtext) score++;
            if (advancesPlot) score++;
            if (revealsCharacter) score++;
            if (isNatural) score++;
            if (!isInfoDump) score++;
            
            if (score >= 4) {
                result.append("质量良好\n");
            } else if (score >= 3) {
                result.append("质量中等，有改进空间\n");
            } else {
                result.append("需要改进\n");
            }
            
            result.append("\n**改进建议**:\n");
            if (!hasSubtext) {
                result.append("- 添加潜台词，让对话更有深度\n");
            }
            if (!advancesPlot && !revealsCharacter) {
                result.append("- 确保对话推进剧情或揭示角色\n");
            }
            if (!isNatural) {
                result.append("- 让对话更自然，避免过长或过于正式\n");
            }
            if (isInfoDump) {
                result.append("- 避免信息堆砌，通过行动和场景展示信息\n");
            }
            if (characterName == null || characterName.isEmpty()) {
                result.append("- 明确说话角色，确保声线一致\n");
            }
            
            return Mono.just(ToolResultBlock.of(
                "check_dialogue_quality",
                "check_dialogue_quality",
                TextBlock.builder().text(result.toString()).build()
            ));
        } catch (Exception e) {
            return Mono.just(ToolResultBlock.of(
                "check_dialogue_quality",
                "check_dialogue_quality",
                TextBlock.builder().text("检查对话质量失败: " + e.getMessage()).build()
            ));
        }
    }
}
