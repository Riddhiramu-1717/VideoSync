package com.audiosync.model;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

public class RoomState implements Serializable {

    private String roomId;
    private double currentTime;
    private boolean playing;
    private List<String> users;
    private String mediaUrl;

    public RoomState() {
        this.users = new ArrayList<>();
        this.currentTime = 0.0;
        this.playing = false;
    }

    public RoomState(String roomId) {
        this();
        this.roomId = roomId;
    }

    public String getRoomId() { return roomId; }
    public void setRoomId(String roomId) { this.roomId = roomId; }

    public double getCurrentTime() { return currentTime; }
    public void setCurrentTime(double currentTime) { this.currentTime = currentTime; }

    public boolean isPlaying() { return playing; }
    public void setPlaying(boolean playing) { this.playing = playing; }

    public List<String> getUsers() { return users; }
    public void setUsers(List<String> users) { this.users = users; }

    public String getMediaUrl() { return mediaUrl; }
    public void setMediaUrl(String mediaUrl) { this.mediaUrl = mediaUrl; }

    public synchronized void addUser(String username) {
        if (!users.contains(username)) users.add(username);
    }

    public synchronized void removeUser(String username) {
        users.remove(username);
    }

    public synchronized boolean isEmpty() {
        return users.isEmpty();
    }

    public synchronized boolean hasUser(String username) {
        return users.contains(username);
    }
}
