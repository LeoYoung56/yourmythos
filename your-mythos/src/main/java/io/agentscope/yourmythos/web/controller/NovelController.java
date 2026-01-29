package io.agentscope.yourmythos.web.controller;

import io.agentscope.yourmythos.model.Novel;
import io.agentscope.yourmythos.service.NovelService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/novels")
public class NovelController {
    
    @Autowired
    private NovelService novelService;
    
    @GetMapping
    public ResponseEntity<List<Novel>> listNovels(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String genre) {
        
        List<Novel> novels;
        if (status != null && genre != null) {
            novels = novelService.getNovelsByStatus(
                Novel.NovelStatus.valueOf(status.toUpperCase()));
            novels = novels.stream()
                .filter(n -> genre.equals(n.getGenre()))
                .toList();
        } else if (status != null) {
            novels = novelService.getNovelsByStatus(
                Novel.NovelStatus.valueOf(status.toUpperCase()));
        } else if (genre != null) {
            novels = novelService.getNovelsByGenre(genre);
        } else {
            novels = novelService.getAllNovels();
        }
        
        return ResponseEntity.ok(novels);
    }
    
    @GetMapping("/{id}")
    public ResponseEntity<Novel> getNovel(@PathVariable String id) {
        return novelService.getNovelById(id)
            .map(ResponseEntity::ok)
            .orElse(ResponseEntity.notFound().build());
    }
    
    @PostMapping
    public ResponseEntity<Novel> createNovel(@RequestBody Novel novel) {
        Novel created = novelService.createNovel(novel);
        return ResponseEntity.ok(created);
    }
    
    @PutMapping("/{id}")
    public ResponseEntity<Novel> updateNovel(
            @PathVariable String id,
            @RequestBody Novel novel) {
        try {
            Novel updated = novelService.updateNovel(id, novel);
            return ResponseEntity.ok(updated);
        } catch (RuntimeException e) {
            return ResponseEntity.notFound().build();
        }
    }
    
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteNovel(@PathVariable String id) {
        try {
            novelService.deleteNovel(id);
            return ResponseEntity.ok().build();
        } catch (RuntimeException e) {
            return ResponseEntity.notFound().build();
        }
    }
    
    /**
     * 获取小说类型预选项列表
     */
    @GetMapping("/genre-options")
    public ResponseEntity<List<Map<String, String>>> getGenreOptions() {
        List<Map<String, String>> options = List.of(
            Map.of("value", "fantasy", "label", "奇幻", "description", "包含魔法、超自然元素的小说"),
            Map.of("value", "sci_fi", "label", "科幻", "description", "基于科学假设的未来或异世界小说"),
            Map.of("value", "realistic", "label", "现实主义", "description", "基于现实生活的小说"),
            Map.of("value", "historical", "label", "历史", "description", "历史背景的小说"),
            Map.of("value", "mystery", "label", "悬疑", "description", "悬疑推理类小说"),
            Map.of("value", "romance", "label", "言情", "description", "爱情主题的小说"),
            Map.of("value", "adventure", "label", "冒险", "description", "冒险类小说"),
            Map.of("value", "horror", "label", "恐怖", "description", "恐怖惊悚类小说"),
            Map.of("value", "comedy", "label", "喜剧", "description", "轻松幽默的小说"),
            Map.of("value", "general", "label", "通用", "description", "其他类型的小说")
        );
        return ResponseEntity.ok(options);
    }
}
