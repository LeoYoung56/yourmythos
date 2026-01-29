package io.agentscope.yourmythos.web.controller;

import io.agentscope.yourmythos.model.Location;
import io.agentscope.yourmythos.service.LocationService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/novels/{novelId}/locations")
public class LocationController {
    
    @Autowired
    private LocationService locationService;
    
    /**
     * 获取小说的所有地点
     */
    @GetMapping
    public ResponseEntity<List<Location>> getLocations(@PathVariable String novelId) {
        return ResponseEntity.ok(locationService.getLocationsByNovelId(novelId));
    }
    
    /**
     * 根据ID获取地点
     */
    @GetMapping("/{locationId}")
    public ResponseEntity<Location> getLocation(
            @PathVariable String novelId,
            @PathVariable String locationId) {
        return locationService.getLocationById(locationId)
            .map(ResponseEntity::ok)
            .orElse(ResponseEntity.notFound().build());
    }
    
    /**
     * 根据名称获取地点
     */
    @GetMapping("/name/{name}")
    public ResponseEntity<Location> getLocationByName(
            @PathVariable String novelId,
            @PathVariable String name) {
        return locationService.getLocationByName(novelId, name)
            .map(ResponseEntity::ok)
            .orElse(ResponseEntity.notFound().build());
    }
    
    /**
     * 创建新地点
     */
    @PostMapping
    public ResponseEntity<Location> createLocation(
            @PathVariable String novelId,
            @RequestBody Location location) {
        try {
            Location created = locationService.createLocation(novelId, location);
            return ResponseEntity.ok(created);
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().build();
        }
    }
    
    /**
     * 更新地点
     */
    @PutMapping("/{locationId}")
    public ResponseEntity<Location> updateLocation(
            @PathVariable String novelId,
            @PathVariable String locationId,
            @RequestBody Location location) {
        try {
            Location updated = locationService.updateLocation(locationId, location);
            return ResponseEntity.ok(updated);
        } catch (RuntimeException e) {
            return ResponseEntity.notFound().build();
        }
    }
    
    /**
     * 删除地点
     */
    @DeleteMapping("/{locationId}")
    public ResponseEntity<Void> deleteLocation(
            @PathVariable String novelId,
            @PathVariable String locationId) {
        try {
            locationService.deleteLocation(locationId);
            return ResponseEntity.ok().build();
        } catch (RuntimeException e) {
            return ResponseEntity.notFound().build();
        }
    }
}
