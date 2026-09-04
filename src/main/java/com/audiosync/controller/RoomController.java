package com.audiosync.controller;

import com.audiosync.service.PlaybackService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * REST endpoints for room information.
 * GET /rooms → returns list of active room IDs.
 */
@RestController
public class RoomController {

    private final PlaybackService playbackService;

    public RoomController(PlaybackService playbackService) {
        this.playbackService = playbackService;
    }

    @GetMapping("/rooms")
    public List<String> getActiveRooms() {
        return playbackService.getActiveRooms();
    }
}
