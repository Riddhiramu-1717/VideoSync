package com.audiosync.service;

import com.audiosync.model.RoomState;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

@Service
public class PlaybackService {

    private static final String ROOM_KEY_PREFIX = "room:";

    private final RedisTemplate<String, RoomState> roomRedisTemplate;
    private final ConcurrentHashMap<String, Object> roomLocks = new ConcurrentHashMap<>();

    public PlaybackService(RedisTemplate<String, RoomState> roomRedisTemplate) {
        this.roomRedisTemplate = roomRedisTemplate;
    }

    private String key(String roomId) {
        return ROOM_KEY_PREFIX + roomId;
    }

    private Object getRoomLock(String roomId) {
        return roomLocks.computeIfAbsent(roomId, k -> new Object());
    }

    public RoomState getRoom(String roomId) {
        return roomRedisTemplate.opsForValue().get(key(roomId));
    }

    private void save(RoomState state) {
        roomRedisTemplate.opsForValue().set(key(state.getRoomId()), state);
    }

    public RoomState joinRoom(String roomId, String username) {
        synchronized (getRoomLock(roomId)) {
            RoomState state = getRoom(roomId);
            if (state == null) {
                state = new RoomState(roomId);
            }
            state.addUser(username);
            save(state);
            return state;
        }
    }

    public RoomState leaveRoom(String roomId, String username) {
        synchronized (getRoomLock(roomId)) {
            RoomState state = getRoom(roomId);
            if (state == null) return null;

            state.removeUser(username);

            if (state.isEmpty()) {
                roomRedisTemplate.delete(key(roomId));
                roomLocks.remove(roomId);
                return null;
            }

            save(state);
            return state;
        }
    }

    /**
     * Set/change the media (YouTube URL) for a room and reset playback to 0 paused.
     * Broadcast the new media so every client loads the same video.
     */
    public RoomState setMedia(String roomId, String mediaUrl, double time) {
        synchronized (getRoomLock(roomId)) {
            RoomState state = getRoom(roomId);
            if (state == null) return null;
            state.setMediaUrl(mediaUrl);
            state.setPlaying(false);
            state.setCurrentTime(time);
            save(state);
            return state;
        }
    }

    public RoomState play(String roomId, double time) {
        synchronized (getRoomLock(roomId)) {
            RoomState state = getRoom(roomId);
            if (state == null) return null;
            state.setPlaying(true);
            state.setCurrentTime(time);
            save(state);
            return state;
        }
    }

    public RoomState pause(String roomId, double time) {
        synchronized (getRoomLock(roomId)) {
            RoomState state = getRoom(roomId);
            if (state == null) return null;
            state.setPlaying(false);
            state.setCurrentTime(time);
            save(state);
            return state;
        }
    }

    public List<String> getActiveRooms() {
        Set<String> keys = roomRedisTemplate.keys(ROOM_KEY_PREFIX + "*");
        if (keys == null) return List.of();
        return keys.stream()
                   .map(k -> k.replace(ROOM_KEY_PREFIX, ""))
                   .collect(Collectors.toList());
    }
}
