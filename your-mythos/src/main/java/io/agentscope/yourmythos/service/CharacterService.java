package io.agentscope.yourmythos.service;

import io.agentscope.yourmythos.exception.EntityNotFoundException;
import io.agentscope.yourmythos.model.NovelCharacter;
import io.agentscope.yourmythos.model.Novel;
import io.agentscope.yourmythos.repository.CharacterRepository;
import io.agentscope.yourmythos.repository.NovelRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Service
public class CharacterService {
    
    private final CharacterRepository characterRepository;
    private final NovelRepository novelRepository;
    
    @Autowired
    public CharacterService(CharacterRepository characterRepository, NovelRepository novelRepository) {
        this.characterRepository = characterRepository;
        this.novelRepository = novelRepository;
    }
    
    public List<NovelCharacter> findAllByNovelId(String novelId) {
        return characterRepository.findByNovel_Id(novelId);
    }
    
    public Optional<NovelCharacter> findById(String id) {
        return characterRepository.findById(id);
    }
    
    public NovelCharacter getById(String id) {
        return findById(id)
            .orElseThrow(() -> new EntityNotFoundException("Character", id));
    }
    
    public Optional<NovelCharacter> findByName(String novelId, String name) {
        return characterRepository.findByNovel_Id(novelId).stream()
            .filter(c -> c.getName().equals(name))
            .findFirst();
    }
    
    @Transactional
    public NovelCharacter create(String novelId, NovelCharacter character) {
        Novel novel = novelRepository.findById(novelId)
            .orElseThrow(() -> new EntityNotFoundException("Novel", novelId));
        
        character.setNovel(novel);
        return characterRepository.save(character);
    }
    
    @Transactional
    public NovelCharacter update(String id, NovelCharacter character) {
        NovelCharacter existing = getById(id);
        
        existing.setName(character.getName());
        existing.setAge(character.getAge());
        existing.setMbtiType(character.getMbtiType());
        existing.setBackground(character.getBackground());
        if (character.getAttributes() != null) {
            existing.setAttributes(character.getAttributes());
        }
        
        return characterRepository.save(existing);
    }
    
    @Transactional
    public void delete(String id) {
        if (!characterRepository.existsById(id)) {
            throw new EntityNotFoundException("Character", id);
        }
        characterRepository.deleteById(id);
    }
}
