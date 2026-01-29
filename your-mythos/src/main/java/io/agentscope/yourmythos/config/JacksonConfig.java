package io.agentscope.yourmythos.config;

import com.fasterxml.jackson.core.StreamWriteConstraints;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

/**
 * Jackson配置类
 * 用于配置JSON序列化/反序列化行为
 */
@Configuration
public class JacksonConfig {
    
    /**
     * 配置ObjectMapper，增加JSON嵌套深度限制
     * Spring Boot 4.x (Jackson 3.x) 默认限制是500，这里增加到1000以支持复杂的数据结构
     */
    @Bean
    @Primary
    public ObjectMapper objectMapper() {
        ObjectMapper mapper = new ObjectMapper();
        
        // 注册JavaTimeModule以支持LocalDateTime等时间类型
        mapper.registerModule(new JavaTimeModule());
        
        // 配置反序列化特性
        mapper.configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
        
        // 增加StreamWriteConstraints的嵌套深度限制
        // 从默认的500增加到1000
        StreamWriteConstraints constraints = StreamWriteConstraints.builder()
            .maxNestingDepth(1000)
            .build();
        
        mapper.getFactory().setStreamWriteConstraints(constraints);
        
        return mapper;
    }
}
