package io.agentscope.yourmythos.tool;

import io.agentscope.core.tool.Tool;
import io.agentscope.core.tool.ToolParam;
import io.agentscope.core.message.ToolResultBlock;
import io.agentscope.core.message.TextBlock;
import io.agentscope.yourmythos.model.MetadataDefinition;
import io.agentscope.yourmythos.service.MetadataDefinitionService;
import io.agentscope.yourmythos.service.WorldviewService;
import reactor.core.publisher.Mono;

/**
 * 世界观定义工具
 * 支持AI生成和人类输入，每个选项都支持AI随机生成或人类输入
 */
public class WorldviewTools {
    
    private final String novelId;
    private final WorldviewService worldviewService;
    private final MetadataDefinitionService metadataService;
    
    public WorldviewTools(String novelId, WorldviewService worldviewService, MetadataDefinitionService metadataService) {
        this.novelId = novelId;
        this.worldviewService = worldviewService;
        this.metadataService = metadataService;
    }
    
    /**
     * 定义世界观（AI生成）
     */
    @Tool(name = "define_worldview_ai", description = "AI生成世界观设定。生成后需要用户确认，确认后不应随意改变。")
    public Mono<ToolResultBlock> defineWorldviewAi(
            @ToolParam(name = "worldType", description = "世界类型：fantasy, sci_fi, realistic, historical等", required = true) String worldType,
            @ToolParam(name = "timePeriod", description = "时代背景") String timePeriod,
            @ToolParam(name = "geography", description = "地理设定", required = true) String geography,
            @ToolParam(name = "magicSystem", description = "魔法系统（如适用）") String magicSystem,
            @ToolParam(name = "technologyLevel", description = "科技水平（如适用）") String technologyLevel,
            @ToolParam(name = "socialStructure", description = "社会结构", required = true) String socialStructure,
            @ToolParam(name = "culture", description = "文化设定", required = true) String culture,
            @ToolParam(name = "history", description = "历史背景") String history,
            @ToolParam(name = "rules", description = "世界规则（不可违反的约束）", required = true) String rules) {
        
        try {
            // 更新世界观
            var worldview = worldviewService.updateWorldview(novelId, worldType, timePeriod, geography,
                magicSystem, technologyLevel, socialStructure, culture, history, rules);
            
            // 记录元信息定义（AI生成）
            metadataService.createAiGenerated(novelId, MetadataDefinition.MetadataType.WORLDVIEW,
                "worldview.worldType", worldType);
            metadataService.createAiGenerated(novelId, MetadataDefinition.MetadataType.WORLDVIEW,
                "worldview.geography", geography);
            metadataService.createAiGenerated(novelId, MetadataDefinition.MetadataType.WORLDVIEW,
                "worldview.socialStructure", socialStructure);
            metadataService.createAiGenerated(novelId, MetadataDefinition.MetadataType.WORLDVIEW,
                "worldview.culture", culture);
            metadataService.createAiGenerated(novelId, MetadataDefinition.MetadataType.WORLDVIEW,
                "worldview.rules", rules);
            
            StringBuilder result = new StringBuilder();
            result.append("世界观已生成（AI生成）：\n\n");
            result.append("**世界类型**: ").append(worldType).append("\n");
            result.append("**地理设定**: ").append(geography).append("\n");
            result.append("**社会结构**: ").append(socialStructure).append("\n");
            result.append("**文化设定**: ").append(culture).append("\n");
            result.append("**世界规则**: ").append(rules).append("\n");
            result.append("\n**状态**: 待确认，确认后将锁定，不应随意改变");
            
            return Mono.just(ToolResultBlock.of(
                "define_worldview_ai",
                "define_worldview_ai",
                TextBlock.builder().text(result.toString()).build()
            ));
        } catch (Exception e) {
            return Mono.just(ToolResultBlock.of(
                "define_worldview_ai",
                "define_worldview_ai",
                TextBlock.builder().text("定义世界观失败: " + e.getMessage()).build()
            ));
        }
    }
    
    /**
     * 确认世界观（锁定）
     */
    @Tool(name = "confirm_worldview", description = "确认世界观设定，锁定后不应随意改变")
    public Mono<ToolResultBlock> confirmWorldview() {
        try {
            var worldview = worldviewService.lockWorldview(novelId);
            
            // 锁定所有相关的元信息定义
            var definitions = metadataService.getDefinitions(novelId);
            for (var def : definitions) {
                if (def.getMetadataType() == MetadataDefinition.MetadataType.WORLDVIEW) {
                    metadataService.confirmDefinition(def.getId());
                    metadataService.lockDefinition(def.getId());
                }
            }
            
            return Mono.just(ToolResultBlock.of(
                "confirm_worldview",
                "confirm_worldview",
                TextBlock.builder().text("世界观已确认并锁定，不应随意改变").build()
            ));
        } catch (Exception e) {
            return Mono.just(ToolResultBlock.of(
                "confirm_worldview",
                "confirm_worldview",
                TextBlock.builder().text("确认世界观失败: " + e.getMessage()).build()
            ));
        }
    }
    
    /**
     * 获取世界观
     */
    @Tool(name = "get_worldview", description = "获取小说的世界观设定")
    public Mono<ToolResultBlock> getWorldview() {
        try {
            var worldviewOpt = worldviewService.getWorldview(novelId);
            if (worldviewOpt.isEmpty()) {
                return Mono.just(ToolResultBlock.of(
                    "get_worldview",
                    "get_worldview",
                    TextBlock.builder().text("世界观尚未定义").build()
                ));
            }
            
            var worldview = worldviewOpt.get();
            StringBuilder result = new StringBuilder();
            result.append("世界观设定：\n\n");
            result.append("**世界类型**: ").append(worldview.getWorldType()).append("\n");
            result.append("**地理设定**: ").append(worldview.getGeography()).append("\n");
            result.append("**社会结构**: ").append(worldview.getSocialStructure()).append("\n");
            result.append("**文化设定**: ").append(worldview.getCulture()).append("\n");
            result.append("**世界规则**: ").append(worldview.getRules()).append("\n");
            result.append("\n**状态**: ").append(worldview.getIsLocked() ? "已锁定" : "待确认");
            
            return Mono.just(ToolResultBlock.of(
                "get_worldview",
                "get_worldview",
                TextBlock.builder().text(result.toString()).build()
            ));
        } catch (Exception e) {
            return Mono.just(ToolResultBlock.of(
                "get_worldview",
                "get_worldview",
                TextBlock.builder().text("获取世界观失败: " + e.getMessage()).build()
            ));
        }
    }
}
