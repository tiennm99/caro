import { defineConfig } from 'vite';

/** The game server speaks WebSocket at /ratel; the page reaches it through its own origin. */
const proxy = {
  '/ratel': { target: 'ws://localhost:1999', ws: true }
};

export default defineConfig({
  server: { port: 5173, proxy },
  preview: { proxy }
});
