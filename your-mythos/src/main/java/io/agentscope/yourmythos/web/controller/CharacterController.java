package io.agentscope.yourmythos.web.controller;

import io.agentscope.yourmythos.model.NovelCharacter;
import io.agentscope.yourmythos.service.CharacterService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/novels/{novelId}/characters")
public class CharacterController {
    
    @Autowired
    private CharacterService characterService;
    
    /**
     * 获取小说的所有角色
     */
    @GetMapping
    public ResponseEntity<List<NovelCharacter>> getCharacters(@PathVariable String novelId) {
        return ResponseEntity.ok(characterService.findAllByNovelId(novelId));
    }
    
    /**
     * 根据ID获取角色
     */
    @GetMapping("/{characterId}")
    public ResponseEntity<NovelCharacter> getCharacter(
            @PathVariable String novelId,
            @PathVariable String characterId) {
        return characterService.findById(characterId)
            .map(ResponseEntity::ok)
            .orElse(ResponseEntity.notFound().build());
    }
    
    /**
     * 根据名称获取角色
     */
    @GetMapping("/name/{name}")
    public ResponseEntity<NovelCharacter> getCharacterByName(
            @PathVariable String novelId,
            @PathVariable String name) {
        return characterService.findByName(novelId, name)
            .map(ResponseEntity::ok)
            .orElse(ResponseEntity.notFound().build());
    }
    
    /**
     * 创建新角色
     */
    @PostMapping
    public ResponseEntity<NovelCharacter> createCharacter(
            @PathVariable String novelId,
            @RequestBody NovelCharacter character) {
        try {
            NovelCharacter created = characterService.create(novelId, character);
            return ResponseEntity.ok(created);
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().build();
        }
    }
    
    /**
     * 更新角色
     */
    @PutMapping("/{characterId}")
    public ResponseEntity<NovelCharacter> updateCharacter(
            @PathVariable String novelId,
            @PathVariable String characterId,
            @RequestBody NovelCharacter character) {
        try {
            NovelCharacter updated = characterService.update(characterId, character);
            return ResponseEntity.ok(updated);
        } catch (RuntimeException e) {
            return ResponseEntity.notFound().build();
        }
    }
    
    /**
     * 删除角色
     */
    @DeleteMapping("/{characterId}")
    public ResponseEntity<Void> deleteCharacter(
            @PathVariable String novelId,
            @PathVariable String characterId) {
        try {
            characterService.delete(characterId);
            return ResponseEntity.ok().build();
        } catch (RuntimeException e) {
            return ResponseEntity.notFound().build();
        }
    }
}
