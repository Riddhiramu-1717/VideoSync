package com.audiosync.model;

public class WsMessage {

    private String type;       // "play", "pause", "chat", "joinRoom", "sync"
    private String roomId;
    private String username;
    private String message;    // for chat
    private double time;       // for play/pause

    public WsMessage() {}

    public String getType() { return type; }
    public void setType(String type) { this.type = type; }

    public String getRoomId() { return roomId; }
    public void setRoomId(String roomId) { this.roomId = roomId; }

    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }

    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message; }

    public double getTime() { return time; }
    public void setTime(double time) { this.time = time; }
}
