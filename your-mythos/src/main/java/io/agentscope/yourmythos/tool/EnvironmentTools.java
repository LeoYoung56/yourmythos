package io.agentscope.yourmythos.tool;

import io.agentscope.core.tool.Tool;
import io.agentscope.core.tool.ToolParam;
import io.agentscope.core.message.ToolResultBlock;
import io.agentscope.core.message.TextBlock;
import io.agentscope.yourmythos.model.Location;
import io.agentscope.yourmythos.service.LocationService;
import reactor.core.publisher.Mono;

/**
 * EnvironmentAgent的工具集
 */
public class EnvironmentTools {
    
    private final LocationService locationService;
    private final String novelId;
    
    public EnvironmentTools(LocationService locationService, String novelId) {
        this.locationService = locationService;
        this.novelId = novelId;
    }
    
    @Tool(name = "create_location", description = "创建地点")
    public Mono<ToolResultBlock> createLocation(
            @ToolParam(name = "name", description = "地点名称", required = true) String name,
            @ToolParam(name = "type", description = "地点类型") String type,
            @ToolParam(name = "description", description = "地点描述") String description) {
        
        try {
            Location location = new Location();
            location.setName(name);
            location.setType(type);
            location.setDescription(description);
            
            Location saved = locationService.createLocation(novelId, location);
            
            return Mono.just(ToolResultBlock.of(
                "create_location",
                "create_location",
                TextBlock.builder()
                    .text("地点创建成功！ID: " + saved.getId() + ", 名称: " + saved.getName())
                    .build()
            ));
        } catch (Exception e) {
            return Mono.just(ToolResultBlock.of(
                "create_location",
                "create_location",
                TextBlock.builder().text("创建地点失败: " + e.getMessage()).build()
            ));
        }
    }
    
    @Tool(name = "query_location", description = "查询地点信息")
    public Mono<ToolResultBlock> queryLocation(
            @ToolParam(name = "locationId", description = "地点ID") String locationId,
            @ToolParam(name = "name", description = "地点名称") String name) {
        
        try {
            Location location = null;
            if (locationId != null) {
                location = locationService.getLocationById(locationId).orElse(null);
            } else if (name != null) {
                location = locationService.getLocationByName(novelId, name).orElse(null);
            }
            
            if (location == null) {
                return Mono.just(ToolResultBlock.of(
                    "query_location",
                    "query_location",
                    TextBlock.builder().text("未找到地点").build()
                ));
            }
            
            StringBuilder info = new StringBuilder();
            info.append("地点信息：\n");
            info.append("ID: ").append(location.getId()).append("\n");
            info.append("名称: ").append(location.getName()).append("\n");
            if (location.getType() != null) {
                info.append("类型: ").append(location.getType()).append("\n");
            }
            if (location.getDescription() != null) {
                info.append("描述: ").append(location.getDescription()).append("\n");
            }
            
            return Mono.just(ToolResultBlock.of(
                "query_location",
                "query_location",
                TextBlock.builder().text(info.toString()).build()
            ));
        } catch (Exception e) {
            return Mono.just(ToolResultBlock.of(
                "query_location",
                "query_location",
                TextBlock.builder().text("查询失败: " + e.getMessage()).build()
            ));
        }
    }
    
    @Tool(name = "create_world_rule", description = "创建世界观规则（魔法规则、科技规则、社会规则等），定义世界的运行规则")
    public Mono<ToolResultBlock> createWorldRule(
            @ToolParam(name = "ruleType", description = "规则类型：MAGIC（魔法）、TECHNOLOGY（科技）、SOCIETY（社会）、PHYSICS（物理）等", required = true) String ruleType,
            @ToolParam(name = "ruleName", description = "规则名称", required = true) String ruleName,
            @ToolParam(name = "description", description = "规则描述", required = true) String description,
            @ToolParam(name = "constraints", description = "规则限制（JSON格式，可选）") String constraints) {
        
        try {
            StringBuilder result = new StringBuilder();
            result.append("创建世界观规则：\n\n");
            result.append("规则类型：").append(ruleType).append("\n");
            result.append("规则名称：").append(ruleName).append("\n");
            result.append("规则描述：").append(description).append("\n");
            
            if (constraints != null) {
                result.append("规则限制：").append(constraints).append("\n");
            }
            
            result.append("\n规则类型说明：\n");
            switch (ruleType.toUpperCase()) {
                case "MAGIC":
                    result.append("魔法规则：定义魔法系统的运行机制、限制、代价等\n");
                    break;
                case "TECHNOLOGY":
                    result.append("科技规则：定义科技水平、技术限制、发展规律等\n");
                    break;
                case "SOCIETY":
                    result.append("社会规则：定义社会制度、法律、文化规范等\n");
                    break;
                case "PHYSICS":
                    result.append("物理规则：定义物理定律、自然规律等\n");
                    break;
            }
            
            result.append("\n请确保规则描述清晰，限制明确，便于后续的逻辑推演。");
            
            return Mono.just(ToolResultBlock.of(
                "create_world_rule",
                "create_world_rule",
                TextBlock.builder().text(result.toString()).build()
            ));
        } catch (Exception e) {
            return Mono.just(ToolResultBlock.of(
                "create_world_rule",
                "create_world_rule",
                TextBlock.builder().text("创建世界观规则失败: " + e.getMessage()).build()
            ));
        }
    }
    
    @Tool(name = "check_action_validity", description = "检查角色行动是否符合世界观规则，验证行动的合理性")
    public Mono<ToolResultBlock> checkActionValidity(
            @ToolParam(name = "action", description = "角色行动描述", required = true) String action,
            @ToolParam(name = "worldState", description = "当前世界状态描述（可选）") String worldState,
            @ToolParam(name = "ruleType", description = "需要检查的规则类型（可选，如MAGIC、TECHNOLOGY等）") String ruleType) {
        
        try {
            StringBuilder prompt = new StringBuilder();
            prompt.append("检查行动有效性：\n\n");
            prompt.append("行动描述：").append(action).append("\n");
            
            if (worldState != null) {
                prompt.append("当前世界状态：").append(worldState).append("\n");
            }
            
            if (ruleType != null) {
                prompt.append("检查规则类型：").append(ruleType).append("\n");
            }
            
            prompt.append("\n请检查以下方面：\n");
            prompt.append("1. **规则符合性**：行动是否符合已定义的世界观规则\n");
            prompt.append("2. **逻辑合理性**：行动在逻辑上是否合理\n");
            prompt.append("3. **限制遵守**：是否遵守了规则的限制\n");
            prompt.append("4. **后果推演**：行动可能产生的后果\n");
            prompt.append("5. **一致性**：与之前的世界观设定是否一致\n\n");
            
            prompt.append("如果行动不符合规则，请指出具体问题并提供修改建议。");
            
            return Mono.just(ToolResultBlock.of(
                "check_action_validity",
                "check_action_validity",
                TextBlock.builder().text(prompt.toString()).build()
            ));
        } catch (Exception e) {
            return Mono.just(ToolResultBlock.of(
                "check_action_validity",
                "check_action_validity",
                TextBlock.builder().text("检查行动有效性失败: " + e.getMessage()).build()
            ));
        }
    }
    
    @Tool(name = "infer_world_consequence", description = "推演行动对世界的影响和后果，基于世界观规则进行逻辑推演")
    public Mono<ToolResultBlock> inferWorldConsequence(
            @ToolParam(name = "action", description = "角色行动描述", required = true) String action,
            @ToolParam(name = "worldState", description = "当前世界状态描述", required = true) String worldState) {
        
        try {
            StringBuilder prompt = new StringBuilder();
            prompt.append("推演世界后果：\n\n");
            prompt.append("行动描述：").append(action).append("\n");
            prompt.append("当前世界状态：").append(worldState).append("\n\n");
            
            prompt.append("请推演以下方面：\n");
            prompt.append("1. **直接后果**：行动的直接影响\n");
            prompt.append("2. **连锁反应**：可能引发的连锁反应\n");
            prompt.append("3. **规则变化**：是否会导致世界观规则的变化\n");
            prompt.append("4. **环境变化**：对环境的影响\n");
            prompt.append("5. **角色影响**：对其他角色的影响\n");
            prompt.append("6. **长期影响**：长期的、深远的影响\n\n");
            
            prompt.append("请基于世界观规则进行逻辑推演，确保推演合理。");
            
            return Mono.just(ToolResultBlock.of(
                "infer_world_consequence",
                "infer_world_consequence",
                TextBlock.builder().text(prompt.toString()).build()
            ));
        } catch (Exception e) {
            return Mono.just(ToolResultBlock.of(
                "infer_world_consequence",
                "infer_world_consequence",
                TextBlock.builder().text("推演世界后果失败: " + e.getMessage()).build()
            ));
        }
    }
    
    @Tool(name = "validate_world_consistency", description = "验证世界观的一致性，检查规则之间是否有冲突")
    public Mono<ToolResultBlock> validateWorldConsistency() {
        try {
            StringBuilder prompt = new StringBuilder();
            prompt.append("验证世界观一致性：\n\n");
            prompt.append("请检查以下方面：\n");
            prompt.append("1. **规则冲突**：不同规则之间是否有冲突\n");
            prompt.append("2. **逻辑一致性**：规则是否符合逻辑\n");
            prompt.append("3. **设定一致性**：新设定与已有设定是否一致\n");
            prompt.append("4. **时间线一致性**：世界观变化是否符合时间线\n");
            prompt.append("5. **完整性**：世界观设定是否完整\n\n");
            
            prompt.append("如果发现不一致，请指出具体问题并提供修正建议。");
            
            return Mono.just(ToolResultBlock.of(
                "validate_world_consistency",
                "validate_world_consistency",
                TextBlock.builder().text(prompt.toString()).build()
            ));
        } catch (Exception e) {
            return Mono.just(ToolResultBlock.of(
                "validate_world_consistency",
                "validate_world_consistency",
                TextBlock.builder().text("验证世界观一致性失败: " + e.getMessage()).build()
            ));
        }
    }
}
