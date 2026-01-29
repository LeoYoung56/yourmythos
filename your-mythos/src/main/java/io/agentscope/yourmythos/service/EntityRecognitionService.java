package io.agentscope.yourmythos.service;

import io.agentscope.core.ReActAgent;
import io.agentscope.core.memory.InMemoryMemory;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.MsgRole;
import io.agentscope.core.message.TextBlock;
import io.agentscope.core.model.Model;
import io.agentscope.yourmythos.config.ModelConfig;
import io.agentscope.yourmythos.model.EntityReference;
import io.agentscope.yourmythos.model.NovelCharacter;
import io.agentscope.yourmythos.model.PlotChoice;
import io.agentscope.yourmythos.repository.PlotChoiceRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.*;
import java.util.regex.Pattern;

/**
 * 实体识别服务
 * 识别用户输入中的实体（人物、地点等）并建立关联
 */
@Service
public class EntityRecognitionService {
    
    @Autowired
    private ModelConfig.ModelFactory modelFactory;
    
    @Autowired
    private CharacterService characterService;
    
    @Autowired
    private PlotChoiceRepository plotChoiceRepository;
    
    @Autowired
    private KnowledgeGraphService knowledgeGraphService;
    
    /**
     * 识别用户输入中的实体
     */
    public Mono<List<EntityReference>> recognizeEntities(String novelId, String userInput, String plotChoiceId) {
        // 获取PlotChoice对象
        PlotChoice plotChoice = plotChoiceRepository.findById(plotChoiceId)
            .orElseThrow(() -> new RuntimeException("PlotChoice not found: " + plotChoiceId));
        
        // 使用LLM识别实体
        Mono<List<Map<String, String>>> entitiesMono = extractEntitiesWithLLM(userInput);
        return entitiesMono
            .flatMap(entities -> {
                if (entities.isEmpty()) {
                    return Mono.just(new ArrayList<EntityReference>());
                }
                
                List<Mono<EntityReference>> referenceMonos = new ArrayList<>();
                
                for (Map<String, String> entity : entities) {
                    String name = entity.get("name");
                    String type = entity.get("type");
                    
                    if (name == null || name.trim().isEmpty()) {
                        continue;
                    }
                    
                    // 匹配现有实体
                    Mono<EntityReference> referenceMono = matchEntity(novelId, name, type)
                        .map(ref -> {
                            EntityReference reference = new EntityReference();
                            reference.setPlotChoice(plotChoice);
                            reference.setMentionedName(name.trim());
                            reference.setEntityType(parseEntityType(type));
                            if (ref.containsKey("entityId") && ref.get("entityId") != null) {
                                reference.setMatchedEntityId(ref.get("entityId"));
                                reference.setMatchedEntityType(ref.get("entityType"));
                                reference.setConfidence(Double.parseDouble(ref.getOrDefault("confidence", "0.8")));
                                reference.setStatus(EntityReference.ReferenceStatus.MATCHED);
                            } else {
                                reference.setConfidence(0.0);
                                reference.setStatus(EntityReference.ReferenceStatus.UNMATCHED);
                            }
                            return reference;
                        });
                    
                    referenceMonos.add(referenceMono);
                }
                
                if (referenceMonos.isEmpty()) {
                    return Mono.just(new ArrayList<EntityReference>());
                }
                
                // 使用Flux合并多个Mono
                Flux<EntityReference> entityFlux = Flux.fromIterable(referenceMonos)
                    .flatMap(mono -> mono);
                
                return entityFlux
                    .collectList()
                    .doOnNext(references -> {
                        // 创建知识图谱节点和关系（副作用操作）
                        try {
                            for (EntityReference ref : references) {
                                // 创建节点
                                knowledgeGraphService.createNodeFromEntityReference(novelId, ref);
                            }
                            
                            // 创建关系（如果多个实体在同一上下文中）
                            if (references.size() > 1) {
                                knowledgeGraphService.createRelationshipsFromContext(novelId, references);
                            }
                        } catch (Exception e) {
                            // 记录错误但不中断流程
                            // 可以添加日志记录
                        }
                    });
            })
            .onErrorReturn(new ArrayList<EntityReference>());
    }
    
    /**
     * 使用LLM提取实体
     */
    private Mono<List<Map<String, String>>> extractEntitiesWithLLM(String userInput) {
        Model model = modelFactory.getModel("EntityRecognitionAgent", false, false);
        
        ReActAgent agent = ReActAgent.builder()
            .name("EntityExtractor")
            .sysPrompt("""
                你是一个实体识别专家。请从用户输入中提取所有实体（人物、地点、物品、组织等）。
                
                请以JSON格式返回结果，格式如下：
                [
                  {"name": "实体名称", "type": "CHARACTER/LOCATION/ITEM/ORGANIZATION/EVENT/OTHER"},
                  ...
                ]
                
                只返回JSON数组，不要有其他说明。
                """)
            .model(model)
            .memory(new InMemoryMemory())
            .maxIters(5)
            .build();
        
        String prompt = String.format("请从以下文本中提取所有实体：\n\n%s", userInput);
        
        Msg userMsg = Msg.builder()
            .name("User")
            .role(MsgRole.USER)
            .content(TextBlock.builder().text(prompt).build())
            .build();
        
        return agent.call(userMsg)
            .map(response -> {
                String text = response.getTextContent();
                return parseEntitiesFromJson(text);
            })
            .onErrorReturn(new ArrayList<>());
    }
    
    /**
     * 匹配现有实体
     */
    private Mono<Map<String, String>> matchEntity(String novelId, String mentionedName, String entityType) {
        EntityReference.EntityType type = parseEntityType(entityType);
        
        if (type == EntityReference.EntityType.CHARACTER) {
            // 匹配角色
            List<NovelCharacter> characters = characterService.findAllByNovelId(novelId);
            Optional<NovelCharacter> matched = characters.stream()
                .filter(c -> isNameMatch(c.getName(), mentionedName))
                .findFirst();
            
            if (matched.isPresent()) {
                Map<String, String> result = new HashMap<>();
                result.put("entityId", matched.get().getId());
                result.put("entityType", "CHARACTER");
                result.put("confidence", "0.9");
                return Mono.just(result);
            }
        }
        
        // TODO: 匹配地点、物品等其他实体类型
        
        // 未匹配到
        Map<String, String> result = new HashMap<>();
        result.put("confidence", "0.0");
        return Mono.just(result);
    }
    
    /**
     * 判断名称是否匹配（支持模糊匹配）
     */
    private boolean isNameMatch(String existingName, String mentionedName) {
        if (existingName == null || mentionedName == null) {
            return false;
        }
        
        // 完全匹配
        if (existingName.equals(mentionedName)) {
            return true;
        }
        
        // 包含匹配
        if (existingName.contains(mentionedName) || mentionedName.contains(existingName)) {
            return true;
        }
        
        // 去除空格和标点后匹配
        String cleanExisting = existingName.replaceAll("[\\s\\p{Punct}]", "");
        String cleanMentioned = mentionedName.replaceAll("[\\s\\p{Punct}]", "");
        if (cleanExisting.equalsIgnoreCase(cleanMentioned)) {
            return true;
        }
        
        return false;
    }
    
    /**
     * 解析实体类型
     */
    private EntityReference.EntityType parseEntityType(String type) {
        if (type == null) {
            return EntityReference.EntityType.OTHER;
        }
        
        try {
            return EntityReference.EntityType.valueOf(type.toUpperCase());
        } catch (IllegalArgumentException e) {
            return EntityReference.EntityType.OTHER;
        }
    }
    
    /**
     * 从JSON文本中解析实体列表
     */
    private List<Map<String, String>> parseEntitiesFromJson(String jsonText) {
        List<Map<String, String>> entities = new ArrayList<>();
        
        if (jsonText == null || jsonText.trim().isEmpty()) {
            return entities;
        }
        
        try {
            // 尝试提取JSON数组中的实体对象
            // 支持多种格式：
            // 1. [{"name": "...", "type": "..."}, ...]
            // 2. {"name": "...", "type": "..."} (单个对象)
            // 3. 代码块中的JSON
            
            // 移除可能的代码块标记
            String cleaned = jsonText.replaceAll("```json|```", "").trim();
            
            // 提取数组格式
            Pattern arrayPattern = Pattern.compile("\\[\\s*\\{([^}]+)\\}\\s*(?:,\\s*\\{([^}]+)\\})*\\s*\\]");
            java.util.regex.Matcher arrayMatcher = arrayPattern.matcher(cleaned);
            
            if (arrayMatcher.find()) {
                // 提取每个对象
                Pattern objectPattern = Pattern.compile("\\{\"name\":\\s*\"([^\"]+)\",\\s*\"type\":\\s*\"([^\"]+)\"\\}");
                java.util.regex.Matcher objectMatcher = objectPattern.matcher(cleaned);
                
                while (objectMatcher.find()) {
                    Map<String, String> entity = new HashMap<>();
                    entity.put("name", objectMatcher.group(1));
                    entity.put("type", objectMatcher.group(2));
                    entities.add(entity);
                }
            } else {
                // 尝试单个对象格式
                Pattern singlePattern = Pattern.compile("\\{\"name\":\\s*\"([^\"]+)\",\\s*\"type\":\\s*\"([^\"]+)\"\\}");
                java.util.regex.Matcher singleMatcher = singlePattern.matcher(cleaned);
                
                if (singleMatcher.find()) {
                    Map<String, String> entity = new HashMap<>();
                    entity.put("name", singleMatcher.group(1));
                    entity.put("type", singleMatcher.group(2));
                    entities.add(entity);
                }
            }
        } catch (Exception e) {
            // 如果解析失败，返回空列表
            // 可以添加日志记录
        }
        
        return entities;
    }
}
