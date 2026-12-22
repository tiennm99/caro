# Build stage: Vite production build
FROM node:22-alpine AS build
WORKDIR /build

COPY package.json package-lock.json ./
RUN npm ci

COPY index.html vite.config.js ./
COPY src src
# Optional: connect to this WebSocket URL instead of the page's own origin
ARG VITE_WS_URL
RUN npm run build

# Runtime stage: nginx serves static assets and proxies /ratel to the game server
FROM nginx:alpine
COPY --from=build /build/dist /usr/share/nginx/html
COPY nginx.conf.template /etc/nginx/templates/default.conf.template

# Game server as host:port. The host must be an IP address or a name that DNS knows.
ENV CARO_SERVER_ADDR=server:1999
ENV NGINX_ENTRYPOINT_LOCAL_RESOLVERS=1
ENV NGINX_ENVSUBST_FILTER="^(CARO_SERVER_ADDR|NGINX_LOCAL_RESOLVERS)\$"

EXPOSE 80
