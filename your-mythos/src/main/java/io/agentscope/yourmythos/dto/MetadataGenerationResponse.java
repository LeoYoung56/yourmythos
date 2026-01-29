package io.agentscope.yourmythos.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * 元信息生成响应（结构化输出）
 */
public class MetadataGenerationResponse {
    
    @JsonProperty("worldType")
    private String worldType;
    
    @JsonProperty("geography")
    private String geography;
    
    @JsonProperty("socialStructure")
    private String socialStructure;
    
    @JsonProperty("culture")
    private String culture;
    
    @JsonProperty("rules")
    private String rules;
    
    @JsonProperty("theme")
    private ThemeContent theme;
    
    public static class ThemeContent {
        @JsonProperty("theme")
        private String theme;
        
        @JsonProperty("coreQuestion")
        private String coreQuestion;
        
        @JsonProperty("description")
        private String description;
        
        public String getTheme() {
            return theme;
        }
        
        public void setTheme(String theme) {
            this.theme = theme;
        }
        
        public String getCoreQuestion() {
            return coreQuestion;
        }
        
        public void setCoreQuestion(String coreQuestion) {
            this.coreQuestion = coreQuestion;
        }
        
        public String getDescription() {
            return description;
        }
        
        public void setDescription(String description) {
            this.description = description;
        }
    }
    
    // Getters and Setters
    public String getWorldType() {
        return worldType;
    }
    
    public void setWorldType(String worldType) {
        this.worldType = worldType;
    }
    
    public String getGeography() {
        return geography;
    }
    
    public void setGeography(String geography) {
        this.geography = geography;
    }
    
    public String getSocialStructure() {
        return socialStructure;
    }
    
    public void setSocialStructure(String socialStructure) {
        this.socialStructure = socialStructure;
    }
    
    public String getCulture() {
        return culture;
    }
    
    public void setCulture(String culture) {
        this.culture = culture;
    }
    
    public String getRules() {
        return rules;
    }
    
    public void setRules(String rules) {
        this.rules = rules;
    }
    
    public ThemeContent getTheme() {
        return theme;
    }
    
    public void setTheme(ThemeContent theme) {
        this.theme = theme;
    }
}
