package io.agentscope.yourmythos.service;

import io.agentscope.yourmythos.model.Location;
import io.agentscope.yourmythos.model.Novel;
import io.agentscope.yourmythos.repository.LocationRepository;
import io.agentscope.yourmythos.repository.NovelRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Service
public class LocationService {
    
    @Autowired
    private LocationRepository locationRepository;
    
    @Autowired
    private NovelRepository novelRepository;
    
    public List<Location> getLocationsByNovelId(String novelId) {
        return locationRepository.findByNovel_Id(novelId);
    }
    
    public Optional<Location> getLocationById(String id) {
        return locationRepository.findById(id);
    }
    
    public Optional<Location> getLocationByName(String novelId, String name) {
        return locationRepository.findByNovel_Id(novelId).stream()
            .filter(l -> l.getName().equals(name))
            .findFirst();
    }
    
    @Transactional
    public Location createLocation(String novelId, Location location) {
        Novel novel = novelRepository.findById(novelId)
            .orElseThrow(() -> new RuntimeException("Novel not found: " + novelId));
        
        location.setNovel(novel);
        return locationRepository.save(location);
    }
    
    @Transactional
    public Location updateLocation(String id, Location location) {
        Location existing = locationRepository.findById(id)
            .orElseThrow(() -> new RuntimeException("Location not found: " + id));
        
        existing.setName(location.getName());
        existing.setType(location.getType());
        existing.setDescription(location.getDescription());
        
        return locationRepository.save(existing);
    }
    
    @Transactional
    public void deleteLocation(String id) {
        locationRepository.deleteById(id);
    }
}
