package com.github.n_ry.backend.minecraft_server.controller;

import com.github.n_ry.backend.minecraft_server.service.MinecraftServerService;
import com.github.n_ry.backend.minecraft_server.service.WorldTaskRunner;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/server")
public class MinecraftServerController {
    private final MinecraftServerService serverService;
    private final WorldTaskRunner taskRunner;

    public MinecraftServerController(MinecraftServerService serverService, WorldTaskRunner taskRunner) {
        this.serverService = serverService;
        this.taskRunner = taskRunner;
    }

    @GetMapping("/status")
    public ResponseEntity<Map<String, Object>> getStatus() {
        String status = serverService.getDetailedStatus(); 
        return ResponseEntity.ok(Map.of("status", status, "operation", taskRunner.getOperation()));
    }

    @GetMapping("/logs")
    public ResponseEntity<List<String>> getLogs() {
        List<String> logs = serverService.getLatestLogs(100);
        return ResponseEntity.ok(logs);
    }

    @PostMapping("/start")
    public ResponseEntity<Map<String, String>> runServer() {
        boolean success = serverService.run();

        System.out.println("run server");

        if (success) {
            return ResponseEntity.ok(Map.of("message", "Server is starting..."));
        } else {
            return ResponseEntity.badRequest().body(Map.of("error", "Server is already running or failed to start."));
        }
    }

    @PostMapping("/stop")
    public ResponseEntity<Map<String, String>> stopServer() {
        boolean success = serverService.stop();

        System.out.println("stop server");

        if (success) {
            return ResponseEntity.ok(Map.of("message", "Server is stopping..."));
        } else {
            return ResponseEntity.badRequest().body(Map.of("error", "Server is not running."));
        }
    }

    @PostMapping("/command")
    public ResponseEntity<Map<String, String>> sendCommand(
            @RequestBody Map<String, String> request
    ) {
        String command = request.get("command");

        if (command == null || command.trim().isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("error", "Command cannot be empty."));
        }

        boolean success = serverService.sendCommand(command);
        if (success) {
            return ResponseEntity.ok(Map.of("message", "Command executed."));
        } else {
            return ResponseEntity.badRequest().body(Map.of("error", "Server is not running or failed to send command."));
        }
    }

    @GetMapping("/metrics")
    public ResponseEntity<Map<String, Object>> getMetrics() {
        Map<String, Object> metrics = serverService.getServerMetrics();
        return ResponseEntity.ok(metrics);
    }
}
