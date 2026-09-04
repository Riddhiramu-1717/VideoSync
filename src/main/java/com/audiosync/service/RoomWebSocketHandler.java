package com.audiosync.service;

import com.audiosync.model.RoomState;
import com.audiosync.model.WsMessage;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.*;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.io.IOException;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Handles all real-time WebSocket events.
 *
 * Message types (sent as JSON):
 *   joinRoom  – { type, roomId, username }
 *   play      – { type, roomId, username, time }
 *   pause     – { type, roomId, username, time }
 *   chat      – { type, roomId, username, message }
 */
@Component
public class RoomWebSocketHandler extends TextWebSocketHandler {

    private static final Logger log = LoggerFactory.getLogger(RoomWebSocketHandler.class);

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final PlaybackService playbackService;

    // roomId → set of sessions currently in that room
    private final Map<String, Set<WebSocketSession>> roomSessions = new ConcurrentHashMap<>();

    // sessionId → username  (for disconnect handling)
    private final Map<String, String> sessionUsername = new ConcurrentHashMap<>();

    // sessionId → roomId    (for disconnect handling)
    private final Map<String, String> sessionRoom = new ConcurrentHashMap<>();

    public RoomWebSocketHandler(PlaybackService playbackService) {
        this.playbackService = playbackService;
    }

    // ─── Connection lifecycle ─────────────────────────────────────────────────

    @Override
    public void afterConnectionEstablished(WebSocketSession session) {
        log.info("WebSocket connected: {}", session.getId());
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        String username = sessionUsername.remove(session.getId());
        String roomId   = sessionRoom.remove(session.getId());

        if (username != null && roomId != null) {
            log.info("{} disconnected from room {}", username, roomId);
            playbackService.leaveRoom(roomId, username);
            removeFromRoom(roomId, session);
            broadcastToRoom(roomId, session, buildEvent("userLeft", roomId, username, null, 0));
        }
    }

    // ─── Incoming messages ────────────────────────────────────────────────────

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) throws Exception {
        WsMessage msg = objectMapper.readValue(message.getPayload(), WsMessage.class);

        switch (msg.getType()) {
            case "joinRoom" -> handleJoin(session, msg);
            case "play"     -> handlePlay(session, msg);
            case "pause"    -> handlePause(session, msg);
            case "chat"     -> handleChat(session, msg);
            case "setMedia" -> handleSetMedia(session, msg);
            default         -> log.warn("Unknown message type: {}", msg.getType());
        }
    }

    // ─── Event handlers ───────────────────────────────────────────────────────

    private void handleJoin(WebSocketSession session, WsMessage msg) {
        String roomId   = msg.getRoomId();
        String username = msg.getUsername();

        if (roomId == null || username == null) {
            sendToSession(session, buildEvent("error", null, null, "roomId and username are required", 0));
            return;
        }

        sessionUsername.put(session.getId(), username);
        sessionRoom.put(session.getId(), roomId);

        roomSessions.computeIfAbsent(roomId, k -> ConcurrentHashMap.newKeySet()).add(session);

        RoomState state = playbackService.joinRoom(roomId, username);
        log.info("{} joined room {}", username, roomId);

        // Tell others someone joined
        broadcastToRoom(roomId, session, buildEvent("userJoined", roomId, username, null, 0));

        // Send the new user the current playback/room state so they sync immediately
        sendToSession(session, buildSyncEvent(state, roomId, username));
    }

    private void handlePlay(WebSocketSession session, WsMessage msg) {
        if (!isInRoom(session, msg.getRoomId())) return;
        RoomState state = playbackService.play(msg.getRoomId(), msg.getTime());
        if (state == null) return; // room does not exist
        log.debug("Play in room {} at {}", msg.getRoomId(), msg.getTime());
        broadcastToRoom(msg.getRoomId(), session, buildPlaybackEvent("play", msg.getRoomId(), msg.getUsername(), msg.getTime(), state));
    }

    private void handlePause(WebSocketSession session, WsMessage msg) {
        if (!isInRoom(session, msg.getRoomId())) return;
        RoomState state = playbackService.pause(msg.getRoomId(), msg.getTime());
        if (state == null) return; // room does not exist
        log.debug("Pause in room {} at {}", msg.getRoomId(), msg.getTime());
        broadcastToRoom(msg.getRoomId(), session, buildPlaybackEvent("pause", msg.getRoomId(), msg.getUsername(), msg.getTime(), state));
    }

    private void handleSetMedia(WebSocketSession session, WsMessage msg) {
        if (!isInRoom(session, msg.getRoomId()) || msg.getMessage() == null) return;
        String mediaUrl = msg.getMessage().trim();

        // We store the canonical Youtube short URL so the frontend always builds /embed/<id>
        String videoId = extractYouTubeId(mediaUrl);
        if (videoId == null) {
            sendToSession(session, buildEvent("error", msg.getRoomId(), msg.getUsername(), "Invalid YouTube link", 0));
            return;
        }
        String canonical = "https://www.youtube.com/watch?v=" + videoId;

        RoomState state = playbackService.setMedia(msg.getRoomId(), canonical, 0);
        if (state == null) return;
        log.info("{} set media in room {}: {}", msg.getUsername(), msg.getRoomId(), canonical);
        // Tell everyone (including sender) to load and sync to the new video
        broadcastToRoom(msg.getRoomId(), session, buildMediaEvent(msg.getRoomId(), msg.getUsername(), canonical, state));
        sendToSession(session, buildMediaEvent(msg.getRoomId(), msg.getUsername(), canonical, state));
    }

    /**
     * Extract the raw YouTube video ID from a watch/shorts/youtu.be URL.
     * Returns null if it can't be extracted.
     */
    private static String extractYouTubeId(String url) {
        String u = url.trim();
        // youtu.be/<id>
        int be = u.indexOf("youtu.be/");
        if (be >= 0) {
            String id = u.substring(be + "youtu.be/".length());
            int q = id.indexOf('?');
            if (q >= 0) id = id.substring(0, q);
            int slash = id.indexOf('/');
            if (slash >= 0) id = id.substring(0, slash);
            return id.isEmpty() ? null : id;
        }
        // youtube.com/watch?v=<id> or /shorts/<id> or /embed/<id>
        int v = u.indexOf("v=");
        if (v >= 0) {
            String id = u.substring(v + 2);
            int amp = id.indexOf('&');
            if (amp >= 0) id = id.substring(0, amp);
            if (id.length() == 11) return id;
        }
        int shorts = u.indexOf("/shorts/");
        if (shorts >= 0) {
            String id = u.substring(shorts + "/shorts/".length());
            int q = id.indexOf('?');
            if (q >= 0) id = id.substring(0, q);
            if (id.length() == 11) return id;
        }
        int embed = u.indexOf("/embed/");
        if (embed >= 0) {
            String id = u.substring(embed + "/embed/".length());
            int q = id.indexOf('?');
            if (q >= 0) id = id.substring(0, q);
            if (id.length() == 11) return id;
        }
        return null;
    }

    private void handleChat(WebSocketSession session, WsMessage msg) {
        if (!isInRoom(session, msg.getRoomId()) || msg.getMessage() == null) return;
        log.debug("Chat from {} in {}: {}", msg.getUsername(), msg.getRoomId(), msg.getMessage());
        broadcastToRoom(msg.getRoomId(), session, buildEvent("chat", msg.getRoomId(), msg.getUsername(), msg.getMessage(), 0));
    }

    /**
     * Verify the session actually joined the given room before acting on it.
     * Prevents a client that never called joinRoom from broadcasting play/pause.
     */
    private boolean isInRoom(WebSocketSession session, String roomId) {
        return roomId != null && roomId.equals(sessionRoom.get(session.getId()));
    }

    // ─── Broadcast helpers ────────────────────────────────────────────────────

    /**
     * Send a message to every session in the room EXCEPT the sender.
     */
    private void broadcastToRoom(String roomId, WebSocketSession sender, String json) {
        Set<WebSocketSession> sessions = roomSessions.get(roomId);
        if (sessions == null) return;

        for (WebSocketSession s : sessions) {
            if (s.isOpen() && !s.getId().equals(sender.getId())) {
                sendToSession(s, json);
            }
        }
    }

    private void sendToSession(WebSocketSession session, String json) {
        try {
            if (session.isOpen()) {
                session.sendMessage(new TextMessage(json));
            }
        } catch (IOException e) {
            log.error("Failed to send to session {}: {}", session.getId(), e.getMessage());
        }
    }

    private void removeFromRoom(String roomId, WebSocketSession session) {
        Set<WebSocketSession> sessions = roomSessions.get(roomId);
        if (sessions != null) {
            sessions.remove(session);
            if (sessions.isEmpty()) roomSessions.remove(roomId);
        }
    }

    // ─── JSON builders ────────────────────────────────────────────────────────

    private String buildEvent(String type, String roomId, String username, String message, double time) {
        try {
            WsMessage out = new WsMessage();
            out.setType(type);
            out.setRoomId(roomId);
            out.setUsername(username);
            out.setMessage(message);
            out.setTime(time);
            return objectMapper.writeValueAsString(out);
        } catch (Exception e) {
            return "{}";
        }
    }

    private String buildSyncEvent(RoomState state, String roomId, String username) {
        try {
            // Send full state so a (re)connecting client can seek to the right position
            return objectMapper.writeValueAsString(Map.of(
                "type",     "sync",
                "roomId",   roomId,
                "username", username,
                "time",     state.getCurrentTime(),
                "playing",  state.isPlaying(),
                "mediaUrl", state.getMediaUrl() == null ? "" : state.getMediaUrl(),
                "users",    state.getUsers()
            ));
        } catch (Exception e) {
            return "{}";
        }
    }

    /**
     * Broadcast event for play/pause that also carries the current media URL
     * so a client that somehow missed the media can still load the right video.
     */
    private String buildPlaybackEvent(String type, String roomId, String username, double time, RoomState state) {
        try {
            return objectMapper.writeValueAsString(Map.of(
                "type",     type,
                "roomId",   roomId,
                "username", username,
                "time",     time,
                "mediaUrl", state.getMediaUrl() == null ? "" : state.getMediaUrl()
            ));
        } catch (Exception e) {
            return "{}";
        }
    }

    /**
     * Broadcast event telling everyone (including sender) to load a new media URL.
     */
    private String buildMediaEvent(String roomId, String username, String mediaUrl, RoomState state) {
        try {
            return objectMapper.writeValueAsString(Map.of(
                "type",     "media",
                "roomId",   roomId,
                "username", username,
                "mediaUrl", mediaUrl,
                "time",     state.getCurrentTime(),
                "playing",  state.isPlaying()
            ));
        } catch (Exception e) {
            return "{}";
        }
    }
}
