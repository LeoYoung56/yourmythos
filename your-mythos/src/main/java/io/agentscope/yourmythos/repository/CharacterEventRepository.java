package io.agentscope.yourmythos.repository;

import io.agentscope.yourmythos.model.CharacterEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface CharacterEventRepository extends JpaRepository<CharacterEvent, String> {
    List<CharacterEvent> findByNovel_Id(String novelId);
    List<CharacterEvent> findByCharacter_Id(String characterId);
    List<CharacterEvent> findByNovel_IdAndCharacter_Id(String novelId, String characterId);
    
    @Query("SELECT e FROM CharacterEvent e JOIN FETCH e.character WHERE e.novel.id = :novelId ORDER BY e.eventTime ASC")
    List<CharacterEvent> findByNovel_IdOrderByEventTimeAsc(@Param("novelId") String novelId);
}
