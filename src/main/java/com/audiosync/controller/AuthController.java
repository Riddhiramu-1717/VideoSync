package com.audiosync.controller;

import com.audiosync.service.UserService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * REST endpoints for authentication.
 * Matches the fetch("/signup") and fetch("/login") calls in signup.html exactly.
 */
@RestController
public class AuthController {

    private final UserService userService;

    public AuthController(UserService userService) {
        this.userService = userService;
    }

    /**
     * POST /signup
     * Body: { "username": "...", "password": "..." }
     * Returns plain-text responses to match the existing signup.html JS.
     */
    @PostMapping("/signup")
    public ResponseEntity<String> signup(@RequestBody Map<String, String> body) {
        String username = body.get("username");
        String password = body.get("password");

        if (username == null || username.isBlank() || password == null || password.isBlank()) {
            return ResponseEntity.badRequest().body("Username and password are required");
        }

        boolean created = userService.signup(username, password);
        if (!created) {
            return ResponseEntity.badRequest().body("User already exists");
        }

        return ResponseEntity.ok("Signup successful");
    }

    /**
     * POST /login
     * Body: { "username": "...", "password": "..." }
     */
    @PostMapping("/login")
    public ResponseEntity<String> login(@RequestBody Map<String, String> body) {
        String username = body.get("username");
        String password = body.get("password");

        if (username == null || password == null) {
            return ResponseEntity.badRequest().body("Username and password are required");
        }

        boolean valid = userService.login(username, password);
        if (!valid) {
            return ResponseEntity.status(401).body("Invalid credentials");
        }

        return ResponseEntity.ok("Login successful");
    }
}
