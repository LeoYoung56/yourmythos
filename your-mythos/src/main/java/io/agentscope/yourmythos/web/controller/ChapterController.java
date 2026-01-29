package io.agentscope.yourmythos.web.controller;

import io.agentscope.yourmythos.model.Chapter;
import io.agentscope.yourmythos.service.ChapterService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/novels/{novelId}/chapters")
public class ChapterController {
    
    @Autowired
    private ChapterService chapterService;
    
    /**
     * 获取小说的所有章节
     */
    @GetMapping
    public ResponseEntity<List<Chapter>> getChapters(@PathVariable String novelId) {
        return ResponseEntity.ok(chapterService.findAllByNovelId(novelId));
    }
    
    /**
     * 根据ID获取章节
     */
    @GetMapping("/{chapterId}")
    public ResponseEntity<Chapter> getChapter(
            @PathVariable String novelId,
            @PathVariable String chapterId) {
        return chapterService.findById(chapterId)
            .map(ResponseEntity::ok)
            .orElse(ResponseEntity.notFound().build());
    }
    
    /**
     * 根据章节号获取章节
     */
    @GetMapping("/number/{chapterNumber}")
    public ResponseEntity<Chapter> getChapterByNumber(
            @PathVariable String novelId,
            @PathVariable Integer chapterNumber) {
        return chapterService.findByNumber(novelId, chapterNumber)
            .map(ResponseEntity::ok)
            .orElse(ResponseEntity.notFound().build());
    }
    
    /**
     * 创建新章节
     */
    @PostMapping
    public ResponseEntity<Chapter> createChapter(
            @PathVariable String novelId,
            @RequestBody Chapter chapter) {
        try {
            Chapter created = chapterService.create(novelId, chapter);
            return ResponseEntity.ok(created);
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().build();
        }
    }
    
    /**
     * 更新章节
     */
    @PutMapping("/{chapterId}")
    public ResponseEntity<Chapter> updateChapter(
            @PathVariable String novelId,
            @PathVariable String chapterId,
            @RequestBody Chapter chapter) {
        try {
            Chapter updated = chapterService.update(chapterId, chapter);
            return ResponseEntity.ok(updated);
        } catch (RuntimeException e) {
            return ResponseEntity.notFound().build();
        }
    }
    
    /**
     * 删除章节
     */
    @DeleteMapping("/{chapterId}")
    public ResponseEntity<Void> deleteChapter(
            @PathVariable String novelId,
            @PathVariable String chapterId) {
        try {
            chapterService.delete(chapterId);
            return ResponseEntity.ok().build();
        } catch (RuntimeException e) {
            return ResponseEntity.notFound().build();
        }
    }
}
