package io.agentscope.yourmythos.web.controller;

import io.agentscope.yourmythos.model.EntityReference;
import io.agentscope.yourmythos.model.PlotChoice;
import io.agentscope.yourmythos.service.EntityReferenceService;
import io.agentscope.yourmythos.service.PlotChoiceGenerationService;
import io.agentscope.yourmythos.service.PlotChoiceGenerationService.PlotOption;
import io.agentscope.yourmythos.service.PlotChoiceService;
import io.agentscope.yourmythos.service.CheckpointService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * HITL（Human-in-the-Loop）Controller
 * 处理用户情节选择相关的API
 */
@RestController
@RequestMapping("/api/hitl")
public class HitlController {
    
    @Autowired
    private PlotChoiceService choiceService;
    
    @Autowired
    private EntityReferenceService entityReferenceService;
    
    @Autowired
    private PlotChoiceGenerationService generationService;

    @Autowired
    private CheckpointService checkpointService;
    
    private final ObjectMapper objectMapper = new ObjectMapper();
    
    /**
     * 获取待处理的情节选择
     */
    @GetMapping("/choices/pending/{novelId}")
    public ResponseEntity<PlotChoice> getPendingChoice(@PathVariable String novelId) {
        return choiceService.getPendingChoice(novelId)
            .map(ResponseEntity::ok)
            .orElse(ResponseEntity.notFound().build());
    }
    
    /**
     * 获取所有待处理的选择
     */
    @GetMapping("/choices/pending/all/{novelId}")
    public ResponseEntity<List<PlotChoice>> getPendingChoices(@PathVariable String novelId) {
        return ResponseEntity.ok(choiceService.getPendingChoices(novelId));
    }
    
    /**
     * 获取小说的所有选择历史（包括待处理、已选择、已应用的）
     */
    @GetMapping("/choices/history/{novelId}")
    public ResponseEntity<List<PlotChoice>> getChoiceHistory(@PathVariable String novelId) {
        return ResponseEntity.ok(choiceService.getChoicesByNovel(novelId));
    }
    
    /**
     * 获取小说的HITL历史记录（仅已应用或已选择的）
     */
    @GetMapping("/choices/history/applied/{novelId}")
    public ResponseEntity<List<PlotChoice>> getHitlHistory(@PathVariable String novelId) {
        return ResponseEntity.ok(choiceService.getHitlHistory(novelId));
    }
    
    /**
     * 获取最近一次HITL记录
     */
    @GetMapping("/choices/last/{novelId}")
    public ResponseEntity<PlotChoice> getLastHitlChoice(@PathVariable String novelId) {
        return choiceService.getLastHitlChoice(novelId)
            .map(ResponseEntity::ok)
            .orElse(ResponseEntity.notFound().build());
    }
    
    /**
     * 用户选择选项
     */
    @PostMapping("/choices/{choiceId}/select")
    public ResponseEntity<PlotChoice> selectOption(
            @PathVariable String choiceId,
            @RequestBody Map<String, Object> request) {
        Object optionIndexObj = request.get("optionIndex");
        if (optionIndexObj == null) {
            return ResponseEntity.badRequest().build();
        }
        
        int optionIndex;
        if (optionIndexObj instanceof Integer) {
            optionIndex = (Integer) optionIndexObj;
        } else if (optionIndexObj instanceof Number) {
            optionIndex = ((Number) optionIndexObj).intValue();
        } else {
            return ResponseEntity.badRequest().build();
        }
        
        try {
            PlotChoice choice = choiceService.getChoiceById(choiceId)
                .orElseThrow(() -> new RuntimeException("PlotChoice not found"));
            
            // 如果选择的是选项4（索引3，随机重新生成）
            if (optionIndex == 3) {
                // 获取上下文
                String context = (String) request.getOrDefault("context", "");
                
                // 重新生成所有结构化选项
                String novelId = choice.getNovel().getId();
                List<PlotOption> newOptions = generationService.generateStructuredOptions(
                    novelId, 
                    context
                ).block();
                
                if (newOptions != null && !newOptions.isEmpty()) {
                    // 更新选项文本列表
                    List<String> optionTexts = newOptions.stream()
                        .map(PlotOption::getText)
                        .collect(Collectors.toList());
                    choice.setOptions(optionTexts);
                    
                    // 更新选项结构化元数据
                    try {
                        String metadata = objectMapper.writeValueAsString(newOptions);
                        choice.setOptionMetadata(metadata);
                    } catch (Exception e) {
                        // 忽略序列化错误
                    }
                }
                
                choice.setStatus(PlotChoice.ChoiceStatus.PENDING); // 重置为待选择
                choice = choiceService.saveChoice(choice);
                
                return ResponseEntity.ok(choice);
            }
            
            // 如果选择的是选项5（索引4，用户自定义输入）
            String customInput = null;
            if (optionIndex == 4 && request.containsKey("customInput")) {
                Object customInputObj = request.get("customInput");
                if (customInputObj != null) {
                    customInput = customInputObj.toString();
                }
            }
            
            PlotChoice selectedChoice = choiceService.selectOption(choiceId, optionIndex, customInput);
            return ResponseEntity.ok(selectedChoice);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().build();
        } catch (RuntimeException e) {
            return ResponseEntity.notFound().build();
        }
    }
    
    /**
     * 标记选择已应用
     */
    @PostMapping("/choices/{choiceId}/apply")
    public ResponseEntity<PlotChoice> applyChoice(@PathVariable String choiceId) {
        try {
            PlotChoice choice = choiceService.markAsApplied(choiceId);
            return ResponseEntity.ok(choice);
        } catch (RuntimeException e) {
            return ResponseEntity.notFound().build();
        }
    }
    
    /**
     * 获取选择的实体引用
     */
    @GetMapping("/choices/{choiceId}/entities")
    public ResponseEntity<List<EntityReference>> getEntityReferences(@PathVariable String choiceId) {
        return ResponseEntity.ok(entityReferenceService.getReferencesByPlotChoice(choiceId));
    }
    
    /**
     * 获取已匹配的实体引用
     */
    @GetMapping("/choices/{choiceId}/entities/matched")
    public ResponseEntity<List<EntityReference>> getMatchedEntities(@PathVariable String choiceId) {
        return ResponseEntity.ok(entityReferenceService.getMatchedReferences(choiceId));
    }
    
    /**
     * 获取未匹配的实体引用
     */
    @GetMapping("/choices/{choiceId}/entities/unmatched")
    public ResponseEntity<List<EntityReference>> getUnmatchedEntities(@PathVariable String choiceId) {
        return ResponseEntity.ok(entityReferenceService.getUnmatchedReferences(choiceId));
    }
}
