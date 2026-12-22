/**
 * Works out which WebSocket endpoint to use.
 * @module server-url
 */

/** Path of the game endpoint, on every host. */
const WS_PATH = '/ratel';

/**
 * Resolve the server WebSocket URL.
 * @param {{ protocol: string, host: string }} location - the page's location; host includes the port
 * @param {string} [override] - build-time VITE_WS_URL, used as is when set
 * @returns {string}
 */
export function resolveServerUrl(location, override) {
  if (override) return override;
  const scheme = location.protocol === 'https:' ? 'wss:' : 'ws:';
  return `${scheme}//${location.host}${WS_PATH}`;
}
