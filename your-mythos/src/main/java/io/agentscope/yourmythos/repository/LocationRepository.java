package io.agentscope.yourmythos.repository;

import io.agentscope.yourmythos.model.Location;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface LocationRepository extends JpaRepository<Location, String> {
    List<Location> findByNovel_Id(String novelId);
}
