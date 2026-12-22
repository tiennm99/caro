# Caro (Gomoku)

A multiplayer Gomoku (Five-in-a-Row) game with client-server architecture. Play in the browser against other players or an AI.

Built on [Netty](https://netty.io/) (server) and [Phaser 3](https://phaser.io/) (client).

## Features

- **15x15 board**, five or more in a row wins
- **Player vs Player** in rooms, with rematches that swap colours
- **Player vs AI** on Easy, Medium or Hard
- **Spectators** can watch any game, in progress or finished
- **Desktop and phone** layouts, move history, sound, automatic reconnect to the lobby

## Quick Start (Docker Compose)

```bash
git clone https://github.com/tiennm99/caro.git
cd caro
docker compose up --build -d
```

Open `http://localhost:8080/`. The page and its WebSocket share that one address: nginx in the client container passes `/ratel` on to the game server. Port `1999` also reaches the server directly.

For TLS, a reverse proxy or a separately hosted client, see the [deployment guide](docs/deployment-guide.md).

## Quick Start (Local)

Needs **Java 25** and **Node.js** 22.22.2+ or 24.15+. The Gradle wrapper is included.

Start the server:

```bash
./server/gradlew -p server clean build
java -jar server/build/libs/caro-server-0.0.1.jar -p 1999
```

On Windows use `server\gradlew.bat` instead of `./server/gradlew`. `-p` (or `-port`) sets the port and defaults to `1999`.

In another terminal, start the client:

```bash
npm --prefix client ci
npm --prefix client run dev
```

Open `http://localhost:5173`. The dev server passes `/ratel` on to `localhost:1999`. To play against yourself, open two tabs.

## Game Rules

- Players take turns placing **black** and **white** stones; **black moves first**
- The first unbroken line of **5 or more** stones, horizontal, vertical or diagonal, wins
- The game is a **draw** when all 225 positions are filled

## Rooms and Connections

- A client is in one room at a time, either seated or watching. Entering another room leaves the first.
- When a seated player leaves or disconnects, the room closes for everyone. A spectator can leave without affecting the game.
- A room with no activity for 10 minutes is closed.
- The server closes a connection after 150 seconds without data from it; the client sends a heartbeat every 50 seconds.
- A reconnecting client is a new client: it is back in the lobby, and an interrupted game is lost. Nothing is stored on disk.

## Project Structure

```
server/   Netty game server (Java 25, Gradle)
client/   Web client (Phaser 3, Vite, vanilla JavaScript)
docs/     Architecture and deployment
```

How the parts work together is in [docs/system-architecture.md](docs/system-architecture.md). Client scripts and settings are in [client/README.md](client/README.md).

## Client Configuration

By default the client connects to `/ratel` on the page's own host, with `wss` on HTTPS pages. To use another server, set the full URL at build time:

```bash
VITE_WS_URL=wss://game.example.com/ratel npm --prefix client run build
```

## Protocol

Client and server exchange binary WebSocket frames at `/ratel`, each one a protobuf message. The `oneof` case of the wrapper message is the event type.

- [`Request`](server/src/main/proto/request.proto), client to server: `heartbeat`, `set_nickname`, `create_room`, `create_pve_room`, `get_rooms`, `join_room`, `game_ready`, `game_move`, `watch_game`, `watch_game_exit`, `client_exit`
- [`Response`](server/src/main/proto/response.proto), server to client: `client_connect`, `nickname_set`, `show_options`, `show_rooms`, `room_create_success`, `room_join_success`, `room_join_fail_full`, `room_join_fail_not_found`, `room_play_fail_not_found`, `game_starting`, `game_ready`, `game_move_success`, `game_move_invalid`, `game_move_occupied`, `game_move_out_of_bounds`, `game_move_not_your_turn`, `game_over`, `pve_difficulty_not_support`, `watch_game_success`, `client_exit`

Each room in `show_rooms` has a `status`: `WAITING`, `PLAYING` or `FINISHED`. `client_exit` has a `reason`: `LEFT`, `DISCONNECTED` or `IDLE_TIMEOUT`.

## Contributing

Run the checks that CI runs:

```bash
./server/gradlew -p server clean build
npm --prefix client test
npm --prefix client run build
docker compose build
```

- CI also starts the built images and checks that the page loads and `/ratel` accepts a WebSocket.
- After changing a `.proto` file, run `npm --prefix client run proto:gen` and commit the result. CI fails when `client/src/generated/` is out of date.
- Server code that reads or changes a room runs on `GameThread`, and only `RoomMembership` changes who is in a room.
- The client is plain JavaScript modules with JSDoc and kebab-case file names. Pass every nickname and other server string through `escapeHtml` before putting it in HTML.
- Commit messages follow [Conventional Commits](https://www.conventionalcommits.org/).

## Credits

This project is based on [Ratel](https://github.com/ainilili/ratel) by [ainilili](https://github.com/ainilili), originally a Chinese Landlords (Dou Di Zhu) card game. It has been converted to Gomoku (Five-in-a-Row) with a new web client.

- **Original project**: [ainilili/ratel](https://github.com/ainilili/ratel) — Netty-based multiplayer game framework
- **Networking**: [Netty](https://netty.io/) — asynchronous event-driven network framework
- **Web game engine**: [Phaser 3](https://phaser.io/) — HTML5 game framework
- **Client build tool**: [Vite](https://vite.dev/) — next-generation client tooling
- **Server build tool**: [Gradle](https://gradle.org/) with [Shadow plugin](https://gradleup.com/shadow/) for fat jars

## License

Licensed under the [Apache License 2.0](LICENSE).
