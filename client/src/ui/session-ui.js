/**
 * Session UI — what happens when a room closes or the connection drops: the
 * message, the way back to the lobby, the reconnecting banner and the tab title.
 * @module session-ui
 */

import { connectionService } from '../services/connection-service.js';
import { eventBus } from '../services/event-bus.js';
import { gameState } from '../services/game-state-service.js';
import { saveNickname } from '../services/preferences.js';
import { ClientEventCode, LocalEvent } from '../config/protocol-constants.js';
import { showToast } from './toast.js';

const BASE_TITLE = document.title;

/** @type {string|null} - shown once the lobby is back after a reconnect */
let reconnectNotice = null;
let greetedBefore = false;

/**
 * Describe a ClientExit for the player who receives it.
 * @param {{ reason: string, exitClientId: number, exitClientNickname: string }} data
 * @param {number|null} ownClientId
 * @returns {string|null} null when the exit is the player's own
 */
export function describeExit(data, ownClientId) {
  if (data.reason === 'IDLE_TIMEOUT') return 'The room was closed for inactivity';
  if (data.exitClientId === ownClientId) return null;
  const name = data.exitClientNickname || 'The other player';
  return data.reason === 'DISCONNECTED' ? `${name} disconnected` : `${name} left the room`;
}

/** Drop the room locally and show the lobby. */
function returnToLobby() {
  gameState.reset();
  eventBus.emit(LocalEvent.GO_TO_LOBBY, null);
}

/**
 * Leave the current room, as a player or as a spectator. When the server has
 * already closed the room, or cannot be reached, the lobby opens right away.
 */
export function leaveRoom() {
  if (!gameState.inRoom || !gameState.connected) returnToLobby();
  else if (gameState.isSpectating) connectionService.sendWatchGameExit();
  else connectionService.sendClientExit();
}

/** Flag the user's turn in the tab title while the tab is in the background. */
function updateTitle() {
  const flagged = document.hidden && gameState.hasGame && gameState.canMove();
  document.title = flagged ? `● Your turn – ${BASE_TITLE}` : BASE_TITLE;
}

/** @param {boolean} visible */
function toggleBanner(visible) {
  const existing = document.getElementById('connection-banner');
  if (!visible) {
    if (existing) existing.remove();
    return;
  }
  if (existing) return;
  const banner = document.createElement('div');
  banner.id = 'connection-banner';
  banner.setAttribute('role', 'status');
  banner.textContent = 'Connection lost. Reconnecting…';
  document.body.appendChild(banner);
}

eventBus.on(ClientEventCode.CLIENT_EXIT, (data) => {
  const message = describeExit(data, gameState.clientId);
  if (message) showToast(message, 'info');
  if (message && gameState.result) {
    // The game was already over: keep the result on screen, without a rematch.
    gameState.inRoom = false;
    gameState.roomClosedNote = message;
    eventBus.emit(LocalEvent.ROOM_CLOSED, null);
    return;
  }
  returnToLobby();
});

eventBus.on(ClientEventCode.ROOM_PLAY_FAIL_INEXIST, () => {
  showToast('This game no longer exists', 'error');
  returnToLobby();
});

eventBus.on(LocalEvent.WS_DISCONNECTED, () => toggleBanner(true));

// Every connection is a new client for the server, with no nickname and no room.
eventBus.on(ClientEventCode.CLIENT_CONNECT, () => {
  toggleBanner(false);
  if (greetedBefore && gameState.nickname) {
    if (!gameState.inRoom) reconnectNotice = 'Reconnected';
    else if (gameState.hasGame) reconnectNotice = 'The connection was lost and the game ended';
    else reconnectNotice = 'The connection was lost and the room was closed';
  }
  greetedBefore = true;
  gameState.reset();
});

// invalidLength 0 is the prompt sent on connect; above 0 it is a rejection,
// which menu-ui handles.
eventBus.on(ClientEventCode.NICKNAME_SET, (data) => {
  if (data.invalidLength === 0 && gameState.nickname) connectionService.sendNickname(gameState.nickname);
});

// The server accepted the nickname.
eventBus.on(ClientEventCode.SHOW_OPTIONS, () => {
  saveNickname(gameState.nickname);
  eventBus.emit(LocalEvent.GO_TO_LOBBY, null);
  if (reconnectNotice) showToast(reconnectNotice, 'info');
  reconnectNotice = null;
});

for (const event of [
  ClientEventCode.GAME_STARTING,
  ClientEventCode.GAME_MOVE_SUCCESS,
  ClientEventCode.GAME_OVER,
  LocalEvent.WS_DISCONNECTED,
  LocalEvent.GO_TO_LOBBY,
]) eventBus.on(event, updateTitle);
document.addEventListener('visibilitychange', updateTitle);
