package io.agentscope.yourmythos.service;

import io.agentscope.yourmythos.model.Novel;
import io.agentscope.yourmythos.model.PlotChoice;
import io.agentscope.yourmythos.repository.NovelRepository;
import io.agentscope.yourmythos.repository.PlotChoiceRepository;
import reactor.core.publisher.Mono;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
public class PlotChoiceService {
    
    @Autowired
    private PlotChoiceRepository choiceRepository;
    
    @Autowired
    private NovelRepository novelRepository;
    
    @Autowired
    private WordCountService wordCountService;
    
    @Autowired
    private EntityRecognitionService entityRecognitionService;
    
    @Autowired
    private EntityReferenceService entityReferenceService;
    
    public PlotChoice createChoice(String novelId, PlotChoice.ChoiceType choiceType, 
                                   String prompt, List<String> options) {
        return createChoice(novelId, choiceType, prompt, options, null);
    }

    public PlotChoice createChoice(String novelId, PlotChoice.ChoiceType choiceType, 
                                   String prompt, List<String> options, String metadata) {
        Novel novel = novelRepository.findById(novelId)
            .orElseThrow(() -> new RuntimeException("Novel not found: " + novelId));
        
        int currentWordCount = wordCountService.getTotalWordCount(novelId);
        
        // 计算距离上次HITL的累计字数
        int wordsSinceLastHitl = calculateWordsSinceLastHitl(novelId, currentWordCount);
        
        PlotChoice choice = new PlotChoice();
        choice.setNovel(novel);
        choice.setChoiceType(choiceType);
        choice.setPrompt(prompt);
        choice.setOptions(options);
        choice.setOptionMetadata(metadata);
        choice.setWordCountAtTrigger(currentWordCount);
        choice.setWordsSinceLastHitl(wordsSinceLastHitl);
        choice.setStatus(PlotChoice.ChoiceStatus.PENDING);
        
        return choiceRepository.save(choice);
    }
    
    /**
     * 计算距离上次HITL的累计字数
     */
    private int calculateWordsSinceLastHitl(String novelId, int currentWordCount) {
        // 查找最近一次已应用（APPLIED）或已选择（SELECTED）的HITL记录
        List<PlotChoice> choices = choiceRepository.findByNovel_IdOrderByCreatedAtDesc(novelId);
        
        for (PlotChoice choice : choices) {
            // 找到最近一次已应用或已选择的HITL记录
            if (choice.getStatus() == PlotChoice.ChoiceStatus.APPLIED || 
                choice.getStatus() == PlotChoice.ChoiceStatus.SELECTED) {
                Integer lastWordCount = choice.getWordCountAtTrigger();
                if (lastWordCount != null) {
                    return currentWordCount - lastWordCount;
                }
            }
        }
        
        // 如果没有找到历史记录，返回当前总字数（表示这是第一次HITL）
        return currentWordCount;
    }
    
    public Optional<PlotChoice> getPendingChoice(String novelId) {
        return choiceRepository.findByNovel_IdAndStatus(novelId, PlotChoice.ChoiceStatus.PENDING);
    }
    
    public List<PlotChoice> getPendingChoices(String novelId) {
        return choiceRepository.findByNovel_IdOrderByCreatedAtDesc(novelId)
            .stream()
            .filter(choice -> choice.getStatus() == PlotChoice.ChoiceStatus.PENDING)
            .toList();
    }
    
    @Transactional
    public PlotChoice selectOption(String choiceId, int optionIndex, String customInput) {
        PlotChoice choice = choiceRepository.findById(choiceId)
            .orElseThrow(() -> new RuntimeException("PlotChoice not found: " + choiceId));
        
        if (optionIndex < 0 || optionIndex >= choice.getOptions().size()) {
            throw new IllegalArgumentException("Invalid option index: " + optionIndex);
        }
        
        choice.setSelectedOption(optionIndex);
        
        // 如果选择的是第4个选项（索引3，随机重新生成），需要特殊处理
        if (optionIndex == 3) {
            // 选项4是随机重新生成，需要调用服务重新生成
            // 这里先标记为已选择，实际重新生成由前端或调用方处理
            choice.setStatus(PlotChoice.ChoiceStatus.SELECTED);
            return choiceRepository.save(choice);
        }
        
        // 如果选择的是最后一个选项（索引4，即第5个选项），保存自定义输入
        if (optionIndex == 4 && customInput != null && !customInput.trim().isEmpty()) {
            String trimmedInput = customInput.trim();
            choice.setCustomInput(trimmedInput);
            
            // 识别用户输入中的实体并建立关联
            String novelId = choice.getNovel().getId();
            entityRecognitionService.recognizeEntities(novelId, trimmedInput, choiceId)
                .flatMap(references -> {
                    // 保存实体引用
                    return entityReferenceService.saveReferences(choiceId, references);
                })
                .subscribe(); // 异步处理，不阻塞
        }
        
        choice.setStatus(PlotChoice.ChoiceStatus.SELECTED);
        
        return choiceRepository.save(choice);
    }
    
    @Transactional
    public PlotChoice selectOption(String choiceId, int optionIndex) {
        return selectOption(choiceId, optionIndex, null);
    }
    
    @Transactional
    public PlotChoice markAsApplied(String choiceId) {
        PlotChoice choice = choiceRepository.findById(choiceId)
            .orElseThrow(() -> new RuntimeException("PlotChoice not found: " + choiceId));
        
        choice.setStatus(PlotChoice.ChoiceStatus.APPLIED);
        
        PlotChoice saved = choiceRepository.save(choice);
        
        // 通知RandomHitlHook更新HITL状态（用于下次触发时计算字数）
        // 注意：这里不直接调用RandomHitlHook，而是通过事件或让Hook自己从数据库读取
        // 因为RandomHitlHook会在下次触发时自动从数据库加载最新状态
        
        return saved;
    }
    
    /**
     * 获取小说的所有HITL选择历史（按创建时间倒序）
     */
    public List<PlotChoice> getChoicesByNovel(String novelId) {
        return choiceRepository.findByNovel_IdOrderByCreatedAtDesc(novelId);
    }
    
    /**
     * 获取小说的HITL历史记录（已应用或已选择的）
     */
    public List<PlotChoice> getHitlHistory(String novelId) {
        return choiceRepository.findByNovel_IdOrderByCreatedAtDesc(novelId).stream()
            .filter(choice -> choice.getStatus() == PlotChoice.ChoiceStatus.APPLIED || 
                            choice.getStatus() == PlotChoice.ChoiceStatus.SELECTED)
            .collect(Collectors.toList());
    }
    
    /**
     * 获取最近一次HITL记录
     */
    public Optional<PlotChoice> getLastHitlChoice(String novelId) {
        return choiceRepository.findByNovel_IdOrderByCreatedAtDesc(novelId).stream()
            .filter(choice -> choice.getStatus() == PlotChoice.ChoiceStatus.APPLIED || 
                            choice.getStatus() == PlotChoice.ChoiceStatus.SELECTED)
            .findFirst();
    }
    
    public Optional<PlotChoice> getChoiceById(String choiceId) {
        return choiceRepository.findById(choiceId);
    }
    
    @Transactional
    public PlotChoice saveChoice(PlotChoice choice) {
        return choiceRepository.save(choice);
    }
}
