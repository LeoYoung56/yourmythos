package io.agentscope.yourmythos.model;

import java.util.List;

/**
 * Structured output model for ExtractionAgent (new characters/locations from draft).
 * tags 为字符串列表，如 ["主角", "文物整理员", "同事"] 或 ["type:主角", "occupation:文物整理员"]。
 */
public class ExtractionOutputModel {
    public List<CharacterItem> newCharacters;
    public List<LocationItem> newLocations;

    public ExtractionOutputModel() {}

    public static class CharacterItem {
        public String name;
        public String description;
        /** 简单分类标签，字符串列表，如 ["主角", "文物整理员", "同事"] */
        public List<String> tags;

        public CharacterItem() {}
    }

    public static class LocationItem {
        public String name;
        public String description;
        /** 简单分类标签，字符串列表，如 ["工作地", "室内场景"] */
        public List<String> tags;

        public LocationItem() {}
    }
}
