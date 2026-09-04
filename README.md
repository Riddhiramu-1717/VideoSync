# Audio Sync — Spring Boot Edition

Real-time synchronized audio listening with rooms, chat, and playback sync.

## Tech Stack
| Layer | Technology |
|---|---|
| Backend | Java 17 + Spring Boot 3 |
| Real-time | Spring WebSocket (replaces Socket.io) |
| State store | Redis via Spring Data Redis |
| Auth | Custom REST endpoints (signup/login) |
| Frontend | Vanilla HTML/CSS/JS with native WebSocket API |

## Project Structure
```
src/main/java/com/audiosync/
├── AudioSyncApplication.java       ← entry point
├── config/
│   ├── WebSocketConfig.java        ← registers /ws endpoint
│   ├── RedisConfig.java            ← Redis bean setup
│   └── SecurityConfig.java         ← disables Spring Security defaults
├── controller/
│   ├── AuthController.java         ← POST /signup, POST /login
│   ├── RoomController.java         ← GET /rooms
│   └── PageController.java         ← GET /, GET /app
├── service/
│   ├── RoomWebSocketHandler.java   ← all real-time WS logic
│   ├── PlaybackService.java        ← room state via Redis
│   └── UserService.java            ← user CRUD via Redis
└── model/
    ├── User.java
    ├── RoomState.java
    └── WsMessage.java

src/main/resources/static/
├── index.html      ← audio player (uses native WebSocket)
├── signup.html     ← login / signup page
└── song.ogg        ← place your audio file here
```

## Prerequisites
- Java 17+
- Maven 3.8+
- Redis running on localhost:6379

### Start Redis (if not already running)
```bash
# macOS
brew services start redis

# Ubuntu / Debian
sudo systemctl start redis

# Docker
docker run -d -p 6379:6379 redis:alpine
```

## Run the App
```bash
# 1. Place song.ogg in src/main/resources/static/
# 2. Build and run
mvn spring-boot:run
```

Open http://localhost:8080

## How It Works

### Authentication
- `POST /signup` — stores username + password in Redis (`user:<username>` key)
- `POST /login`  — validates credentials against Redis

> **Security note:** passwords are stored in plain text for this demo.
> In production, hash them with BCrypt.

### Real-time Sync (WebSocket)
Clients connect to `ws://localhost:8080/ws` and exchange JSON messages:

| Message type | Direction | Payload |
|---|---|---|
| `joinRoom` | client → server | `{ roomId, username }` |
| `play` | client → server | `{ roomId, username, time }` |
| `pause` | client → server | `{ roomId, username, time }` |
| `chat` | client → server | `{ roomId, username, message }` |
| `sync` | server → client | `{ time, playing }` — sent on join |
| `userJoined` | server → others | `{ username }` |
| `userLeft` | server → others | `{ username }` |

### State Management (Redis)
- Room state (`currentTime`, `isPlaying`, `users[]`) is stored under `room:<roomId>`
- When the last user leaves, the key is deleted automatically

## Extending the Project

### Add FFmpeg audio preprocessing
```java
ProcessBuilder pb = new ProcessBuilder(
    "ffmpeg", "-i", inputPath, "-codec:a", "libvorbis", outputPath
);
pb.start().waitFor();
```

### Add Firebase Storage
Add the Firebase Admin SDK to pom.xml and inject `FirebaseStorage` into a `MediaService`.

### Add BCrypt password hashing
```xml
<dependency>
    <groupId>org.springframework.security</groupId>
    <artifactId>spring-security-crypto</artifactId>
</dependency>
```
Then use `new BCryptPasswordEncoder().encode(password)` in `UserService`.
