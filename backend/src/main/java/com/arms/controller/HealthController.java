package com.arms.controller;

import com.arms.repository.UserRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** Public liveness check that also touches the database, so the live link shows the DB is connected. */
@RestController
public class HealthController {

    private final UserRepository userRepository;

    public HealthController(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @GetMapping("/api/health")
    public Map<String, Object> health() {
        userRepository.count();
        return Map.of("status", "UP", "database", "UP");
    }
}
