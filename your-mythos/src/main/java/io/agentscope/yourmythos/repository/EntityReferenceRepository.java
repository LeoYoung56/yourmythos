package io.agentscope.yourmythos.repository;

import io.agentscope.yourmythos.model.EntityReference;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface EntityReferenceRepository extends JpaRepository<EntityReference, String> {
    List<EntityReference> findByPlotChoice_Id(String plotChoiceId);
    List<EntityReference> findByPlotChoice_IdAndStatus(String plotChoiceId, EntityReference.ReferenceStatus status);
}
