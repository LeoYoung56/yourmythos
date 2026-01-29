package io.agentscope.yourmythos.service;

import io.agentscope.core.embedding.EmbeddingModel;
import io.agentscope.core.embedding.dashscope.DashScopeTextEmbedding;
import io.agentscope.core.rag.Knowledge;
import io.agentscope.core.rag.model.RetrieveConfig;
import io.agentscope.core.rag.knowledge.SimpleKnowledge;
import io.agentscope.core.rag.model.Document;
import io.agentscope.core.rag.model.DocumentMetadata;
import java.util.Map;
import io.agentscope.core.rag.reader.ReaderInput;
import io.agentscope.core.rag.reader.TextReader;
import io.agentscope.core.rag.store.InMemoryStore;
import io.agentscope.core.rag.store.VDBStoreBase;
import io.agentscope.yourmythos.config.ModelConfig;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.util.ArrayList;
import java.util.List;

/**
 * OriginalityService - 原创性检测服务
 * 使用向量相似度检测内容与已知小说的相似度
 */
@Service
public class OriginalityService {
    
    private final String apiKey;
    private Knowledge referenceKnowledge; // 参考小说知识库（用于相似度检测）
    
    @Autowired
    private ModelConfig.ModelFactory modelFactory;
    
    private static final int EMBEDDING_DIMENSIONS = 1024;
    
    public OriginalityService(ModelConfig.ModelFactory modelFactory) {
        this.modelFactory = modelFactory;
        this.apiKey = modelFactory.getDefaultApiKey();
        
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
        
        // 初始化参考知识库（可以预加载已知小说片段）
        this.referenceKnowledge = SimpleKnowledge.builder()
            .embeddingModel(embeddingModel)
            .embeddingStore(vectorStore)
            .build();
    }
    
    /**
     * 检查内容与参考库的相似度
     * @param content 待检查的内容
     * @param threshold 相似度阈值（0-1），超过此值认为相似
     * @return 相似度分数（0-1，1表示完全相同）
     */
    public Mono<Double> checkSimilarity(String content, double threshold) {
        try {
            // 使用RAG检索最相似的内容
            RetrieveConfig config = RetrieveConfig.builder()
                .limit(5)
                .scoreThreshold(threshold)
                .build();
            
            return referenceKnowledge.retrieve(content, config)
                .map(documents -> {
                    if (documents.isEmpty()) {
                        return 0.0; // 没有相似内容
                    }
                    // 返回最高相似度分数
                    return documents.get(0).getScore() != null ? documents.get(0).getScore() : 0.0;
                })
                .defaultIfEmpty(0.0);
        } catch (Exception e) {
            return Mono.just(0.0); // 出错时返回0，表示不相似
        }
    }
    
    /**
     * 添加参考内容到知识库（用于相似度检测）
     * @param content 参考内容
     * @param source 来源标识
     */
    public Mono<Void> addReferenceContent(String content, String source) {
        try {
            TextReader reader = new TextReader();
            List<Document> documents = reader.read(ReaderInput.fromString(content)).block();
            
            // 为文档添加来源元数据
            List<Document> documentsWithMetadata = new ArrayList<>();
            for (Document doc : documents) {
                // 创建新的metadata，添加来源信息
                Map<String, Object> payload = new java.util.HashMap<>(doc.getMetadata().getPayload());
                payload.put("source", source);
                payload.put("type", "reference");
                
                DocumentMetadata newMetadata = DocumentMetadata.builder()
                    .content(doc.getMetadata().getContent())
                    .docId(doc.getMetadata().getDocId())
                    .chunkId(doc.getMetadata().getChunkId())
                    .payload(payload)
                    .build();
                
                Document docWithMeta = new Document(newMetadata);
                documentsWithMetadata.add(docWithMeta);
            }
            
            return referenceKnowledge.addDocuments(documentsWithMetadata)
                .then();
        } catch (Exception e) {
            return Mono.empty();
        }
    }
    
    /**
     * 计算原创性评分（0-100）
     * @param similarityScore 相似度分数（0-1）
     * @return 原创性评分（0-100，100表示完全原创）
     */
    public int calculateOriginalityScore(double similarityScore) {
        // 相似度越低，原创性越高
        return (int) Math.round((1.0 - similarityScore) * 100);
    }
    
    /**
     * 检测是否为常见剧情模板
     * @param plot 剧情描述
     * @return 模板类型（如果检测到）或null
     */
    public Mono<String> detectTemplate(String plot) {
        // 这里可以定义常见的剧情模板关键词
        // 实际实现可以使用更复杂的NLP模型
        String lowerPlot = plot.toLowerCase();
        
        if (lowerPlot.contains("废材") && lowerPlot.contains("逆袭")) {
            return Mono.just("废材逆袭模板");
        }
        if (lowerPlot.contains("穿越") && lowerPlot.contains("系统")) {
            return Mono.just("穿越系统模板");
        }
        if (lowerPlot.contains("重生") && lowerPlot.contains("复仇")) {
            return Mono.just("重生复仇模板");
        }
        if (lowerPlot.contains("霸道") && lowerPlot.contains("总裁")) {
            return Mono.just("霸道总裁模板");
        }
        if (lowerPlot.contains("修仙") && lowerPlot.contains("飞升")) {
            return Mono.just("修仙飞升模板");
        }
        
        return Mono.just("未检测到常见模板");
    }
}
