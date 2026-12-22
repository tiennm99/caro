# Deployment Guide

The client and the server meet at the WebSocket path `/ratel`. Pick one of three setups:

1. [Docker Compose](#docker-compose): everything on one port, plain HTTP
2. [Reverse proxy with TLS](#reverse-proxy-with-tls) in front of it
3. [Separately hosted client](#separately-hosted-client) that connects to a server elsewhere

The server keeps rooms and games in memory only. Restarting it ends every game.

## Docker Compose

```bash
docker compose up --build -d
```

| Service | Host port | Role |
|---------|-----------|------|
| `client` | `8080` | nginx: serves the page and passes `/ratel` on to `server` |
| `server` | `1999` | Game server, plain WebSocket; published for direct access only |

Open `http://localhost:8080/`. Players need only port `8080`.

`CARO_SERVER_ADDR` on the `client` service is the `host:port` of the game server. The host must be an IP address or a name that DNS resolves; names from `/etc/hosts` do not work.

```bash
docker compose logs -f server
docker compose down
```

## Reverse proxy with TLS

Run the Compose stack and send both the page and the WebSocket to port `8080`. An HTTPS page connects over `wss` by itself. `/ratel` needs the Upgrade headers and long timeouts, because a quiet game sends only a ping every 30 seconds and a heartbeat every 50.

```nginx
server {
    listen 443 ssl;
    server_name caro.example.com;

    ssl_certificate     /etc/ssl/certs/caro.example.com.pem;
    ssl_certificate_key /etc/ssl/private/caro.example.com.key;

    location / {
        proxy_pass http://127.0.0.1:8080;
        proxy_set_header Host $host;
    }

    location = /ratel {
        proxy_pass http://127.0.0.1:8080;
        proxy_http_version 1.1;
        proxy_set_header Upgrade $http_upgrade;
        proxy_set_header Connection "upgrade";
        proxy_set_header Host $host;
        proxy_read_timeout 3600s;
        proxy_send_timeout 3600s;
    }
}
```

Block ports `8080` and `1999` from outside, or publish them on the loopback address only (`"127.0.0.1:8080:80"` in `docker-compose.yml`), so that players cannot go around TLS.

## Separately hosted client

A static host cannot pass `/ratel` on, so the client needs the server's URL at build time:

```bash
npm --prefix client ci
VITE_WS_URL=wss://game.example.com/ratel npm --prefix client run build
```

Upload `client/dist/` to the static host. An HTTPS page may only open `wss` URLs, so the server needs a TLS proxy such as the one above; its `/ratel` block may point straight at port `1999`.

The build expects to be served from the root of its host. Inside GitHub Actions it is built for the path `/caro/` instead.

To run the server without the client:

```bash
docker compose up --build -d server
```

or, with Java 25:

```bash
./server/gradlew -p server clean build
java -jar server/build/libs/caro-server-0.0.1.jar -p 1999
```

## Troubleshooting

- **"Connection lost. Reconnecting…" stays on the page:** `/ratel` does not reach the server. With Compose, check `docker compose ps` and `docker compose logs server`. Behind a proxy, check the Upgrade headers.
- **Connections drop at a regular interval:** a proxy in between has a short idle timeout. The server sends a ping after 30 quiet seconds, so anything longer than that is enough.
- **Port already in use:** change the host side of the port in `docker-compose.yml`, or pass another port with `-p`.
