package io.agentscope.yourmythos.web.controller;

import io.agentscope.core.ReActAgent;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.MsgRole;
import io.agentscope.core.message.TextBlock;
import io.agentscope.yourmythos.agent.MetaAgent;
import io.agentscope.yourmythos.model.MetadataDefinition;
import io.agentscope.yourmythos.model.Novel;
import io.agentscope.yourmythos.dto.MetadataGenerationResponse;
import io.agentscope.yourmythos.model.NovelTheme;
import io.agentscope.yourmythos.model.NovelWorldview;
import io.agentscope.yourmythos.service.MetadataDefinitionService;
import io.agentscope.yourmythos.service.NovelService;
import io.agentscope.yourmythos.service.NovelThemeService;
import io.agentscope.yourmythos.service.WorldviewService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 元信息定义Controller
 * 处理元信息的定义、确认、锁定等操作
 * 支持AI生成和人类输入
 */
@RestController
@RequestMapping("/api/metadata")
public class MetadataController {
    
    @Autowired
    private MetadataDefinitionService metadataService;
    
    @Autowired
    private WorldviewService worldviewService;
    
    @Autowired
    private NovelService novelService;
    
    @Autowired
    private MetaAgent metaAgent;
    
    @Autowired
    private NovelThemeService themeService;
    
    /**
     * AI生成元信息（世界观相关）
     * 基于小说的基本信息（标题、类型、描述）生成世界观内容
     * 
     * 如果不指定field，则一次性生成所有字段（worldType, geography, socialStructure, culture, rules, theme）
     * 如果指定field，则生成该字段，但会参考其他已存在的字段信息，避免冲突
     */
    @PostMapping("/{novelId}/generate")
    public ResponseEntity<Map<String, Object>> generateMetadata(
            @PathVariable String novelId,
            @RequestBody Map<String, Object> request) {
        try {
            String field = (String) request.get("field"); // 字段名：worldType, geography, socialStructure, culture, rules, theme，如果为null则生成所有
            
            // 获取小说的基本信息
            Novel novel = novelService.getNovelById(novelId)
                .orElseThrow(() -> new RuntimeException("Novel not found: " + novelId));
            
            // 获取已存在的世界观信息
            NovelWorldview existingWorldview = worldviewService.getOrCreateWorldview(novelId);
            List<MetadataDefinition> existingDefinitions = metadataService.getDefinitions(novelId);
            List<NovelTheme> existingThemes = themeService.getThemesByNovelId(novelId);
            
            // 构建已存在字段的上下文信息
            Map<String, String> existingFields = buildExistingFieldsContext(
                existingWorldview, existingDefinitions, existingThemes);
            
            // 如果field为空，生成所有字段
            if (field == null || field.trim().isEmpty()) {
                return generateAllFields(novelId, novel, existingFields);
            } else {
                // 生成单个字段，但包含其他字段的上下文
                return generateSingleField(novelId, novel, field, existingFields);
            }
        } catch (Exception e) {
            e.printStackTrace();
            return ResponseEntity.badRequest().build();
        }
    }
    
    /**
     * 构建已存在字段的上下文信息
     */
    private Map<String, String> buildExistingFieldsContext(
            NovelWorldview worldview, 
            List<MetadataDefinition> definitions,
            List<NovelTheme> themes) {
        Map<String, String> context = new HashMap<>();
        
        // 从世界观实体中获取
        if (worldview.getWorldType() != null && !worldview.getWorldType().isEmpty()) {
            context.put("worldType", worldview.getWorldType());
        }
        if (worldview.getGeography() != null && !worldview.getGeography().isEmpty()) {
            context.put("geography", worldview.getGeography());
        }
        if (worldview.getSocialStructure() != null && !worldview.getSocialStructure().isEmpty()) {
            context.put("socialStructure", worldview.getSocialStructure());
        }
        if (worldview.getCulture() != null && !worldview.getCulture().isEmpty()) {
            context.put("culture", worldview.getCulture());
        }
        if (worldview.getRules() != null && !worldview.getRules().isEmpty()) {
            context.put("rules", worldview.getRules());
        }
        
        // 从元信息定义中获取（优先级更高，因为可能是最新生成的）
        for (MetadataDefinition def : definitions) {
            String key = def.getMetadataKey();
            String value = def.getFinalValue();
            if (value != null && !value.isEmpty()) {
                if (key.endsWith(".worldType")) context.put("worldType", value);
                else if (key.endsWith(".geography")) context.put("geography", value);
                else if (key.endsWith(".socialStructure")) context.put("socialStructure", value);
                else if (key.endsWith(".culture")) context.put("culture", value);
                else if (key.endsWith(".rules")) context.put("rules", value);
            }
        }
        
        // 从母题中获取
        if (!themes.isEmpty()) {
            NovelTheme globalTheme = themes.stream()
                .filter(t -> t.getScope() == NovelTheme.ThemeScope.GLOBAL)
                .findFirst()
                .orElse(themes.get(0));
            if (globalTheme != null) {
                StringBuilder themeContent = new StringBuilder();
                themeContent.append("核心母题：").append(globalTheme.getTheme()).append("\n");
                themeContent.append("核心问题：").append(globalTheme.getCoreQuestion()).append("\n");
                if (globalTheme.getThemeDescription() != null && !globalTheme.getThemeDescription().isEmpty()) {
                    themeContent.append("详细描述：").append(globalTheme.getThemeDescription());
                }
                context.put("theme", themeContent.toString());
            }
        }
        
        return context;
    }
    
    /**
     * 生成所有字段
     */
    private ResponseEntity<Map<String, Object>> generateAllFields(
            String novelId, Novel novel, Map<String, String> existingFields) {
        StringBuilder promptBuilder = new StringBuilder();
        promptBuilder.append("请为以下小说一次性生成完整的世界观设定。\n\n");
        promptBuilder.append("**小说基本信息：**\n");
        promptBuilder.append("- 标题：").append(novel.getTitle()).append("\n");
        if (novel.getGenre() != null && !novel.getGenre().isEmpty()) {
            promptBuilder.append("- 类型：").append(novel.getGenre()).append("\n");
        }
        if (novel.getDescription() != null && !novel.getDescription().isEmpty()) {
            promptBuilder.append("- 描述：").append(novel.getDescription()).append("\n");
        }
        promptBuilder.append("\n");
        
        // 如果有已存在的字段，告知AI参考这些信息
        if (!existingFields.isEmpty()) {
            promptBuilder.append("**已存在的设定（请保持一致性，不要冲突）：**\n");
            if (existingFields.containsKey("worldType")) {
                promptBuilder.append("- 世界类型：").append(existingFields.get("worldType")).append("\n");
            }
            if (existingFields.containsKey("geography")) {
                promptBuilder.append("- 地理设定：").append(existingFields.get("geography")).append("\n");
            }
            if (existingFields.containsKey("socialStructure")) {
                promptBuilder.append("- 社会结构：").append(existingFields.get("socialStructure")).append("\n");
            }
            if (existingFields.containsKey("culture")) {
                promptBuilder.append("- 文化设定：").append(existingFields.get("culture")).append("\n");
            }
            if (existingFields.containsKey("rules")) {
                promptBuilder.append("- 世界规则：").append(existingFields.get("rules")).append("\n");
            }
            if (existingFields.containsKey("theme")) {
                promptBuilder.append("- 小说母题：").append(existingFields.get("theme")).append("\n");
            }
            promptBuilder.append("\n");
        }
        
        promptBuilder.append("**需要生成的内容（请一次性生成所有字段）：**\n");
        promptBuilder.append("1. worldType（世界类型）：如fantasy奇幻、sci_fi科幻、realistic现实主义、historical历史等\n");
        promptBuilder.append("2. geography（地理设定）：世界的地理环境、地形、气候、主要地区等\n");
        promptBuilder.append("3. socialStructure（社会结构）：社会的组织结构、等级制度、权力分配等\n");
        promptBuilder.append("4. culture（文化设定）：文化背景、价值观、习俗、传统等\n");
        promptBuilder.append("5. rules（世界规则）：不可违反的约束、基本法则、特殊规则等\n");
        promptBuilder.append("6. theme（小说母题）：包含theme（核心母题词组）、coreQuestion（核心问题句）、description（详细描述）\n\n");
        promptBuilder.append("**重要要求：**\n");
        promptBuilder.append("1. 请使用JSON格式输出，字段名使用英文（worldType, geography, socialStructure, culture, rules, theme）\n");
        promptBuilder.append("2. theme字段是一个对象，包含theme、coreQuestion、description三个子字段\n");
        promptBuilder.append("3. 所有字段的值应该是纯文本，不要包含markdown格式\n");
        promptBuilder.append("4. 确保各字段之间逻辑一致，不要互相冲突\n");
        promptBuilder.append("5. 如果某个字段已存在，请基于现有内容进行完善或保持一致\n");
        promptBuilder.append("6. 直接输出JSON，不要有任何说明性文字");
        
        // 调用MetaAgent处理文本生成，使用结构化输出
        ReActAgent agent = metaAgent.createAgent(novelId);
        Msg userMsg = Msg.builder()
            .name("User")
            .role(MsgRole.USER)
            .content(TextBlock.builder().text(promptBuilder.toString()).build())
            .build();
        
        // 使用结构化输出
        Msg responseMsg = agent.call(userMsg, MetadataGenerationResponse.class).block();
        
        if (responseMsg == null) {
            return ResponseEntity.badRequest().build();
        }
        
        // 提取结构化数据
        MetadataGenerationResponse response = responseMsg.getStructuredData(MetadataGenerationResponse.class);
        
        if (response == null) {
            // 如果结构化输出失败，尝试从文本中解析
            String textContent = responseMsg.getTextContent();
            if (textContent == null || textContent.trim().isEmpty()) {
                return ResponseEntity.badRequest().build();
            }
            // 这里可以添加JSON解析逻辑作为fallback
            return ResponseEntity.badRequest().build();
        }
        
        // 构建响应
        Map<String, Object> result = new HashMap<>();
        result.put("worldType", response.getWorldType());
        result.put("geography", response.getGeography());
        result.put("socialStructure", response.getSocialStructure());
        result.put("culture", response.getCulture());
        result.put("rules", response.getRules());
        if (response.getTheme() != null) {
            Map<String, String> themeMap = new HashMap<>();
            themeMap.put("theme", response.getTheme().getTheme());
            themeMap.put("coreQuestion", response.getTheme().getCoreQuestion());
            themeMap.put("description", response.getTheme().getDescription());
            result.put("theme", themeMap);
        }
        result.put("novelId", novelId);
        
        return ResponseEntity.ok(result);
    }
    
    /**
     * 生成单个字段
     */
    private ResponseEntity<Map<String, Object>> generateSingleField(
            String novelId, Novel novel, String field, Map<String, String> existingFields) {
        // 构建基于基本信息的prompt
        StringBuilder promptBuilder = new StringBuilder();
        promptBuilder.append("请为以下小说生成设定。\n\n");
        promptBuilder.append("**小说基本信息：**\n");
        promptBuilder.append("- 标题：").append(novel.getTitle()).append("\n");
        if (novel.getGenre() != null && !novel.getGenre().isEmpty()) {
            promptBuilder.append("- 类型：").append(novel.getGenre()).append("\n");
        }
        if (novel.getDescription() != null && !novel.getDescription().isEmpty()) {
            promptBuilder.append("- 描述：").append(novel.getDescription()).append("\n");
        }
        promptBuilder.append("\n");
        
        // 添加其他已存在字段的上下文，确保一致性
        if (!existingFields.isEmpty()) {
            promptBuilder.append("**已存在的其他设定（请确保新生成的内容与这些设定保持一致，不要冲突）：**\n");
            for (Map.Entry<String, String> entry : existingFields.entrySet()) {
                if (!entry.getKey().equals(field)) { // 排除当前要生成的字段
                    String fieldName = getFieldDisplayName(entry.getKey());
                    promptBuilder.append("- ").append(fieldName).append("：").append(entry.getValue()).append("\n");
                }
            }
            promptBuilder.append("\n");
        }
        
        // 根据字段类型生成不同的prompt
        String fieldPrompt = "";
        String fieldName = "";
        switch (field) {
            case "worldType":
                fieldPrompt = "请生成世界类型（如：fantasy奇幻、sci_fi科幻、realistic现实主义、historical历史等），并简要说明为什么适合这个小说。";
                fieldName = "世界类型";
                break;
            case "geography":
                fieldPrompt = "请生成地理设定，包括世界的地理环境、地形、气候、主要地区等。要符合小说的类型和主题，并与已存在的其他设定保持一致。";
                fieldName = "地理设定";
                break;
            case "socialStructure":
                fieldPrompt = "请生成社会结构，包括社会的组织结构、等级制度、权力分配等。要符合小说的类型和主题，并与已存在的其他设定保持一致。";
                fieldName = "社会结构";
                break;
            case "culture":
                fieldPrompt = "请生成文化设定，包括文化背景、价值观、习俗、传统等。要符合小说的类型和主题，并与已存在的其他设定保持一致。";
                fieldName = "文化设定";
                break;
            case "rules":
                fieldPrompt = "请生成世界规则，包括不可违反的约束、基本法则、特殊规则等。要符合小说的类型和主题，并与已存在的其他设定保持一致。";
                fieldName = "世界规则";
                break;
            case "theme":
                fieldPrompt = "请生成小说母题。母题是小说探讨的核心人类问题。你需要生成：1. 核心母题（简洁的词组，如'权力与腐蚀'）；2. 核心问题（一个反复回访的问题句，如'当你拥有绝对权力，你是否还能保持初心？'）；3. 详细描述（阐述母题的文学深度）。";
                fieldName = "小说母题";
                break;
            default:
                return ResponseEntity.badRequest().build();
        }
        
        promptBuilder.append("**需要生成的内容：**").append(fieldName).append("\n");
        promptBuilder.append(fieldPrompt).append("\n\n");
        promptBuilder.append("**重要要求：**\n");
        promptBuilder.append("1. 请直接输出生成的内容，不要包含任何说明性文字（如\"看起来\"、\"请允许我\"、\"以上就是\"等）\n");
        if (!"theme".equals(field)) {
            promptBuilder.append("2. 不要使用markdown格式（如**世界类型**、**地理设定**等标题）\n");
        } else {
            promptBuilder.append("2. 使用结构化格式输出母题、问题和描述。\n");
        }
        promptBuilder.append("3. 只输出实际的内容，直接开始描述，不要有任何前缀或后缀\n");
        promptBuilder.append("4. 输出应该是纯文本格式，清晰、简洁、完整\n");
        promptBuilder.append("5. 确保与已存在的其他设定保持一致，不要产生冲突");
        
        // 调用MetaAgent处理文本生成（MetaAgent整合了原WorldviewAgent和MythAgent的功能）
        ReActAgent agent = metaAgent.createAgent(novelId);
        Msg userMsg = Msg.builder()
            .name("User")
            .role(MsgRole.USER)
            .content(TextBlock.builder().text(promptBuilder.toString()).build())
            .build();
        
        // 调用Agent生成
        Msg response = agent.call(userMsg).block();
        String generatedValue = response != null ? response.getTextContent() : "";
        
        if (!"theme".equals(field)) {
            // 清理和提取生成的内容
            generatedValue = extractStructuredContent(generatedValue, field, fieldName);
        }
        
        // 构建响应
        Map<String, Object> result = new HashMap<>();
        result.put("field", field);
        result.put("value", generatedValue);
        result.put("novelId", novelId);
        
        return ResponseEntity.ok(result);
    }
    
    /**
     * 获取字段的显示名称
     */
    private String getFieldDisplayName(String field) {
        switch (field) {
            case "worldType": return "世界类型";
            case "geography": return "地理设定";
            case "socialStructure": return "社会结构";
            case "culture": return "文化设定";
            case "rules": return "世界规则";
            case "theme": return "小说母题";
            default: return field;
        }
    }

    /**
     * 母题管理接口
     */
    @GetMapping("/{novelId}/themes")
    public ResponseEntity<List<NovelTheme>> getThemes(@PathVariable String novelId) {
        return ResponseEntity.ok(themeService.getThemesByNovelId(novelId));
    }

    @PostMapping("/{novelId}/themes")
    public ResponseEntity<NovelTheme> addTheme(@PathVariable String novelId, @RequestBody Map<String, Object> request) {
        String theme = (String) request.get("theme");
        String coreQuestion = (String) request.get("coreQuestion");
        String description = (String) request.get("themeDescription");
        String scopeStr = (String) request.get("scope");
        Integer chapterNumber = (Integer) request.get("chapterNumber");

        NovelTheme.ThemeScope scope = "CHAPTER".equalsIgnoreCase(scopeStr) ? NovelTheme.ThemeScope.CHAPTER : NovelTheme.ThemeScope.GLOBAL;
        
        return ResponseEntity.ok(themeService.addTheme(novelId, theme, coreQuestion, description, scope, chapterNumber));
    }

    @PostMapping("/{novelId}/suggest-theme")
    public ResponseEntity<Map<String, Object>> suggestTheme(@PathVariable String novelId, @RequestBody Map<String, Object> request) {
        try {
            String context = (String) request.get("context");
            
            // 构建prompt让AI根据当前剧情建议一个变奏母题
            StringBuilder promptBuilder = new StringBuilder();
            promptBuilder.append("请根据小说的当前剧情，为接下来的章节建议一个'变奏母题'。\n\n");
            promptBuilder.append("**当前剧情摘要：**\n").append(context).append("\n\n");
            promptBuilder.append("变奏母题应该是核心母题在特定情境下的深化或侧重。请生成：\n");
            promptBuilder.append("1. 变奏母题名称（简洁词组）\n");
            promptBuilder.append("2. 本章核心问题（针对本章剧情的深刻提问）\n");
            promptBuilder.append("3. 建议理由（为什么本章适合探讨这个母题）\n\n");
            promptBuilder.append("请直接输出结构化内容，不要有其他废话。");

            ReActAgent agent = metaAgent.createAgent(novelId);
            Msg userMsg = Msg.builder()
                .name("User")
                .role(MsgRole.USER)
                .content(TextBlock.builder().text(promptBuilder.toString()).build())
                .build();
            
            Msg response = agent.call(userMsg).block();
            String text = response != null ? response.getTextContent() : "";
            
            Map<String, Object> result = new HashMap<>();
            result.put("suggestion", text);
            return ResponseEntity.ok(result);
        } catch (Exception e) {
            return ResponseEntity.badRequest().build();
        }
    }

    @PutMapping("/themes/{id}")
    public ResponseEntity<NovelTheme> updateTheme(@PathVariable String id, @RequestBody Map<String, Object> request) {
        String theme = (String) request.get("theme");
        String coreQuestion = (String) request.get("coreQuestion");
        String description = (String) request.get("themeDescription");
        String scopeStr = (String) request.get("scope");
        Integer chapterNumber = (Integer) request.get("chapterNumber");

        NovelTheme.ThemeScope scope = null;
        if (scopeStr != null) {
            scope = "CHAPTER".equalsIgnoreCase(scopeStr) ? NovelTheme.ThemeScope.CHAPTER : NovelTheme.ThemeScope.GLOBAL;
        }
        
        return ResponseEntity.ok(themeService.updateTheme(id, theme, coreQuestion, description, scope, chapterNumber));
    }

    @DeleteMapping("/themes/{id}")
    public ResponseEntity<Void> deleteTheme(@PathVariable String id) {
        themeService.deleteTheme(id);
        return ResponseEntity.ok().build();
    }
    
    /**
     * 从AI响应中提取结构化内容
     * 移除chat风格的说明文字，提取实际内容
     */
    private String extractStructuredContent(String rawContent, String field, String fieldName) {
        if (rawContent == null || rawContent.trim().isEmpty()) {
            return "";
        }
        
        String content = rawContent.trim();
        
        // 1. 移除可能的引号
        if ((content.startsWith("\"") && content.endsWith("\"")) ||
            (content.startsWith("'") && content.endsWith("'"))) {
            content = content.substring(1, content.length() - 1).trim();
        }
        
        // 2. 优先尝试提取markdown格式中的对应字段内容
        // 例如：**地理设定**: ... 或 **地理设定**：...
        String markdownPattern = String.format("(?i)\\*\\*%s\\*\\*[：:]\\s*(.*?)(?=\\*\\*|$)", 
            Pattern.quote(fieldName));
        Pattern pattern = Pattern.compile(markdownPattern, Pattern.DOTALL);
        Matcher matcher = pattern.matcher(content);
        if (matcher.find()) {
            String extracted = matcher.group(1).trim();
            // 移除markdown格式标记和列表标记
            extracted = extracted.replaceAll("^[-*]\\s+", "").trim();
            extracted = extracted.replaceAll("\\*\\*([^*]+)\\*\\*", "$1"); // 移除粗体标记
            // 移除结尾的说明文字
            extracted = removeSuffixText(extracted);
            if (!extracted.isEmpty()) {
                return extracted;
            }
        }
        
        // 3. 如果没有找到markdown格式，尝试提取纯文本内容
        // 移除常见的开头说明文字
        content = removePrefixText(content);
        
        // 4. 移除常见的结尾说明文字
        content = removeSuffixText(content);
        
        // 5. 移除markdown格式标记（如果还有残留）
        content = content.replaceAll("\\*\\*([^*]+)\\*\\*", "$1"); // 移除粗体标记
        content = content.replaceAll("^[-*]\\s+", ""); // 移除列表标记
        content = content.replaceAll("^#+\\s+", ""); // 移除标题标记
        
        // 6. 清理多余的空行和空白
        content = content.replaceAll("\n{3,}", "\n\n"); // 多个空行合并为两个
        content = content.trim();
        
        return content;
    }
    
    /**
     * 移除开头的说明文字
     */
    private String removePrefixText(String content) {
        String[] skipPrefixes = {
            "看起来", "请允许我", "根据", "基于", "以下是", "下面", 
            "让我", "我来", "我将", "现在", "接下来", "请允许", 
            "好的", "明白了", "理解了", "没问题"
        };
        
        for (String prefix : skipPrefixes) {
            if (content.startsWith(prefix)) {
                // 找到第一个句号、问号、感叹号或换行后的内容
                int dotIndex = content.indexOf('。');
                int questionIndex = content.indexOf('？');
                int exclamationIndex = content.indexOf('！');
                int newlineIndex = content.indexOf('\n');
                
                int startIndex = content.length();
                if (dotIndex > 0) startIndex = Math.min(startIndex, dotIndex + 1);
                if (questionIndex > 0) startIndex = Math.min(startIndex, questionIndex + 1);
                if (exclamationIndex > 0) startIndex = Math.min(startIndex, exclamationIndex + 1);
                if (newlineIndex > 0) startIndex = Math.min(startIndex, newlineIndex + 1);
                
                if (startIndex < content.length()) {
                    content = content.substring(startIndex).trim();
                }
                break;
            }
        }
        
        return content;
    }
    
    /**
     * 移除结尾的说明文字
     */
    private String removeSuffixText(String content) {
        String[] skipSuffixes = {
            "以上就是", "以上就是根据", "希望这能够", "如果还有", 
            "请随时告诉我", "如果还有其他", "如果还需要", "希望这",
            "以上就是根据你的要求", "如果还有其他部分", "如果还需要定义",
            "请随时告诉我", "希望这能够帮助你"
        };
        
        for (String suffix : skipSuffixes) {
            int index = content.indexOf(suffix);
            if (index > 0) {
                // 确保不是在句子中间
                if (index > content.length() / 2) { // 只在后半部分才移除
                    content = content.substring(0, index).trim();
                    break;
                }
            }
        }
        
        return content;
    }
    
    /**
     * 人类输入元信息
     */
    @PostMapping("/{novelId}/input")
    public ResponseEntity<MetadataDefinition> inputMetadata(
            @PathVariable String novelId,
            @RequestBody Map<String, Object> request) {
        try {
            String type = (String) request.get("type");
            String key = (String) request.get("key");
            String value = (String) request.get("value");
            
            MetadataDefinition.MetadataType metadataType = MetadataDefinition.MetadataType.valueOf(type);
            
            MetadataDefinition definition = metadataService.createHumanInput(novelId, metadataType, key, value);
            return ResponseEntity.ok(definition);
        } catch (Exception e) {
            return ResponseEntity.badRequest().build();
        }
    }
    
    /**
     * AI建议，人类可修改
     */
    @PostMapping("/{novelId}/suggest")
    public ResponseEntity<MetadataDefinition> suggestMetadata(
            @PathVariable String novelId,
            @RequestBody Map<String, Object> request) {
        try {
            String type = (String) request.get("type");
            String key = (String) request.get("key");
            // TODO: prompt参数预留用于AI生成的提示
            // String prompt = (String) request.get("prompt");
            
            MetadataDefinition.MetadataType metadataType = MetadataDefinition.MetadataType.valueOf(type);
            
            // TODO: 这里应该调用AI生成，简化处理
            String aiValue = "AI建议的值（需要实际调用AI）";
            
            MetadataDefinition definition = metadataService.createAiSuggested(novelId, metadataType, key, aiValue);
            return ResponseEntity.ok(definition);
        } catch (Exception e) {
            return ResponseEntity.badRequest().build();
        }
    }
    
    /**
     * 修改AI建议（人类输入）
     */
    @PutMapping("/{definitionId}/modify")
    public ResponseEntity<MetadataDefinition> modifyMetadata(
            @PathVariable String definitionId,
            @RequestBody Map<String, Object> request) {
        try {
            String humanValue = (String) request.get("value");
            MetadataDefinition definition = metadataService.updateWithHumanInput(definitionId, humanValue);
            return ResponseEntity.ok(definition);
        } catch (Exception e) {
            return ResponseEntity.badRequest().build();
        }
    }
    
    /**
     * 确认元信息
     */
    @PostMapping("/{definitionId}/confirm")
    public ResponseEntity<MetadataDefinition> confirmMetadata(@PathVariable String definitionId) {
        try {
            MetadataDefinition definition = metadataService.confirmDefinition(definitionId);
            return ResponseEntity.ok(definition);
        } catch (Exception e) {
            return ResponseEntity.badRequest().build();
        }
    }
    
    /**
     * 锁定元信息
     */
    @PostMapping("/{definitionId}/lock")
    public ResponseEntity<MetadataDefinition> lockMetadata(@PathVariable String definitionId) {
        try {
            MetadataDefinition definition = metadataService.lockDefinition(definitionId);
            return ResponseEntity.ok(definition);
        } catch (Exception e) {
            return ResponseEntity.badRequest().build();
        }
    }
    
    /**
     * 获取元信息定义
     */
    @GetMapping("/{novelId}/definitions")
    public ResponseEntity<List<MetadataDefinition>> getDefinitions(@PathVariable String novelId) {
        return ResponseEntity.ok(metadataService.getDefinitions(novelId));
    }
    
    /**
     * 获取已锁定的元信息定义
     */
    @GetMapping("/{novelId}/locked")
    public ResponseEntity<List<MetadataDefinition>> getLockedDefinitions(@PathVariable String novelId) {
        return ResponseEntity.ok(metadataService.getLockedDefinitions(novelId));
    }
    
    /**
     * 确认并锁定世界观
     */
    @PostMapping("/{novelId}/worldview/confirm")
    public ResponseEntity<NovelWorldview> confirmWorldview(@PathVariable String novelId) {
        try {
            NovelWorldview worldview = worldviewService.lockWorldview(novelId);
            return ResponseEntity.ok(worldview);
        } catch (Exception e) {
            return ResponseEntity.badRequest().build();
        }
    }
    
    /**
     * 获取世界观（如果不存在则自动创建）
     */
    @GetMapping("/{novelId}/worldview")
    public ResponseEntity<NovelWorldview> getWorldview(@PathVariable String novelId) {
        // 如果世界观不存在，自动创建一个空的世界观
        NovelWorldview worldview = worldviewService.getOrCreateWorldview(novelId);
        return ResponseEntity.ok(worldview);
    }
}
