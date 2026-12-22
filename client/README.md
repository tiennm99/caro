# Gomoku Web Client

Phaser 3 web client for the Gomoku game server.

## Requirements

- Node.js 22.22.2+ or 24.15+
- A game server listening on port `1999` (see the [root README](../README.md))

## Setup

```bash
npm install
npm run dev
```

Open `http://localhost:5173` in your browser.

## Server Connection

The client opens a WebSocket at `/ratel` on the page's own origin: `wss://` on
an HTTPS page, `ws://` otherwise, on the same host and port as the page. Whatever
serves the page has to pass `/ratel` on to the game server:

- `npm run dev` and `npm run preview` proxy it to `ws://localhost:1999`.
- The Docker image's nginx proxies it to `CARO_SERVER_ADDR`.

To connect somewhere else, for example from a static host that cannot proxy, set
the full URL when building:

```bash
VITE_WS_URL=wss://game.example.com/ratel npm run build
```

## Docker Image

The image serves the client on port `80`.

| Variable | Kind | Default | Description |
|----------|------|---------|-------------|
| `CARO_SERVER_ADDR` | runtime env | `server:1999` | Game server as `host:port`; the host is an IP address or a name that DNS resolves |
| `VITE_WS_URL` | build arg | unset | Connect to this URL instead of the page's own origin |

## Scripts

| Command | Description |
|---------|-------------|
| `npm run dev` | Start development server with HMR (port 5173) |
| `npm run build` | Build for production (`dist/`) |
| `npm run preview` | Preview production build locally (port 4173) |
| `npm test` | Run the unit tests (Vitest) |
| `npm run proto:gen` | Regenerate `src/generated/` from the server's `.proto` files |

## Tech Stack

- [Phaser 3](https://phaser.io/) — HTML5 game engine
- [Vite](https://vite.dev/) — build tool
- [Vitest](https://vitest.dev/) — unit tests
- Vanilla JavaScript with JSDoc annotations
