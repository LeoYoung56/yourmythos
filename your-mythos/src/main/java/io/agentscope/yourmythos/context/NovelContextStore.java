package io.agentscope.yourmythos.context;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.agentscope.yourmythos.model.GenerationContext;
import io.agentscope.yourmythos.model.NarrativeStructure;
import io.agentscope.yourmythos.model.Novel;
import io.agentscope.yourmythos.repository.GenerationContextRepository;
import io.agentscope.yourmythos.service.NovelService;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * DB snapshot store for {@link NovelContext} using existing {@link GenerationContext}.
 *
 * <p>This avoids adding a new table while still providing crash recovery.
 */
@Service
public class NovelContextStore {

    private static final String META_PHASE = "novelPhase";
    private static final String META_CHAPTER = "chapterNumber";
    private static final String META_DRAFT_CONFIRMED = "draftConfirmed";

    private final GenerationContextRepository generationContextRepository;
    private final NovelService novelService;
    private final ObjectMapper objectMapper;

    public NovelContextStore(
            GenerationContextRepository generationContextRepository,
            NovelService novelService,
            ObjectMapper objectMapper) {
        this.generationContextRepository = generationContextRepository;
        this.novelService = novelService;
        this.objectMapper = objectMapper;
    }

    @Transactional(readOnly = true)
    public NovelContext loadOrCreate(String novelId) {
        if (novelId == null || novelId.isBlank()) {
            throw new IllegalArgumentException("novelId is required");
        }

        NovelContext ctx = new NovelContext();
        ctx.setNovelId(novelId);

        generationContextRepository
                .findByNovel_Id(novelId)
                .ifPresent(
                        gc -> {
                            ctx.setPhase(gc.getMetadata().get(META_PHASE));
                            Integer chapter = gc.getCurrentChapterNumber();
                            if (chapter != null) {
                                ctx.setCurrentChapterNumber(chapter);
                            }
                            String confirmed = gc.getMetadata().get(META_DRAFT_CONFIRMED);
                            ctx.setDraftConfirmed("true".equalsIgnoreCase(confirmed));

                            if (gc.getContextData() != null && !gc.getContextData().isBlank()) {
                                try {
                                    Map<String, Object> data =
                                            objectMapper.readValue(
                                                    gc.getContextData(),
                                                    new TypeReference<Map<String, Object>>() {});
                                    Object metadata = data.get("metadata");
                                    Object worldview = data.get("worldview");
                                    Object runtime = data.get("runtime");
                                    Object draftTitle = data.get("draftTitle");
                                    Object draftText = data.get("draftText");
                                    if (draftTitle instanceof String s) {
                                        ctx.setDraftTitle(s);
                                    }
                                    if (draftText instanceof String s) {
                                        ctx.setDraftText(s);
                                    }
                                    if (metadata instanceof Map<?, ?> m) {
                                        //noinspection unchecked
                                        ctx.setMetadata((Map<String, Object>) m);
                                    }
                                    if (worldview instanceof Map<?, ?> m) {
                                        //noinspection unchecked
                                        ctx.setWorldview((Map<String, Object>) m);
                                    }
                                    if (runtime instanceof Map<?, ?> m) {
                                        //noinspection unchecked
                                        ctx.setRuntime((Map<String, Object>) m);
                                    }
                                } catch (Exception ignored) {
                                    // Best-effort recovery: keep whatever metadata we can.
                                }
                            }
                        });

        return ctx;
    }

    @Transactional
    public void saveSnapshot(NovelContext ctx) {
        if (ctx == null || ctx.getNovelId() == null || ctx.getNovelId().isBlank()) {
            throw new IllegalArgumentException("NovelContext.novelId is required");
        }

        GenerationContext gc =
                generationContextRepository
                        .findByNovel_Id(ctx.getNovelId())
                        .orElseGet(
                                () -> {
                                    GenerationContext created = new GenerationContext();
                                    Novel novel =
                                            novelService
                                                    .getNovelById(ctx.getNovelId())
                                                    .orElseThrow(
                                                            () ->
                                                                    new IllegalArgumentException(
                                                                            "Novel not found: "
                                                                                    + ctx.getNovelId()));
                                    created.setNovel(novel);
                                    created.setCurrentStructureLevel(
                                            NarrativeStructure.StructureLevel.NOVEL);
                                    return created;
                                });

        // store simple metadata
        if (ctx.getPhase() != null) {
            gc.getMetadata().put(META_PHASE, ctx.getPhase());
        } else {
            gc.getMetadata().remove(META_PHASE);
        }
        gc.getMetadata().put(META_CHAPTER, String.valueOf(ctx.getCurrentChapterNumber()));
        gc.getMetadata()
                .put(META_DRAFT_CONFIRMED, ctx.isDraftConfirmed() ? "true" : "false");
        gc.setCurrentChapterNumber(ctx.getCurrentChapterNumber());

        // store main JSON blob
        try {
            Map<String, Object> data =
                    Map.of(
                            "metadata", ctx.getMetadata(),
                            "worldview", ctx.getWorldview(),
                            "runtime", ctx.getRuntime(),
                            "draftTitle", ctx.getDraftTitle(),
                            "draftText", ctx.getDraftText());
            gc.setContextData(objectMapper.writeValueAsString(data));
        } catch (Exception e) {
            // fallback: don't block the engine due to snapshot serialization
        }

        generationContextRepository.save(gc);
    }
}

