package com.audiosync;

import com.audiosync.model.RoomState;
import com.audiosync.service.PlaybackService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
public class PlaybackSyncTest {

    @Autowired
    private PlaybackService playbackService;

    @Test
    public void testRoomStateDynamicTimeCalculation() throws InterruptedException {
        RoomState state = new RoomState("test-room-calc");
        state.setCurrentTime(10.0);
        state.setPlaying(false);
        assertEquals(10.0, state.getCalculatedCurrentTime(), 0.001);

        // Start playing
        state.setPlaying(true);
        state.setLastPlayTimestamp(System.currentTimeMillis());
        Thread.sleep(150);

        double elapsed = state.getCalculatedCurrentTime();
        assertTrue(elapsed >= 10.14, "Expected elapsed >= 10.14 but got " + elapsed);

        // Pause at elapsed
        state.setPlaying(false);
        state.setCurrentTime(elapsed);
        state.setLastPlayTimestamp(0);
        double pausedTime = state.getCalculatedCurrentTime();
        Thread.sleep(50);
        assertEquals(pausedTime, state.getCalculatedCurrentTime(), 0.001);
    }

    @Test
    public void testPlaybackServiceLifecycleAndSync() throws InterruptedException {
        String roomId = "sync-test-room-" + System.currentTimeMillis();

        // 1. User Alice joins
        RoomState state1 = playbackService.joinRoom(roomId, "Alice");
        assertNotNull(state1);
        assertTrue(state1.hasUser("Alice"));
        assertFalse(state1.isPlaying());
        assertEquals(0.0, state1.getCalculatedCurrentTime(), 0.001);

        // 2. Set media
        state1 = playbackService.setMedia(roomId, "https://www.youtube.com/watch?v=dQw4w9WgXcQ", 0.0);
        assertNotNull(state1);
        assertEquals("https://www.youtube.com/watch?v=dQw4w9WgXcQ", state1.getMediaUrl());
        assertFalse(state1.isPlaying());

        // 3. Play at time = 5.0
        state1 = playbackService.play(roomId, 5.0);
        assertTrue(state1.isPlaying());
        assertTrue(state1.getLastPlayTimestamp() > 0);

        // Simulate 200ms playback
        Thread.sleep(200);

        // 4. User Bob joins while video is playing
        RoomState state2 = playbackService.joinRoom(roomId, "Bob");
        assertTrue(state2.hasUser("Bob"));
        assertTrue(state2.hasUser("Alice"));
        assertTrue(state2.isPlaying());
        double bobJoinedTime = state2.getCalculatedCurrentTime();
        assertTrue(bobJoinedTime >= 5.18, "Bob should receive calculated elapsed time >= 5.18, but got: " + bobJoinedTime);

        // 5. Seek to 45.0
        RoomState state3 = playbackService.seek(roomId, 45.0);
        assertEquals(45.0, state3.getCurrentTime(), 0.001);
        assertTrue(state3.isPlaying());
        assertTrue(state3.getLastPlayTimestamp() > 0);

        // 6. Pause at 50.0
        RoomState state4 = playbackService.pause(roomId, 50.0);
        assertFalse(state4.isPlaying());
        assertEquals(50.0, state4.getCalculatedCurrentTime(), 0.001);

        // Cleanup
        playbackService.leaveRoom(roomId, "Alice");
        playbackService.leaveRoom(roomId, "Bob");
    }
}
