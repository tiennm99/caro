# System Architecture

The browser client and the game server exchange protobuf messages over one WebSocket. The server owns all game state and keeps it in memory; the client draws what it is told.

```
Browser ── page, /ratel ──> nginx or Vite ── /ratel ──> Netty server :1999
```

Message definitions: [request.proto](../server/src/main/proto/request.proto) and [response.proto](../server/src/main/proto/response.proto).

## Server

Java 25 and Netty, under `server/src/main/java/com/miti99/caro/`.

| Part | Role |
|------|------|
| `server/proxy/` | `WebsocketProxy` opens the port; `WebsocketChannelInitializer` sets the frame limit and idle timeouts |
| `server/handler/WebsocketTransferHandler` | Registers a client and parses its frames |
| `server/GameThread` | The one thread that reads and changes rooms |
| `server/event/` | `RequestConverter` turns a message into a record, `RequestDispatcher` picks its handler |
| `server/room/` | `RoomMembership` (who is in a room), `GameFlow` (start, moves, end), `RoomMessages` (broadcasts), `RobotScheduler` (AI turns) |
| `server/timer/RoomClearTask` | Closes idle rooms |
| `common/` | `Board` (stones and win detection), `Room`, `GomokuHelper` (applies a move to a room), and the AI in `GomokuAI` |

Requests, disconnects, AI moves and the idle sweep run one after another on `GameThread`, so game code needs no locks.

## Client

Phaser 3 and Vite, under `client/src/`.

| Part | Role |
|------|------|
| `services/connection-service.js` | WebSocket, heartbeat, reconnect; emits every response on `services/event-bus.js` |
| `services/game-state-service.js` | The state of the current room and game |
| `scenes/` | Boot, menu and game scenes; the board and stones in `objects/` are drawn on the canvas |
| `ui/` | Menus, HUD, result card and messages, as DOM elements over the canvas |
| `game/` | Pure rules, such as finding the winning line |
| `generated/` | Protocol code made from the proto files by `npm run proto:gen` |

## Connection lifecycle

1. After the handshake the server sends the client its id and asks for a nickname of 1 to 10 characters.
2. The client sends a heartbeat every 50 seconds. The server closes a connection after 150 seconds without data, and sends a ping when it has written nothing for 30 seconds.
3. A frame above 1024 bytes closes the connection. An unreadable frame is ignored.
4. Every connection is a new client. After a reconnect the web client sends its nickname again and returns to the lobby.

## Room lifecycle

| Status | Meaning |
|--------|---------|
| `WAITING` | One player is seated |
| `PLAYING` | Two players are seated and the game is on |
| `FINISHED` | The game is over; the room stays open for a rematch |

- A client is seated in or watching at most one room. Entering another room leaves the first.
- The room closes when a seated player leaves or disconnects, or after 10 minutes without a join, game start, move or rematch vote. Everyone in it is told why.
- A spectator may enter in any status, receives the moves so far, and leaves without affecting the game.
- A rematch starts when every human player has asked for it. Colours swap.

## AI

The AI scores each empty cell near a stone by the lines it would make or block.

| Level | Play |
|-------|------|
| Easy | Completes its own five, blocks the opponent's half of the time, otherwise picks a random nearby cell |
| Medium | Picks the best-scoring cell, at random among near-equal ones |
| Hard | Alpha-beta search up to 4 moves deep over the 12 best cells, within 300 ms |

The search runs on its own threads with a copy of the board. Its move is played at least 400 ms after the turn begins. Closing a room drops its search if it has not started yet.
