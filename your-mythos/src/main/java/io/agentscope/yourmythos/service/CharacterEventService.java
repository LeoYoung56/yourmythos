package io.agentscope.yourmythos.service;

import io.agentscope.yourmythos.exception.EntityNotFoundException;
import io.agentscope.yourmythos.model.NovelCharacter;
import io.agentscope.yourmythos.model.CharacterEvent;
import io.agentscope.yourmythos.model.Novel;
import io.agentscope.yourmythos.repository.CharacterEventRepository;
import io.agentscope.yourmythos.repository.CharacterRepository;
import io.agentscope.yourmythos.repository.NovelRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Service
public class CharacterEventService {
    
    private final CharacterEventRepository eventRepository;
    private final CharacterRepository characterRepository;
    private final NovelRepository novelRepository;
    
    @Autowired
    public CharacterEventService(
            CharacterEventRepository eventRepository,
            CharacterRepository characterRepository,
            NovelRepository novelRepository) {
        this.eventRepository = eventRepository;
        this.characterRepository = characterRepository;
        this.novelRepository = novelRepository;
    }
    
    public List<CharacterEvent> findAllByNovelId(String novelId) {
        return eventRepository.findByNovel_Id(novelId);
    }
    
    public List<CharacterEvent> findAllByCharacterId(String characterId) {
        return eventRepository.findByCharacter_Id(characterId);
    }
    
    public List<CharacterEvent> findAllByNovelAndCharacter(String novelId, String characterId) {
        return eventRepository.findByNovel_IdAndCharacter_Id(novelId, characterId);
    }
    
    public List<CharacterEvent> findTimelineEvents(String novelId) {
        // 使用JOIN FETCH避免LazyInitializationException
        return eventRepository.findByNovel_IdOrderByEventTimeAsc(novelId);
    }
    
    public Optional<CharacterEvent> findById(String id) {
        return eventRepository.findById(id);
    }
    
    public CharacterEvent getById(String id) {
        return findById(id)
            .orElseThrow(() -> new EntityNotFoundException("CharacterEvent", id));
    }
    
    @Transactional
    public CharacterEvent create(String novelId, String characterId, CharacterEvent event) {
        Novel novel = novelRepository.findById(novelId)
            .orElseThrow(() -> new EntityNotFoundException("Novel", novelId));
        NovelCharacter character = characterRepository.findById(characterId)
            .orElseThrow(() -> new EntityNotFoundException("Character", characterId));
        
        event.setNovel(novel);
        event.setCharacter(character);
        return eventRepository.save(event);
    }
    
    @Transactional
    public CharacterEvent update(String id, CharacterEvent event) {
        CharacterEvent existing = getById(id);
        
        existing.setTitle(event.getTitle());
        existing.setDescription(event.getDescription());
        existing.setEventTime(event.getEventTime());
        existing.setEventType(event.getEventType());
        existing.setRelatedCharacters(event.getRelatedCharacters());
        existing.setRelatedChapters(event.getRelatedChapters());
        existing.setImportanceLevel(event.getImportanceLevel());
        
        return eventRepository.save(existing);
    }
    
    @Transactional
    public void delete(String id) {
        if (!eventRepository.existsById(id)) {
            throw new EntityNotFoundException("CharacterEvent", id);
        }
        eventRepository.deleteById(id);
    }
}
