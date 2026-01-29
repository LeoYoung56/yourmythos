package io.agentscope.yourmythos.web.novel;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.agentscope.core.ReActAgent;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.MsgRole;
import io.agentscope.core.message.TextBlock;
import io.agentscope.core.plan.PlanNotebook;
import io.agentscope.yourmythos.agent.ExtractionAgent;
import io.agentscope.yourmythos.agent.IdeationAgent;
import io.agentscope.yourmythos.agent.SummaryAgent;
import io.agentscope.yourmythos.agent.WritingAgent;
import io.agentscope.yourmythos.context.NovelContext;
import io.agentscope.yourmythos.context.NovelContextStore;
import io.agentscope.yourmythos.dto.PlanResponse;
import io.agentscope.yourmythos.model.Chapter;
import io.agentscope.yourmythos.model.Location;
import io.agentscope.yourmythos.model.NovelCharacter;
import io.agentscope.yourmythos.service.ChapterService;
import io.agentscope.yourmythos.service.CharacterService;
import io.agentscope.yourmythos.service.LocationService;
import io.agentscope.yourmythos.service.PlanningService;
import java.util.List;
import java.util.Map;

/**
 * Minimal novel writing engine (will be expanded into the full state machine).
 *
 * <p>This implements the fixed flow shape:
 * metadata -> worldview -> loop(ideation -> draft -> confirm -> extract -> summary).
 */
public class NovelWritingGame {

    private final NovelEventEmitter emitter;
    private final WebUserInput userInput;
    private final NovelContextStore contextStore;
    private final String novelId;
    private final ObjectMapper objectMapper;

    private final IdeationAgent ideationAgentFactory;
    private final WritingAgent writingAgentFactory;
    private final ExtractionAgent extractionAgentFactory;
    private final SummaryAgent summaryAgentFactory;

    private final ChapterService chapterService;
    private final CharacterService characterService;
    private final LocationService locationService;
    private final PlanningService planningService;

    public NovelWritingGame(
            NovelEventEmitter emitter,
            WebUserInput userInput,
            NovelContextStore contextStore,
            String novelId,
            ObjectMapper objectMapper,
            IdeationAgent ideationAgentFactory,
            WritingAgent writingAgentFactory,
            ExtractionAgent extractionAgentFactory,
            SummaryAgent summaryAgentFactory,
            ChapterService chapterService,
            CharacterService characterService,
            LocationService locationService,
            PlanningService planningService) {
        this.emitter = emitter;
        this.userInput = userInput;
        this.contextStore = contextStore;
        this.novelId = novelId != null ? novelId : "default";
        this.objectMapper = objectMapper != null ? objectMapper : new ObjectMapper();
        this.ideationAgentFactory = ideationAgentFactory;
        this.writingAgentFactory = writingAgentFactory;
        this.extractionAgentFactory = extractionAgentFactory;
        this.summaryAgentFactory = summaryAgentFactory;
        this.planningService = planningService;
        this.chapterService = chapterService;
        this.characterService = characterService;
        this.locationService = locationService;
    }

    public void start() {
        NovelContext ctx = contextStore.loadOrCreate(novelId);

        emitter.emitSystemMessage("NovelWritingGame started (minimal loop).");
        
        // Check if there's existing state to recover
        @SuppressWarnings("unchecked")
        Map<String, Object> existingPlan = (Map<String, Object>) ctx.getRuntime().get("currentPlan");
        String existingPhase = ctx.getPhase();
        boolean skipIdeation = false;
        Map<String, Object> recoveredIdeation = null;
        
        // If there's a saved plan, wait for user instruction before doing anything
        if (existingPlan != null && !existingPlan.isEmpty()) {
            emitter.emitSystemMessage("检测到已保存的规划，正在恢复...");
            emitter.emitPhaseChange(existingPhase != null ? existingPhase : "recovered");
            emitter.emitPlanChange(existingPlan);
            
            // Also recover content if available
            String savedDraft = ctx.getDraftText();
            String savedTitle = ctx.getDraftTitle();
            int savedChapter = ctx.getCurrentChapterNumber();
            if (savedDraft != null && !savedDraft.isEmpty()) {
                emitter.emitSystemMessage("检测到已保存的内容，正在恢复...");
                if (ctx.isDraftConfirmed()) {
                    emitter.emitContentConfirmed(savedChapter, savedTitle != null ? savedTitle : "第" + savedChapter + "章", savedDraft);
                } else {
                    emitter.emitContentDraft(savedChapter, savedTitle != null ? savedTitle : "第" + savedChapter + "章（草稿）", savedDraft);
                }
            }
            
            // Set recovered plan data in PlanningService for /planning/stream endpoint
            if (planningService != null) {
                planningService.setRecoveredPlanFromMap(novelId, existingPlan);
                // Also broadcast to SSE subscribers
                planningService.broadcastPlanChange(novelId);
            }
            
            // Register PlanNotebook with PlanningService if available
            if (planningService != null && ideationAgentFactory != null) {
                ReActAgent agent = ideationAgentFactory.createAgent(novelId);
                PlanNotebook planNotebook = agent.getPlanNotebook();
                if (planNotebook != null) {
                    planningService.setPlanNotebook(novelId, planNotebook);
                }
            }
            
            // Wait for user to decide what to do - DON'T auto-execute
            String recoveryDecision =
                    userInput
                            .waitForInput(
                                    WebUserInput.INPUT_CONFIRM_PLAN,
                                    "已恢复历史规划。请选择：approve-执行写作，redo-重新生成规划",
                                    List.of("approve", "redo"))
                            .block();
            
            if (isApproved(recoveryDecision)) {
                // User wants to execute with existing plan - skip ideation
                emitter.emitSystemMessage("使用已保存的规划继续执行写作。");
                skipIdeation = true;
                @SuppressWarnings("unchecked")
                Map<String, Object> savedIdeation = (Map<String, Object>) ctx.getRuntime().get("ideation");
                recoveredIdeation = savedIdeation != null ? new java.util.HashMap<>(savedIdeation) : new java.util.HashMap<>();
            } else {
                emitter.emitSystemMessage("将重新生成规划...");
                // Clear existing plan so we start fresh
                ctx.getRuntime().remove("currentPlan");
                ctx.getRuntime().remove("ideation");
                contextStore.saveSnapshot(ctx);
            }
        } else {
            // No existing plan - wait for user to explicitly start generation
            emitter.emitSystemMessage("准备就绪，等待指令...");
            emitter.emitPhaseChange("ready");
            
            // Wait for user to start
            String startDecision =
                    userInput
                            .waitForInput(
                                    WebUserInput.INPUT_CONFIRM_PLAN,
                                    "请选择：approve-开始生成规划，stop-暂不生成",
                                    List.of("approve", "stop"))
                            .block();
            
            if (!isApproved(startDecision)) {
                emitter.emitSystemMessage("已取消生成，等待后续指令。");
                return; // Exit without generating
            }
            emitter.emitSystemMessage("开始生成规划...");
        }

        // Only run init phases if not recovering with existing plan
        if (!skipIdeation) {
            ctx.setPhase("initMetadata");
            contextStore.saveSnapshot(ctx);
            emitter.emitPhaseChange(ctx.getPhase());
            emitter.emitSystemMessage("Metadata generation (placeholder) done.");

            ctx.setPhase("initWorldview");
            contextStore.saveSnapshot(ctx);
            emitter.emitPhaseChange(ctx.getPhase());
            emitter.emitSystemMessage("Worldview generation (placeholder) done.");
        }

        // ---- Creative loop (repeat until user stops) ----
        boolean keepGoing = true;
        while (keepGoing) {
            int chapterNumber = ctx.getCurrentChapterNumber();
            Map<String, Object> ideation;
            
            // Skip ideation if we're recovering with an existing plan
            if (skipIdeation && recoveredIdeation != null) {
                ideation = recoveredIdeation;
                skipIdeation = false; // Only skip once
                recoveredIdeation = null;
            } else {
                // Ideation
                ctx.setPhase("loopIdeation");
                contextStore.saveSnapshot(ctx);
                emitter.emitPhaseChange(ctx.getPhase());
                emitter.emitSystemMessage("Ideation phase: generating chapter blueprint.");
                // runIdeation already handles:
                // 1. Creating the IdeationAgent and running it
                // 2. Extracting the plan from PlanNotebook
                // 3. Saving the plan to context (ctx.getRuntime().put("currentPlan", planData))
                // 4. Emitting the plan change event (emitter.emitPlanChange(planData))
                // 5. Saving context snapshot
                ideation = runIdeation(ctx);
                ctx.getRuntime().put("ideation", ideation);
                contextStore.saveSnapshot(ctx);

                // Require explicit user confirmation before executing ideation (HITL on plan)
                String planDecision =
                        userInput
                                .waitForInput(
                                        WebUserInput.INPUT_CONFIRM_PLAN,
                                        "是否根据当前构思执行写作？",
                                        List.of("approve", "redo"))
                                .block();
                if (!isApproved(planDecision)) {
                    emitter.emitSystemMessage("规划未确认或被要求重构，将重新生成构思。");
                    // Go back to the start of the creative loop: regenerate ideation
                    continue;
                }
            }
            
            // Plan confirmed: update plan status and emit plan change event
            @SuppressWarnings("unchecked")
            Map<String, Object> currentPlan = (Map<String, Object>) ctx.getRuntime().get("currentPlan");
            if (currentPlan != null) {
                // Create a mutable copy to avoid UnsupportedOperationException on immutable maps
                Map<String, Object> mutablePlan = new java.util.HashMap<>(currentPlan);
                // Update plan status to approved/executing
                mutablePlan.put("state", "approved");
                mutablePlan.put("status", "执行中");
                // Note: We don't update individual subtask states during automatic generation
                // because it's hard to determine which subtask is completed at which point in the text.
                // Subtask states will only be updated when manually executed via executeSubtask.
                // Save mutable plan back to context
                ctx.getRuntime().put("currentPlan", mutablePlan);
                // Emit updated plan change event
                emitter.emitPlanChange(mutablePlan);
                emitter.emitSystemMessage("规划已确认，开始执行写作。");
            } else {
                // Fallback: update ideation with status (create mutable copy if needed)
                Map<String, Object> mutableIdeation = new java.util.HashMap<>(ideation);
                mutableIdeation.put("state", "approved");
                mutableIdeation.put("status", "执行中");
                ctx.getRuntime().put("ideation", mutableIdeation);
                emitter.emitPlanChange(mutableIdeation);
                emitter.emitSystemMessage("规划已确认，开始执行写作。");
            }

            // Draft (may repeat on edit)
            boolean draftResolved = false;
            while (!draftResolved) {
                ctx.setPhase("loopDraft");
                contextStore.saveSnapshot(ctx);
                emitter.emitPhaseChange(ctx.getPhase());
                emitter.emitSystemMessage("Writing phase: generating chapter draft.");
                Map<String, Object> draftJson = runWriting(ctx, ideation);
                String title = stringOrNull(draftJson.get("chapterTitle"));
                String draft = stringOrNull(draftJson.get("novelContent"));
                if (title == null || title.isBlank()) {
                    title = "第" + chapterNumber + "章（草稿）";
                } else if (!title.contains("草稿")) {
                    title = title + "（草稿）";
                }
                if (draft == null) {
                    draft = "";
                }
                ctx.setDraftTitle(title);
                ctx.setDraftText(draft);
                ctx.setDraftConfirmed(false);
                contextStore.saveSnapshot(ctx);
                emitter.emitContentDraft(chapterNumber, title, draft);
                // Brief yield so SSE can flush the large content event before next event
                try {
                    Thread.sleep(300);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }

                // Require explicit user confirmation (HITL)
                String decision =
                        userInput.waitForInput(
                                        WebUserInput.INPUT_CONFIRM_DRAFT,
                                        "是否确认该草稿？",
                                        List.of("approve", "reject", "edit"))
                                .block();

                if ("approve".equalsIgnoreCase(decision)) {
                    ctx.setPhase("contentConfirmed");
                    ctx.setDraftConfirmed(true);
                    contextStore.saveSnapshot(ctx);

                    emitter.emitPhaseChange(ctx.getPhase());
                    String confirmedTitle = title.replace("（草稿）", "");
                    emitter.emitContentConfirmed(chapterNumber, confirmedTitle, draft);

                    persistChapter(chapterNumber, confirmedTitle, draft);

                    // Extract entities
                    ctx.setPhase("extractEntities");
                    contextStore.saveSnapshot(ctx);
                    emitter.emitPhaseChange(ctx.getPhase());
                    emitter.emitSystemMessage("Extraction phase: extracting new characters/locations.");
                    Map<String, Object> extraction = runExtraction(ctx, draft);
                    Map<String, Object> extractionPersistResult = persistExtraction(extraction);
                    emitter.emitExtractionResult(extractionPersistResult);
                    ctx.getRuntime().put("lastExtraction", extractionPersistResult);
                    contextStore.saveSnapshot(ctx);

                    // Summary & suggestions
                    ctx.setPhase("summaryAndSuggest");
                    contextStore.saveSnapshot(ctx);
                    emitter.emitPhaseChange(ctx.getPhase());
                    emitter.emitSystemMessage("Summary phase: summarizing and suggesting next plots.");
                    Map<String, Object> summary = runSummary(ctx, draft);
                    String summaryText = stringOrNull(summary.get("summary"));
                    if (summaryText != null && !summaryText.isEmpty()) {
                        emitter.emitSummary(summaryText);
                    }
                    Object suggestions = summary.get("nextPlotSuggestions");
                    if (suggestions != null) {
                        emitter.emitSuggestions(suggestions);
                    }
                    ctx.getRuntime().put("lastSummary", summary);
                    ctx.getRuntime().remove("editInstruction");
                    contextStore.saveSnapshot(ctx);

                    // Ask whether to continue
                    String cont =
                            userInput.waitForInput(
                                            WebUserInput.INPUT_CONTINUE,
                                            "继续生成下一章？",
                                            List.of("continue", "stop"))
                                    .block();
                    if ("continue".equalsIgnoreCase(cont)) {
                        ctx.setCurrentChapterNumber(chapterNumber + 1);
                        ctx.setDraftTitle(null);
                        ctx.setDraftText(null);
                        ctx.setDraftConfirmed(false);
                        contextStore.saveSnapshot(ctx);
                        emitter.emitSystemMessage("Continue confirmed. Moving to next chapter.");
                        draftResolved = true;
                    } else {
                        emitter.emitSystemMessage("Stop confirmed. Ending novel flow.");
                        keepGoing = false;
                        draftResolved = true;
                    }
                } else if ("edit".equalsIgnoreCase(decision)) {
                    emitter.emitSystemMessage("Edit requested. Please submit edits via FREE_TEXT.");
                    String edit =
                            userInput.waitForInput(
                                            WebUserInput.INPUT_FREE_TEXT,
                                            "请输入你希望如何修改该草稿（要点即可）",
                                            null)
                                    .block();
                    ctx.getRuntime().put("editInstruction", edit);
                    contextStore.saveSnapshot(ctx);
                    emitter.emitSystemMessage("Edit instruction received. Regenerating draft.");
                } else {
                    ctx.setDraftConfirmed(false);
                    contextStore.saveSnapshot(ctx);
                    emitter.emitSystemMessage("Draft rejected. Returning to ideation.");
                    draftResolved = true; // exit inner loop, go back to ideation
                }
            }
        }
    }

    private Map<String, Object> runIdeation(NovelContext ctx) {
        if (ideationAgentFactory == null) {
            return Map.of();
        }
        ReActAgent agent = ideationAgentFactory.createAgent(novelId);
        
        // Get PlanNotebook for plan change events
        PlanNotebook planNotebook = agent.getPlanNotebook();
        
        // Register PlanNotebook with PlanningService so /planning/stream endpoint works
        if (planNotebook != null && planningService != null) {
            planningService.setPlanNotebook(novelId, planNotebook);
        }
        
        String prompt =
                "【已知元信息】\n"
                        + objectMapper.valueToTree(ctx.getMetadata()).toString()
                        + "\n【已知世界观】\n"
                        + objectMapper.valueToTree(ctx.getWorldview()).toString()
                        + "\n【当前章节号】\n"
                        + ctx.getCurrentChapterNumber()
                        + "\n【上一章总结(若有)】\n"
                        + objectMapper.valueToTree(ctx.getRuntime().get("lastSummary")).toString()
                        + "\n请使用 create_plan 工具为下一章创建构思计划。计划应包含：章节目标、主要冲突、关键事件、伏笔等子任务。";
        
        Msg userMsg =
                Msg.builder().role(MsgRole.USER).name("Engine").content(TextBlock.builder().text(prompt).build()).build();
        Msg result = agent.call(userMsg).block();
        
        // Extract plan from PlanNotebook and emit plan change event
        if (planNotebook != null) {
            io.agentscope.core.plan.model.Plan plan = planNotebook.getCurrentPlan();
            if (plan != null) {
                PlanResponse planResponse = PlanResponse.fromPlan(plan);
                if (planResponse != null) {
                    try {
                        // Convert PlanResponse to Map for event emission
                        // Wrap in HashMap to ensure mutability for later modifications
                        Map<String, Object> planData = new java.util.HashMap<>(
                            objectMapper.convertValue(planResponse, new TypeReference<Map<String, Object>>() {}));
                        // Save plan to context for recovery on page refresh
                        ctx.getRuntime().put("currentPlan", planData);
                        contextStore.saveSnapshot(ctx);
                        // Emit to main SSE stream
                        emitter.emitPlanChange(planData);
                        // Also broadcast to /planning/stream subscribers
                        if (planningService != null) {
                            planningService.broadcastPlanChange(novelId);
                        }
                    } catch (Exception e) {
                        // Fallback: emit plan response directly
                        Map<String, Object> planData = new java.util.HashMap<>();
                        planData.put("name", planResponse.getName());
                        planData.put("description", planResponse.getDescription());
                        planData.put("expectedOutcome", planResponse.getExpectedOutcome());
                        planData.put("state", planResponse.getState());
                        planData.put("subtasks", planResponse.getSubtasks());
                        ctx.getRuntime().put("currentPlan", planData);
                        contextStore.saveSnapshot(ctx);
                        // Emit to main SSE stream
                        emitter.emitPlanChange(planResponse);
                        // Also broadcast to /planning/stream subscribers
                        if (planningService != null) {
                            planningService.broadcastPlanChange(novelId);
                        }
                    }
                }
            }
        }
        
        // Extract ideation JSON from agent response (fallback if PlanNotebook not used)
        Map<String, Object> ideationJson = parseJsonObject(result != null ? result.getTextContent() : null);
        
        // If PlanNotebook was used, convert plan to ideation format
        if (planNotebook != null && planNotebook.getCurrentPlan() != null) {
            ideationJson = convertPlanToIdeation(planNotebook.getCurrentPlan());
        } else {
            // Fallback: 模型未调用 create_plan 时，从文本响应构建最小计划并发送，保证前端“规划与思考”有内容
            Map<String, Object> fallbackPlan = buildPlanFromIdeationJson(ideationJson);
            if (fallbackPlan != null && !fallbackPlan.isEmpty()) {
                ctx.getRuntime().put("currentPlan", fallbackPlan);
                contextStore.saveSnapshot(ctx);
                emitter.emitPlanChange(fallbackPlan);
                if (planningService != null) {
                    planningService.setRecoveredPlanFromMap(novelId, fallbackPlan);
                    planningService.broadcastPlanChange(novelId);
                }
            }
        }
        
        return ideationJson;
    }
    
    /**
     * Build a minimal plan Map from ideation JSON when create_plan was not called.
     */
    private Map<String, Object> buildPlanFromIdeationJson(Map<String, Object> ideationJson) {
        if (ideationJson == null || ideationJson.isEmpty()) {
            return null;
        }
        String name = stringOrNull(ideationJson.get("chapterGoal"));
        String description = stringOrNull(ideationJson.get("conflict"));
        String expectedOutcome = stringOrNull(ideationJson.get("notes"));
        if (name == null || name.isBlank()) {
            name = stringOrNull(ideationJson.get("name"));
        }
        if (name == null || name.isBlank()) {
            return null;
        }
        Map<String, Object> plan = new java.util.HashMap<>();
        plan.put("name", name);
        plan.put("description", description != null ? description : "");
        plan.put("expectedOutcome", expectedOutcome != null ? expectedOutcome : "");
        plan.put("state", "todo");
        @SuppressWarnings("unchecked")
        List<?> keyBeats = (List<?>) ideationJson.get("keyBeats");
        List<Map<String, Object>> subtasks = new java.util.ArrayList<>();
        if (keyBeats != null && !keyBeats.isEmpty()) {
            for (int i = 0; i < keyBeats.size(); i++) {
                Object beat = keyBeats.get(i);
                Map<String, Object> st = new java.util.HashMap<>();
                st.put("name", beat instanceof String ? beat : "子任务 " + (i + 1));
                st.put("description", "");
                st.put("state", "todo");
                subtasks.add(st);
            }
        }
        plan.put("subtasks", subtasks);
        return plan;
    }
    
    /**
     * Convert PlanNotebook Plan to ideation JSON format.
     */
    private Map<String, Object> convertPlanToIdeation(io.agentscope.core.plan.model.Plan plan) {
        Map<String, Object> ideation = new java.util.HashMap<>();
        ideation.put("chapterGoal", plan.getName() != null ? plan.getName() : "");
        ideation.put("conflict", plan.getDescription() != null ? plan.getDescription() : "");
        
        List<String> keyBeats = new java.util.ArrayList<>();
        List<String> foreshadowing = new java.util.ArrayList<>();
        List<String> openQuestions = new java.util.ArrayList<>();
        
        if (plan.getSubtasks() != null) {
            for (io.agentscope.core.plan.model.SubTask subtask : plan.getSubtasks()) {
                String name = subtask.getName();
                String desc = subtask.getDescription();
                if (name != null && !name.isEmpty()) {
                    keyBeats.add(name + (desc != null && !desc.isEmpty() ? ": " + desc : ""));
                }
            }
        }
        
        ideation.put("keyBeats", keyBeats);
        ideation.put("foreshadowing", foreshadowing);
        ideation.put("openQuestions", openQuestions);
        ideation.put("notes", plan.getExpectedOutcome() != null ? plan.getExpectedOutcome() : "");
        
        return ideation;
    }

    private Map<String, Object> runWriting(NovelContext ctx, Map<String, Object> ideation) {
        if (writingAgentFactory == null) {
            return Map.of();
        }
        ReActAgent agent = writingAgentFactory.createAgent(novelId);
        
        // Include subtask information from current plan if available
        StringBuilder subtaskInfo = new StringBuilder();
        @SuppressWarnings("unchecked")
        Map<String, Object> currentPlan = (Map<String, Object>) ctx.getRuntime().get("currentPlan");
        if (currentPlan != null) {
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> subtasks = (List<Map<String, Object>>) currentPlan.get("subtasks");
            if (subtasks != null && !subtasks.isEmpty()) {
                subtaskInfo.append("\n【子任务列表（请按此顺序生成内容）】\n");
                for (int i = 0; i < subtasks.size(); i++) {
                    Map<String, Object> subtask = subtasks.get(i);
                    String detailedContent = subtask.get("detailedContent") != null 
                        ? (String) subtask.get("detailedContent") 
                        : "";
                    subtaskInfo.append(String.format("%d. %s\n   描述: %s\n   具体内容: %s\n", 
                        i + 1, 
                        subtask.get("name"), 
                        subtask.get("description") != null ? subtask.get("description") : "",
                        detailedContent));
                }
            }
        }
        
        String prompt =
                "【构思蓝图】\n"
                        + objectMapper.valueToTree(ideation).toString()
                        + subtaskInfo.toString()
                        + "\n【已知元信息】\n"
                        + objectMapper.valueToTree(ctx.getMetadata()).toString()
                        + "\n【已知世界观】\n"
                        + objectMapper.valueToTree(ctx.getWorldview()).toString()
                        + "\n【用户编辑指令(若有)】\n"
                        + stringOrEmpty(ctx.getRuntime().get("editInstruction"))
                        + "\n请按照子任务顺序生成章节草稿。";
        Msg userMsg =
                Msg.builder().role(MsgRole.USER).name("Engine").content(TextBlock.builder().text(prompt).build()).build();
        
        // Use structured output for reliable parsing
        try {
            Msg result = agent.call(userMsg, io.agentscope.yourmythos.model.WritingOutputModel.class).block();
            if (result != null && result.getMetadata() != null) {
                Object structuredOutput = result.getMetadata().get(io.agentscope.core.message.MessageMetadataKeys.STRUCTURED_OUTPUT);
                if (structuredOutput instanceof io.agentscope.yourmythos.model.WritingOutputModel output) {
                    Map<String, Object> resultMap = new java.util.HashMap<>();
                    resultMap.put("chapterTitle", output.chapterTitle);
                    resultMap.put("novelContent", output.novelContent);
                    if (output.splitSuggestion != null) {
                        resultMap.put("splitSuggestion", output.splitSuggestion);
                    }
                    return resultMap;
                }
            }
            // Fallback to text parsing if structured output not available
            return parseJsonObject(result != null ? result.getTextContent() : null);
        } catch (Exception e) {
            System.err.println("WritingAgent structured output failed: " + e.getMessage());
            e.printStackTrace();
            // Fallback to regular call
            Msg result = agent.call(userMsg).block();
            return parseJsonObject(result != null ? result.getTextContent() : null);
        }
    }

    private Map<String, Object> runExtraction(NovelContext ctx, String draft) {
        if (extractionAgentFactory == null) {
            return Map.of("newCharacters", List.of(), "newLocations", List.of());
        }
        ReActAgent agent = extractionAgentFactory.createAgent(novelId);
        String prompt =
                "【已存在角色名】\n"
                        + safeNames(characterService != null ? characterService.findAllByNovelId(novelId) : List.of())
                        + "\n【已存在地点名】\n"
                        + safeLocationNames(locationService != null ? locationService.getLocationsByNovelId(novelId) : List.of())
                        + "\n【小说正文草稿】\n"
                        + draft
                        + "\n请从草稿中抽取新增且重要的人物和地点，已列出的不要重复。";
        Msg userMsg =
                Msg.builder().role(MsgRole.USER).name("Engine").content(TextBlock.builder().text(prompt).build()).build();

        try {
            Msg result = agent.call(userMsg, io.agentscope.yourmythos.model.ExtractionOutputModel.class).block();
            if (result != null && result.getMetadata() != null) {
                Object structuredOutput = result.getMetadata().get(io.agentscope.core.message.MessageMetadataKeys.STRUCTURED_OUTPUT);
                if (structuredOutput instanceof io.agentscope.yourmythos.model.ExtractionOutputModel output) {
                    List<Map<String, Object>> charMaps = new java.util.ArrayList<>();
                    if (output.newCharacters != null) {
                        for (io.agentscope.yourmythos.model.ExtractionOutputModel.CharacterItem c : output.newCharacters) {
                            Map<String, Object> m = new java.util.HashMap<>();
                            m.put("name", c.name);
                            m.put("description", c.description);
                            m.put("tags", c.tags != null ? c.tags : List.of());
                            charMaps.add(m);
                        }
                    }
                    List<Map<String, Object>> locMaps = new java.util.ArrayList<>();
                    if (output.newLocations != null) {
                        for (io.agentscope.yourmythos.model.ExtractionOutputModel.LocationItem loc : output.newLocations) {
                            Map<String, Object> m = new java.util.HashMap<>();
                            m.put("name", loc.name);
                            m.put("description", loc.description);
                            m.put("tags", loc.tags != null ? loc.tags : List.of());
                            locMaps.add(m);
                        }
                    }
                    return Map.of("newCharacters", charMaps, "newLocations", locMaps);
                }
            }
            return parseJsonObject(result != null ? result.getTextContent() : null);
        } catch (Exception e) {
            System.err.println("ExtractionAgent structured output failed: " + e.getMessage());
            e.printStackTrace();
            Msg result = agent.call(userMsg).block();
            return parseJsonObject(result != null ? result.getTextContent() : null);
        }
    }

    private Map<String, Object> runSummary(NovelContext ctx, String draft) {
        if (summaryAgentFactory == null) {
            return Map.of();
        }
        ReActAgent agent = summaryAgentFactory.createAgent(novelId);
        String prompt =
                "【小说正文草稿】\n"
                        + draft
                        + "\n请输出 summary/suggestions JSON。";
        Msg userMsg =
                Msg.builder().role(MsgRole.USER).name("Engine").content(TextBlock.builder().text(prompt).build()).build();
        Msg result = agent.call(userMsg).block();
        return parseJsonObject(result != null ? result.getTextContent() : null);
    }

    private void persistChapter(int chapterNumber, String title, String content) {
        if (chapterService == null) {
            return;
        }
        Chapter chapter =
                chapterService
                        .findByNumber(novelId, chapterNumber)
                        .orElseGet(
                                () -> {
                                    Chapter c = new Chapter();
                                    c.setChapterNumber(chapterNumber);
                                    return c;
                                });
        chapter.setTitle(title);
        chapter.setContent(content);
        if (chapter.getId() == null) {
            chapterService.create(novelId, chapter);
        } else {
            chapterService.update(chapter.getId(), chapter);
        }
    }

    private Map<String, Object> persistExtraction(Map<String, Object> extraction) {
        int createdCharacters = 0;
        int createdLocations = 0;

        Object chars = extraction.get("newCharacters");
        if (chars instanceof List<?> list && characterService != null) {
            for (Object item : list) {
                if (item instanceof Map<?, ?> m) {
                    String name = stringOrNull(m.get("name"));
                    String desc = stringOrNull(m.get("description"));
                    if (name == null || name.isBlank()) continue;
                    if (characterService.findByName(novelId, name).isPresent()) continue;
                    NovelCharacter c = new NovelCharacter();
                    c.setName(name);
                    c.setBackground(desc);
                    characterService.create(novelId, c);
                    createdCharacters++;
                }
            }
        }

        Object locs = extraction.get("newLocations");
        if (locs instanceof List<?> list && locationService != null) {
            for (Object item : list) {
                if (item instanceof Map<?, ?> m) {
                    String name = stringOrNull(m.get("name"));
                    String desc = stringOrNull(m.get("description"));
                    if (name == null || name.isBlank()) continue;
                    if (locationService.getLocationByName(novelId, name).isPresent()) continue;
                    Location l = new Location();
                    l.setName(name);
                    l.setDescription(desc);
                    locationService.createLocation(novelId, l);
                    createdLocations++;
                }
            }
        }

        return Map.of(
                "createdCharacters", createdCharacters,
                "createdLocations", createdLocations);
    }

    private Map<String, Object> parseJsonObject(String text) {
        if (text == null || text.isBlank()) {
            return Map.of();
        }
        try {
            return objectMapper.readValue(text.trim(), new TypeReference<Map<String, Object>>() {});
        } catch (Exception e) {
            return Map.of("_raw", text);
        }
    }

    private static String stringOrNull(Object v) {
        return v == null ? null : String.valueOf(v);
    }

    private static String stringOrEmpty(Object v) {
        return v == null ? "" : String.valueOf(v);
    }

    /**
     * Check if the user input indicates approval.
     * Accepts: approve, yes, 是, 确认, 确定, ok, y
     */
    private static boolean isApproved(String input) {
        if (input == null) return false;
        String lower = input.trim().toLowerCase();
        return lower.equals("approve") || lower.equals("yes") || lower.equals("y") 
            || lower.equals("ok") || lower.equals("是") || lower.equals("确认") 
            || lower.equals("确定") || lower.equals("同意") || lower.equals("执行");
    }

    private static String safeNames(List<NovelCharacter> list) {
        if (list == null || list.isEmpty()) return "[]";
        return list.stream().map(NovelCharacter::getName).toList().toString();
    }

    private static String safeLocationNames(List<Location> list) {
        if (list == null || list.isEmpty()) return "[]";
        return list.stream().map(Location::getName).toList().toString();
    }

    /**
     * Execute a single subtask manually (for manual execution mode).
     * Only generates content for the specified subtask and updates its state.
     *
     * @param subtaskIndex The index of the subtask to execute
     * @param emitter The event emitter for this execution (may be different from the main flow)
     */
    public void executeSubtaskManually(int subtaskIndex, NovelEventEmitter emitter) {
        NovelContext ctx = contextStore.loadOrCreate(novelId);
        
        @SuppressWarnings("unchecked")
        Map<String, Object> currentPlan = (Map<String, Object>) ctx.getRuntime().get("currentPlan");
        if (currentPlan == null) {
            emitter.emitError("No plan available. Please generate a plan first.");
            return;
        }

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> subtasks = (List<Map<String, Object>>) currentPlan.get("subtasks");
        if (subtasks == null || subtaskIndex < 0 || subtaskIndex >= subtasks.size()) {
            emitter.emitError("Invalid subtask index: " + subtaskIndex);
            return;
        }

        Map<String, Object> subtask = subtasks.get(subtaskIndex);
        String subtaskName = (String) subtask.get("name");
        String subtaskDesc = (String) subtask.get("description");
        String currentState = (String) subtask.get("state");

        // Check if subtask can be executed (must be todo or in_progress)
        if ("done".equals(currentState) || "abandoned".equals(currentState)) {
            emitter.emitError("Subtask " + subtaskIndex + " is already " + currentState);
            return;
        }

        // Check if previous subtasks are done (for sequential execution)
        for (int i = 0; i < subtaskIndex; i++) {
            String prevState = (String) subtasks.get(i).get("state");
            if (prevState == null || (!"done".equals(prevState) && !"abandoned".equals(prevState))) {
                emitter.emitError("Cannot execute subtask " + subtaskIndex + ". Previous subtask " + i + " is not done.");
                return;
            }
        }

        emitter.emitSystemMessage("手动执行子任务 " + subtaskIndex + ": " + subtaskName);
        
        // Update subtask state to in_progress
        subtask.put("state", "in_progress");
        currentPlan.put("status", "执行中（手动模式）");
        emitter.emitPlanChange(currentPlan);
        contextStore.saveSnapshot(ctx);

        // Generate content for this specific subtask only
        try {
            // Create a focused ideation that only includes this subtask
            Map<String, Object> focusedIdeation = new java.util.HashMap<>();
            focusedIdeation.put("chapterGoal", subtaskName);
            focusedIdeation.put("conflict", subtaskDesc);
            focusedIdeation.put("keyBeats", List.of(subtaskName + ": " + subtaskDesc));
            
            // Get current draft text (if exists) to append to
            String existingDraft = ctx.getDraftText();
            if (existingDraft == null) {
                existingDraft = "";
            }

            // Generate content for this subtask
            Map<String, Object> draftJson = runWritingForSubtask(ctx, focusedIdeation, subtaskIndex, subtasks.size());
            String generatedContent = stringOrNull(draftJson.get("novelContent"));
            
            if (generatedContent != null && !generatedContent.isEmpty()) {
                // Append to existing draft
                String updatedDraft = existingDraft.isEmpty() 
                    ? generatedContent 
                    : existingDraft + "\n\n" + generatedContent;
                
                ctx.setDraftText(updatedDraft);
                contextStore.saveSnapshot(ctx);
                
                // Update subtask state to done
                subtask.put("state", "done");
                subtask.put("outcome", "内容已生成");
                currentPlan.put("status", "执行中（手动模式）");
                emitter.emitPlanChange(currentPlan);
                
                // Emit content draft update
                int chapterNumber = ctx.getCurrentChapterNumber();
                String title = ctx.getDraftTitle();
                if (title == null || title.isBlank()) {
                    title = "第" + chapterNumber + "章（草稿）";
                }
                emitter.emitContentDraft(chapterNumber, title, updatedDraft);
                
                emitter.emitSystemMessage("子任务 " + subtaskIndex + " 执行完成。");
            } else {
                emitter.emitError("Failed to generate content for subtask " + subtaskIndex);
                subtask.put("state", "todo"); // Revert state
            }
        } catch (Exception e) {
            emitter.emitError("Error executing subtask " + subtaskIndex + ": " + e.getMessage());
            subtask.put("state", "todo"); // Revert state on error
            e.printStackTrace();
        } finally {
            contextStore.saveSnapshot(ctx);
        }
    }

    /**
     * Generate content for a specific subtask (used in manual execution mode).
     */
    private Map<String, Object> runWritingForSubtask(
            NovelContext ctx, 
            Map<String, Object> focusedIdeation, 
            int currentSubtaskIndex,
            int totalSubtasks) {
        if (writingAgentFactory == null) {
            return Map.of();
        }
        ReActAgent agent = writingAgentFactory.createAgent(novelId);
        
        String detailedContent = focusedIdeation.get("detailedContent") != null 
            ? (String) focusedIdeation.get("detailedContent") 
            : "";
        
        String prompt =
                "【当前子任务（仅生成此部分内容）】\n"
                        + "子任务 " + (currentSubtaskIndex + 1) + "/" + totalSubtasks + ": "
                        + focusedIdeation.get("chapterGoal") + "\n"
                        + "描述: " + focusedIdeation.get("conflict") + "\n"
                        + (detailedContent.isEmpty() ? "" : "具体内容: " + detailedContent + "\n")
                        + "\n【已知元信息】\n"
                        + objectMapper.valueToTree(ctx.getMetadata()).toString()
                        + "\n【已知世界观】\n"
                        + objectMapper.valueToTree(ctx.getWorldview()).toString()
                        + "\n【已有内容（请在此基础上继续）】\n"
                        + (ctx.getDraftText() != null ? ctx.getDraftText() : "")
                        + "\n请仅生成当前子任务对应的内容段落，保持与已有内容的连贯性。";
        Msg userMsg =
                Msg.builder().role(MsgRole.USER).name("Engine").content(TextBlock.builder().text(prompt).build()).build();
        
        // Use structured output for reliable parsing
        try {
            Msg result = agent.call(userMsg, io.agentscope.yourmythos.model.WritingOutputModel.class).block();
            if (result != null && result.getMetadata() != null) {
                Object structuredOutput = result.getMetadata().get(io.agentscope.core.message.MessageMetadataKeys.STRUCTURED_OUTPUT);
                if (structuredOutput instanceof io.agentscope.yourmythos.model.WritingOutputModel output) {
                    Map<String, Object> resultMap = new java.util.HashMap<>();
                    resultMap.put("chapterTitle", output.chapterTitle);
                    resultMap.put("novelContent", output.novelContent);
                    return resultMap;
                }
            }
            return parseJsonObject(result != null ? result.getTextContent() : null);
        } catch (Exception e) {
            System.err.println("WritingAgent (subtask) structured output failed: " + e.getMessage());
            Msg result = agent.call(userMsg).block();
            return parseJsonObject(result != null ? result.getTextContent() : null);
        }
    }

    /**
     * Add a subtask manually at the specified index (for manual insertion).
     * Uses IdeationAgent's PlanNotebook to add the subtask.
     *
     * @param index The index where to insert the subtask
     * @param name The subtask name
     * @param description The subtask description
     * @param expectedOutcome The expected outcome
     * @param emitter The event emitter to emit plan change events
     * @return true if successful, false otherwise
     */
    public boolean addSubtaskManually(
            int index,
            String name,
            String description,
            String expectedOutcome,
            NovelEventEmitter emitter) {
        NovelContext ctx = contextStore.loadOrCreate(novelId);

        @SuppressWarnings("unchecked")
        Map<String, Object> currentPlan = (Map<String, Object>) ctx.getRuntime().get("currentPlan");
        if (currentPlan == null) {
            if (emitter != null) {
                emitter.emitError("No plan available. Please generate a plan first.");
            }
            return false;
        }

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> subtasks = (List<Map<String, Object>>) currentPlan.get("subtasks");
        if (subtasks == null) {
            subtasks = new java.util.ArrayList<>();
            currentPlan.put("subtasks", subtasks);
        }

        // Validate index
        if (index < 0 || index > subtasks.size()) {
            if (emitter != null) {
                emitter.emitError("Invalid subtask index: " + index + ". Must be between 0 and " + subtasks.size());
            }
            return false;
        }

        // Create new subtask
        Map<String, Object> newSubtask = new java.util.HashMap<>();
        newSubtask.put("name", name);
        newSubtask.put("description", description != null ? description : "");
        newSubtask.put("expected_outcome", expectedOutcome != null ? expectedOutcome : "");
        newSubtask.put("outcome", expectedOutcome != null ? expectedOutcome : "");
        newSubtask.put("state", "todo");

        // Insert at specified index
        subtasks.add(index, newSubtask);

        // Update plan in context
        ctx.getRuntime().put("currentPlan", currentPlan);
        contextStore.saveSnapshot(ctx);

        // Try to update PlanNotebook if IdeationAgent is available
        if (ideationAgentFactory != null) {
            try {
                ReActAgent ideationAgent = ideationAgentFactory.createAgent(novelId);
                PlanNotebook planNotebook = ideationAgent.getPlanNotebook();
                if (planNotebook != null && planNotebook.getCurrentPlan() != null) {
                    // Use PlanNotebook's reviseCurrentPlan to add subtask
                    Map<String, Object> subtaskMap = new java.util.HashMap<>();
                    subtaskMap.put("name", name);
                    subtaskMap.put("description", description != null ? description : "");
                    subtaskMap.put("expected_outcome", expectedOutcome != null ? expectedOutcome : "");

                    planNotebook.reviseCurrentPlan(index, "add", subtaskMap).block();
                }
            } catch (Exception e) {
                // If PlanNotebook update fails, continue with manual update
                System.err.println("Failed to update PlanNotebook: " + e.getMessage());
            }
        }

        // Emit plan change event
        if (emitter != null) {
            emitter.emitPlanChange(currentPlan);
            emitter.emitSystemMessage("子任务已添加: " + name);
        }

        return true;
    }

    /**
     * Delete a subtask manually at the specified index (for manual deletion).
     * Uses IdeationAgent's PlanNotebook to delete the subtask.
     *
     * @param subtaskIndex The index of the subtask to delete
     * @param emitter The event emitter to emit plan change events
     * @return true if successful, false otherwise
     */
    public boolean deleteSubtaskManually(int subtaskIndex, NovelEventEmitter emitter) {
        NovelContext ctx = contextStore.loadOrCreate(novelId);

        @SuppressWarnings("unchecked")
        Map<String, Object> currentPlan = (Map<String, Object>) ctx.getRuntime().get("currentPlan");
        if (currentPlan == null) {
            if (emitter != null) {
                emitter.emitError("No plan available. Please generate a plan first.");
            }
            return false;
        }

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> subtasks = (List<Map<String, Object>>) currentPlan.get("subtasks");
        if (subtasks == null || subtaskIndex < 0 || subtaskIndex >= subtasks.size()) {
            if (emitter != null) {
                emitter.emitError("Invalid subtask index: " + subtaskIndex);
            }
            return false;
        }

        // Remove subtask at specified index
        Map<String, Object> removedSubtask = subtasks.remove(subtaskIndex);
        String removedName = (String) removedSubtask.get("name");

        // Update plan in context
        ctx.getRuntime().put("currentPlan", currentPlan);
        contextStore.saveSnapshot(ctx);

        // Try to update PlanNotebook if IdeationAgent is available
        if (ideationAgentFactory != null) {
            try {
                ReActAgent ideationAgent = ideationAgentFactory.createAgent(novelId);
                PlanNotebook planNotebook = ideationAgent.getPlanNotebook();
                if (planNotebook != null && planNotebook.getCurrentPlan() != null) {
                    // Use PlanNotebook's reviseCurrentPlan to delete subtask
                    planNotebook.reviseCurrentPlan(subtaskIndex, "delete", null).block();
                }
            } catch (Exception e) {
                // If PlanNotebook update fails, continue with manual update
                System.err.println("Failed to update PlanNotebook: " + e.getMessage());
            }
        }

        // Emit plan change event
        if (emitter != null) {
            emitter.emitPlanChange(currentPlan);
            emitter.emitSystemMessage("子任务已删除: " + removedName);
        }

        return true;
    }

    /**
     * Regenerate subtasks based on current plan info (name, description, expectedOutcome).
     * Uses IdeationAgent to create a new plan with updated subtasks.
     *
     * @param emitter The event emitter to emit plan change events
     * @return true if successful, false otherwise
     */
    public boolean regenerateSubtasks(NovelEventEmitter emitter) {
        NovelContext ctx = contextStore.loadOrCreate(novelId);

        @SuppressWarnings("unchecked")
        Map<String, Object> currentPlan = (Map<String, Object>) ctx.getRuntime().get("currentPlan");
        if (currentPlan == null) {
            if (emitter != null) {
                emitter.emitError("No plan available. Please generate a plan first.");
            }
            return false;
        }

        String planName = (String) currentPlan.get("name");
        String planDescription = (String) currentPlan.get("description");
        String planExpectedOutcome = (String) currentPlan.get("expectedOutcome");

        if (planName == null || planName.trim().isEmpty()) {
            if (emitter != null) {
                emitter.emitError("Plan name is required to regenerate subtasks.");
            }
            return false;
        }

        if (ideationAgentFactory == null) {
            if (emitter != null) {
                emitter.emitError("Ideation agent is not available.");
            }
            return false;
        }

        try {
            ReActAgent agent = ideationAgentFactory.createAgent(novelId);
            PlanNotebook planNotebook = agent.getPlanNotebook();

            // Build prompt to regenerate subtasks based on current plan info
            String prompt =
                    "【已知元信息】\n"
                            + objectMapper.valueToTree(ctx.getMetadata()).toString()
                            + "\n【已知世界观】\n"
                            + objectMapper.valueToTree(ctx.getWorldview()).toString()
                            + "\n【当前章节号】\n"
                            + ctx.getCurrentChapterNumber()
                            + "\n【上一章总结(若有)】\n"
                            + objectMapper.valueToTree(ctx.getRuntime().get("lastSummary")).toString()
                            + "\n【当前规划信息】\n"
                            + "规划名称: " + planName + "\n"
                            + "规划描述: " + (planDescription != null ? planDescription : "") + "\n"
                            + "预期结果: " + (planExpectedOutcome != null ? planExpectedOutcome : "") + "\n"
                            + "\n请使用 create_plan 工具根据上述规划信息重新生成子任务。子任务应包含：章节目标、主要冲突、关键事件、伏笔等。";

            Msg userMsg =
                    Msg.builder()
                            .role(MsgRole.USER)
                            .name("Engine")
                            .content(TextBlock.builder().text(prompt).build())
                            .build();
            Msg result = agent.call(userMsg).block();

            // Extract plan from PlanNotebook and emit plan change event
            if (planNotebook != null) {
                io.agentscope.core.plan.model.Plan plan = planNotebook.getCurrentPlan();
                if (plan != null) {
                    PlanResponse planResponse = PlanResponse.fromPlan(plan);
                    if (planResponse != null) {
                        try {
                            // Convert PlanResponse to Map for event emission
                            Map<String, Object> planData =
                                    objectMapper.convertValue(
                                            planResponse, new TypeReference<Map<String, Object>>() {});
                            // Save plan to context
                            ctx.getRuntime().put("currentPlan", planData);
                            contextStore.saveSnapshot(ctx);
                            if (emitter != null) {
                                emitter.emitPlanChange(planData);
                                emitter.emitSystemMessage("子任务已重新生成");
                            }
                            return true;
                        } catch (Exception e) {
                            // Fallback: emit plan response directly
                            Map<String, Object> planData = new java.util.HashMap<>();
                            planData.put("name", planResponse.getName());
                            planData.put("description", planResponse.getDescription());
                            planData.put("expectedOutcome", planResponse.getExpectedOutcome());
                            planData.put("state", planResponse.getState());
                            planData.put("subtasks", planResponse.getSubtasks());
                            ctx.getRuntime().put("currentPlan", planData);
                            contextStore.saveSnapshot(ctx);
                            if (emitter != null) {
                                emitter.emitPlanChange(planResponse);
                                emitter.emitSystemMessage("子任务已重新生成");
                            }
                            return true;
                        }
                    }
                }
            }

            if (emitter != null) {
                emitter.emitError("Failed to regenerate subtasks: No plan was created.");
            }
            return false;
        } catch (Exception e) {
            if (emitter != null) {
                emitter.emitError("Failed to regenerate subtasks: " + e.getMessage());
            }
            System.err.println("Failed to regenerate subtasks: " + e.getMessage());
            e.printStackTrace();
            return false;
        }
    }
}

