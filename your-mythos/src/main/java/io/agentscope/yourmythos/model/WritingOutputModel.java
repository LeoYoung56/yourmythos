package io.agentscope.yourmythos.model;

/**
 * Structured output model for WritingAgent chapter draft generation.
 */
public class WritingOutputModel {
    public String chapterTitle;
    public String novelContent;
    public SplitSuggestion splitSuggestion;

    public WritingOutputModel() {}

    public static class SplitSuggestion {
        public boolean shouldSplit;
        public String reason;
        public java.util.List<String> suggestedChapters;

        public SplitSuggestion() {}
    }
}
