package io.agentscope.yourmythos.tool;

import io.agentscope.core.tool.Tool;
import io.agentscope.core.tool.ToolParam;
import io.agentscope.core.message.ToolResultBlock;
import io.agentscope.core.message.TextBlock;
import io.agentscope.yourmythos.service.KnowledgeGuidanceService;
import reactor.core.publisher.Mono;

import java.util.Arrays;
import java.util.List;

/**
 * 知识指导工具
 * 用于创作Agent获取基于历史改进意见和规划层信息的知识指导
 */
public class KnowledgeGuidanceTools {
    
    private final KnowledgeGuidanceService guidanceService;
    private final String novelId;
    
    public KnowledgeGuidanceTools(KnowledgeGuidanceService guidanceService, String novelId) {
        this.guidanceService = guidanceService;
        this.novelId = novelId;
    }
    
    /**
     * 获取知识指导
     * 基于规划层信息和历史改进意见生成知识指导
     */
    @Tool(name = "get_knowledge_guidance", description = "获取知识指导：基于规划层信息和历史改进意见生成创作指导")
    public Mono<ToolResultBlock> getKnowledgeGuidance(
            @ToolParam(name = "planningContext", description = "规划层信息（用户选择的剧情方向、角色设定、章节规划等）", required = false) String planningContext,
            @ToolParam(name = "categories", description = "关注的类别（可选，如：一致性,张力,原创性,八要素，多个用逗号分隔）", required = false) String categories) {
        
        try {
            List<String> categoryList = null;
            if (categories != null && !categories.isEmpty()) {
                categoryList = Arrays.stream(categories.split(","))
                    .map(String::trim)
                    .filter(s -> !s.isEmpty())
                    .toList();
            }
            
            String guidance = guidanceService.generateGuidance(novelId, planningContext, categoryList);
            
            return Mono.just(ToolResultBlock.of(
                "get_knowledge_guidance",
                "get_knowledge_guidance",
                TextBlock.builder().text(guidance).build()
            ));
        } catch (Exception e) {
            return Mono.just(ToolResultBlock.of(
                "get_knowledge_guidance",
                "get_knowledge_guidance",
                TextBlock.builder().text("获取知识指导失败: " + e.getMessage()).build()
            ));
        }
    }
}
