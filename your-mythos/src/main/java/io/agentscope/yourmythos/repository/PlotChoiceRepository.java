package io.agentscope.yourmythos.repository;

import io.agentscope.yourmythos.model.PlotChoice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface PlotChoiceRepository extends JpaRepository<PlotChoice, String> {
    List<PlotChoice> findByNovel_IdOrderByCreatedAtDesc(String novelId);
    Optional<PlotChoice> findByNovel_IdAndStatus(String novelId, PlotChoice.ChoiceStatus status);
}
