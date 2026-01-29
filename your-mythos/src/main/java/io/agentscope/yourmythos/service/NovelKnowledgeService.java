package io.agentscope.yourmythos.service;

import io.agentscope.core.embedding.EmbeddingModel;
import io.agentscope.core.embedding.dashscope.DashScopeTextEmbedding;
import io.agentscope.core.rag.Knowledge;
import io.agentscope.core.rag.model.RetrieveConfig;
import io.agentscope.core.rag.knowledge.SimpleKnowledge;
import io.agentscope.core.rag.model.Document;
import io.agentscope.core.rag.reader.ReaderInput;
import io.agentscope.core.rag.reader.SplitStrategy;
import io.agentscope.core.rag.reader.TextReader;
import io.agentscope.core.rag.store.InMemoryStore;
import io.agentscope.core.rag.store.VDBStoreBase;
import io.agentscope.yourmythos.model.Chapter;
import io.agentscope.yourmythos.model.NovelCharacter;
import io.agentscope.yourmythos.model.CharacterEvent;
import io.agentscope.yourmythos.config.ModelConfig;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

/**
 * 小说知识库服务
 * 使用SimpleKnowledge存储和检索小说内容，支持RAG查询
 */
@Service
public class NovelKnowledgeService {
    
    private static final int EMBEDDING_DIMENSIONS = 1024;
    
    private final Knowledge knowledge;
    private final TextReader reader;
    
    @Autowired
    private ChapterService chapterService;
    
    @Autowired
    private CharacterService characterService;
    
    @Autowired
    private CharacterEventService eventService;
    
    @Autowired
    private ModelConfig.ModelFactory modelFactory;
    
    public NovelKnowledgeService(ModelConfig.ModelFactory modelFactory) {
        String apiKey = modelFactory.getDefaultApiKey();
        
        // 创建Embedding模型
        EmbeddingModel embeddingModel = DashScopeTextEmbedding.builder()
            .apiKey(apiKey)
            .modelName("text-embedding-v3")
            .dimensions(EMBEDDING_DIMENSIONS)
            .build();
        
        // 创建向量存储
        VDBStoreBase vectorStore = InMemoryStore.builder()
            .dimensions(EMBEDDING_DIMENSIONS)
            .build();
        
        // 创建SimpleKnowledge实例
        this.knowledge = SimpleKnowledge.builder()
            .embeddingModel(embeddingModel)
            .embeddingStore(vectorStore)
            .build();
        
        // 创建TextReader（用于将文本分块）
        this.reader = new TextReader(512, SplitStrategy.PARAGRAPH, 50);
    }
    
    /**
     * 将章节内容添加到知识库
     */
    public void addChapterToKnowledge(String novelId, Chapter chapter) {
        String content = buildChapterDocument(chapter);
        ReaderInput input = ReaderInput.fromString(content);
        List<Document> documents = reader.read(input).block();
        if (documents != null && !documents.isEmpty()) {
            knowledge.addDocuments(documents).block();
        }
    }
    
    /**
     * 将角色信息添加到知识库
     */
    public void addCharacterToKnowledge(String novelId, NovelCharacter character) {
        String content = buildCharacterDocument(character);
        ReaderInput input = ReaderInput.fromString(content);
        List<Document> documents = reader.read(input).block();
        if (documents != null && !documents.isEmpty()) {
            knowledge.addDocuments(documents).block();
        }
    }
    
    /**
     * 将角色事件添加到知识库
     */
    public void addEventToKnowledge(String novelId, CharacterEvent event) {
        String content = buildEventDocument(event);
        ReaderInput input = ReaderInput.fromString(content);
        List<Document> documents = reader.read(input).block();
        if (documents != null && !documents.isEmpty()) {
            knowledge.addDocuments(documents).block();
        }
    }
    
    /**
     * 初始化知识库：加载所有已有内容
     * 
     * <p>注意：此方法需要 @Transactional 注解，因为需要访问懒加载的集合属性
     * （如 NovelCharacter.attributes），确保在同一个 Hibernate session 中完成所有操作。
     */
    @Transactional
    public void initializeKnowledge(String novelId) {
        // 加载所有章节
        List<Chapter> chapters = chapterService.findAllByNovelId(novelId);
        for (Chapter chapter : chapters) {
            addChapterToKnowledge(novelId, chapter);
        }
        
        // 加载所有角色
        List<NovelCharacter> characters = characterService.findAllByNovelId(novelId);
        for (NovelCharacter character : characters) {
            addCharacterToKnowledge(novelId, character);
        }
        
        // 加载所有事件
        List<CharacterEvent> events = eventService.findAllByNovelId(novelId);
        for (CharacterEvent event : events) {
            addEventToKnowledge(novelId, event);
        }
    }
    
    /**
     * RAG检索：查询相关内容
     */
    public String retrieve(String query, int limit) {
        RetrieveConfig config = RetrieveConfig.builder()
            .limit(limit)
            .scoreThreshold(0.5)
            .build();
        
        return knowledge.retrieve(query, config)
            .map(docs -> docs.stream()
                .map(doc -> doc.getMetadata().getContentText())
                .collect(Collectors.joining("\n\n---\n\n")))
            .onErrorReturn("检索失败: " + query)
            .block();
    }
    
    /**
     * 构建章节文档内容
     */
    private String buildChapterDocument(Chapter chapter) {
        StringBuilder sb = new StringBuilder();
        sb.append("章节编号: ").append(chapter.getChapterNumber()).append("\n");
        sb.append("章节标题: ").append(chapter.getTitle()).append("\n");
        sb.append("章节内容:\n").append(chapter.getContent());
        return sb.toString();
    }
    
    /**
     * 构建角色文档内容
     */
    private String buildCharacterDocument(NovelCharacter character) {
        StringBuilder sb = new StringBuilder();
        sb.append("角色姓名: ").append(character.getName()).append("\n");
        if (character.getAge() != null) {
            sb.append("年龄: ").append(character.getAge()).append("\n");
        }
        if (character.getMbtiType() != null) {
            sb.append("MBTI类型: ").append(character.getMbtiType()).append("\n");
        }
        if (character.getBackground() != null) {
            sb.append("背景故事: ").append(character.getBackground()).append("\n");
        }
        if (character.getAttributes() != null && !character.getAttributes().isEmpty()) {
            sb.append("角色属性:\n");
            character.getAttributes().forEach((k, v) -> 
                sb.append("  ").append(k).append(": ").append(v).append("\n"));
        }
        return sb.toString();
    }
    
    /**
     * 构建事件文档内容
     */
    private String buildEventDocument(CharacterEvent event) {
        StringBuilder sb = new StringBuilder();
        sb.append("事件标题: ").append(event.getTitle()).append("\n");
        sb.append("涉及角色: ").append(event.getCharacter().getName()).append("\n");
        if (event.getEventTime() != null) {
            sb.append("发生时间: ").append(event.getEventTime()).append("\n");
        }
        if (event.getEventType() != null) {
            sb.append("事件类型: ").append(event.getEventType()).append("\n");
        }
        sb.append("事件描述: ").append(event.getDescription()).append("\n");
        if (event.getRelatedCharacters() != null) {
            sb.append("相关角色: ").append(event.getRelatedCharacters()).append("\n");
        }
        return sb.toString();
    }
    
    /**
     * 获取Knowledge实例，供Agent使用
     */
    public Knowledge getKnowledge() {
        return knowledge;
    }
}
