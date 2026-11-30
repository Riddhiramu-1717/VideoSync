package com.audiosync;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.web.socket.*;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;

import java.util.Map;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
public class LiveWebSocketSyncTest {

    @LocalServerPort
    private int port;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    public void testTwoClientsSynchronizedPlayback() throws Exception {
        String wsUrl = "ws://localhost:" + port + "/ws";
        StandardWebSocketClient client = new StandardWebSocketClient();

        BlockingQueue<String> aliceQueue = new LinkedBlockingQueue<>();
        BlockingQueue<String> bobQueue = new LinkedBlockingQueue<>();

        WebSocketSession aliceSession = client.execute(new TextWebSocketHandler() {
            @Override
            protected void handleTextMessage(WebSocketSession session, TextMessage message) {
                aliceQueue.add(message.getPayload());
            }
        }, wsUrl).get(5, TimeUnit.SECONDS);

        WebSocketSession bobSession = client.execute(new TextWebSocketHandler() {
            @Override
            protected void handleTextMessage(WebSocketSession session, TextMessage message) {
                bobQueue.add(message.getPayload());
            }
        }, wsUrl).get(5, TimeUnit.SECONDS);

        assertTrue(aliceSession.isOpen());
        assertTrue(bobSession.isOpen());

        String roomId = "room_" + System.currentTimeMillis();

        // 1. Alice joins room
        aliceSession.sendMessage(new TextMessage(objectMapper.writeValueAsString(Map.of(
            "type", "joinRoom",
            "roomId", roomId,
            "username", "Alice"
        ))));

        String aliceSyncMsg = aliceQueue.poll(4, TimeUnit.SECONDS);
        assertNotNull(aliceSyncMsg);
        Map<?, ?> aliceSync = objectMapper.readValue(aliceSyncMsg, Map.class);
        assertEquals("sync", aliceSync.get("type"));
        assertEquals(roomId, aliceSync.get("roomId"));

        // 2. Alice sets media
        String mediaUrl = "https://www.youtube.com/watch?v=dQw4w9WgXcQ";
        aliceSession.sendMessage(new TextMessage(objectMapper.writeValueAsString(Map.of(
            "type", "setMedia",
            "roomId", roomId,
            "username", "Alice",
            "message", mediaUrl
        ))));

        String mediaEventMsg = aliceQueue.poll(4, TimeUnit.SECONDS);
        assertNotNull(mediaEventMsg);
        Map<?, ?> mediaEvent = objectMapper.readValue(mediaEventMsg, Map.class);
        assertEquals("media", mediaEvent.get("type"));
        assertEquals(mediaUrl, mediaEvent.get("mediaUrl"));

        // 3. Bob joins room
        bobSession.sendMessage(new TextMessage(objectMapper.writeValueAsString(Map.of(
            "type", "joinRoom",
            "roomId", roomId,
            "username", "Bob"
        ))));

        // Alice receives userJoined notification
        String userJoinedMsg = aliceQueue.poll(4, TimeUnit.SECONDS);
        assertNotNull(userJoinedMsg);
        Map<?, ?> userJoined = objectMapper.readValue(userJoinedMsg, Map.class);
        assertEquals("userJoined", userJoined.get("type"));
        assertEquals("Bob", userJoined.get("username"));

        // Bob receives sync event with mediaUrl
        String bobSyncMsg = bobQueue.poll(4, TimeUnit.SECONDS);
        assertNotNull(bobSyncMsg);
        Map<?, ?> bobSync = objectMapper.readValue(bobSyncMsg, Map.class);
        assertEquals("sync", bobSync.get("type"));
        assertEquals(mediaUrl, bobSync.get("mediaUrl"));

        // 4. Alice clicks play at 10.5 seconds
        aliceSession.sendMessage(new TextMessage(objectMapper.writeValueAsString(Map.of(
            "type", "play",
            "roomId", roomId,
            "username", "Alice",
            "time", 10.5
        ))));

        // Bob must receive the play event with the exact time
        String bobPlayMsg = bobQueue.poll(4, TimeUnit.SECONDS);
        assertNotNull(bobPlayMsg);
        Map<?, ?> bobPlay = objectMapper.readValue(bobPlayMsg, Map.class);
        assertEquals("play", bobPlay.get("type"));
        assertEquals("Alice", bobPlay.get("username"));
        assertEquals(10.5, ((Number) bobPlay.get("time")).doubleValue(), 0.001);

        // 5. Bob seeks to 45.0 seconds
        bobSession.sendMessage(new TextMessage(objectMapper.writeValueAsString(Map.of(
            "type", "seek",
            "roomId", roomId,
            "username", "Bob",
            "time", 45.0
        ))));

        // Alice must receive the seek event
        String aliceSeekMsg = aliceQueue.poll(4, TimeUnit.SECONDS);
        assertNotNull(aliceSeekMsg);
        Map<?, ?> aliceSeek = objectMapper.readValue(aliceSeekMsg, Map.class);
        assertEquals("seek", aliceSeek.get("type"));
        assertEquals("Bob", aliceSeek.get("username"));
        assertEquals(45.0, ((Number) aliceSeek.get("time")).doubleValue(), 0.001);

        // 6. Alice pauses at 48.0 seconds
        aliceSession.sendMessage(new TextMessage(objectMapper.writeValueAsString(Map.of(
            "type", "pause",
            "roomId", roomId,
            "username", "Alice",
            "time", 48.0
        ))));

        // Bob must receive the pause event
        String bobPauseMsg = bobQueue.poll(4, TimeUnit.SECONDS);
        assertNotNull(bobPauseMsg);
        Map<?, ?> bobPause = objectMapper.readValue(bobPauseMsg, Map.class);
        assertEquals("pause", bobPause.get("type"));
        assertEquals("Alice", bobPause.get("username"));
        assertEquals(48.0, ((Number) bobPause.get("time")).doubleValue(), 0.001);

        // 7. A third client joins late while paused at 48.0s
        BlockingQueue<String> charlieQueue = new LinkedBlockingQueue<>();
        WebSocketSession charlieSession = client.execute(new TextWebSocketHandler() {
            @Override
            protected void handleTextMessage(WebSocketSession session, TextMessage message) {
                charlieQueue.add(message.getPayload());
            }
        }, wsUrl).get(5, TimeUnit.SECONDS);

        charlieSession.sendMessage(new TextMessage(objectMapper.writeValueAsString(Map.of(
            "type", "joinRoom",
            "roomId", roomId,
            "username", "Charlie"
        ))));

        String charlieSyncMsg = charlieQueue.poll(4, TimeUnit.SECONDS);
        assertNotNull(charlieSyncMsg);
        Map<?, ?> charlieSync = objectMapper.readValue(charlieSyncMsg, Map.class);
        assertEquals("sync", charlieSync.get("type"));
        assertEquals(48.0, ((Number) charlieSync.get("time")).doubleValue(), 0.001);
        assertEquals(false, charlieSync.get("playing"));

        aliceSession.close();
        bobSession.close();
        charlieSession.close();
    }
}
