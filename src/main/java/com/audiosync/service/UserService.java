package com.audiosync.service;

import com.audiosync.model.User;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

@Service
public class UserService {

    private static final String USER_KEY_PREFIX = "user:";

    private final RedisTemplate<String, User> userRedisTemplate;

    public UserService(RedisTemplate<String, User> userRedisTemplate) {
        this.userRedisTemplate = userRedisTemplate;
    }

    /**
     * Register a new user.
     * Returns true if created, false if username already exists.
     */
    public boolean signup(String username, String password) {
        String key = USER_KEY_PREFIX + username;
        Boolean exists = userRedisTemplate.hasKey(key);
        if (Boolean.TRUE.equals(exists)) {
            return false; // user already exists
        }
        // NOTE: In production, hash the password with BCrypt before storing.
        userRedisTemplate.opsForValue().set(key, new User(username, password));
        return true;
    }

    /**
     * Validate credentials.
     * Returns true if username/password match stored record.
     */
    public boolean login(String username, String password) {
        String key = USER_KEY_PREFIX + username;
        User stored = userRedisTemplate.opsForValue().get(key);
        if (stored == null) return false;
        return stored.getPassword().equals(password);
    }
}
