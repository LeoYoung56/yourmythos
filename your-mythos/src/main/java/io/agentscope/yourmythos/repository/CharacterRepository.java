package io.agentscope.yourmythos.repository;

import io.agentscope.yourmythos.model.NovelCharacter;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface CharacterRepository extends JpaRepository<NovelCharacter, String> {
    List<NovelCharacter> findByNovel_Id(String novelId);
}
