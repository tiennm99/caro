/**
 * Menu UI — DOM overlay for nickname, lobby, PVP/PVE menus, room list, waiting room.
 * @module menu-ui
 */

import { connectionService } from '../services/connection-service.js';
import { eventBus } from '../services/event-bus.js';
import { gameState } from '../services/game-state-service.js';
import { ClientEventCode } from '../config/protocol-constants.js';
import { loadNickname } from '../services/preferences.js';
import { isValidNickname, MAX_NICKNAME_LENGTH, NICKNAME_RULE } from '../game/nickname.js';
import { canJoin, canWatch, sortRooms } from '../game/room-list.js';
import { escapeHtml } from './escape-html.js';
import { leaveRoom } from './session-ui.js';
import { showToast } from './toast.js';

const overlay = () => document.getElementById('ui-overlay');

/**
 * Show a screen in the overlay.
 * @param {string} html - text from players or the server must go through escapeHtml
 */
function showOverlay(html) {
  const el = overlay();
  el.innerHTML = html;
  el.style.display = 'flex';
}

/** Hide the overlay. */
export function hideOverlay() {
  const el = overlay();
  el.innerHTML = '';
  el.style.display = 'none';
}

/** Show nickname entry screen. */
export function showNicknameScreen() {
  showOverlay(`
    <div class="menu-panel">
      <h1 class="menu-title">Gomoku</h1>
      <p class="menu-subtitle">Five in a row wins</p>
      <input type="text" id="input-nickname" class="menu-input" placeholder="Enter nickname (max ${MAX_NICKNAME_LENGTH})…"
        maxlength="${MAX_NICKNAME_LENGTH}" value="${escapeHtml(loadNickname())}" />
      <button id="btn-play" class="menu-btn primary">Play</button>
    </div>
  `);
  const input = document.getElementById('input-nickname');
  const btn = document.getElementById('btn-play');
  const submit = () => {
    const name = input.value.trim();
    if (!isValidNickname(name)) {
      showToast(NICKNAME_RULE, 'error');
      return;
    }
    gameState.nickname = name;
    connectionService.sendNickname(name);
  };
  btn.addEventListener('click', submit);
  input.addEventListener('keydown', (e) => { if (e.key === 'Enter') submit(); });
  input.focus();
}

/** Show lobby (main menu). */
export function showLobby() {
  showOverlay(`
    <div class="menu-panel">
      <h2 class="menu-title">Lobby</h2>
      <p class="menu-subtitle">Welcome, <span class="accent">${escapeHtml(gameState.nickname)}</span></p>
      <button id="btn-pvp" class="menu-btn primary">Player vs Player</button>
      <button id="btn-pve" class="menu-btn primary">Player vs AI</button>
    </div>
  `);
  document.getElementById('btn-pvp').addEventListener('click', showPvpMenu);
  document.getElementById('btn-pve').addEventListener('click', showPveMenu);
}

/** Show PVP submenu. */
function showPvpMenu() {
  showOverlay(`
    <div class="menu-panel">
      <h2 class="menu-title">Player vs Player</h2>
      <button id="btn-create" class="menu-btn primary">Create Room</button>
      <button id="btn-rooms" class="menu-btn secondary">Join Room</button>
      <button id="btn-back" class="menu-btn ghost">← Back</button>
    </div>
  `);
  document.getElementById('btn-create').addEventListener('click', () => {
    connectionService.sendCreateRoom();
  });
  document.getElementById('btn-rooms').addEventListener('click', () => {
    connectionService.sendGetRooms();
  });
  document.getElementById('btn-back').addEventListener('click', showLobby);
}

/** Show PVE difficulty selection. */
function showPveMenu() {
  showOverlay(`
    <div class="menu-panel">
      <h2 class="menu-title">Player vs AI</h2>
      <p class="menu-subtitle">Select difficulty</p>
      <button id="btn-easy" class="menu-btn primary">Easy</button>
      <button id="btn-medium" class="menu-btn primary">Medium</button>
      <button id="btn-hard" class="menu-btn primary">Hard</button>
      <button id="btn-back" class="menu-btn ghost">← Back</button>
    </div>
  `);
  document.getElementById('btn-easy').addEventListener('click', () => {
    connectionService.sendCreatePveRoom(1);
  });
  document.getElementById('btn-medium').addEventListener('click', () => {
    connectionService.sendCreatePveRoom(2);
  });
  document.getElementById('btn-hard').addEventListener('click', () => {
    connectionService.sendCreatePveRoom(3);
  });
  document.getElementById('btn-back').addEventListener('click', showLobby);
}

const ROOM_STATUS_LABELS = Object.freeze({ WAITING: 'Waiting', PLAYING: 'Playing', FINISHED: 'Finished' });
const ROOM_TYPE_LABELS = Object.freeze({ PVP: 'PvP', PVE: 'AI' });

/**
 * @param {import('../game/room-list.js').RoomSummary} room
 * @returns {string}
 */
function roomRow(room) {
  const status = escapeHtml(ROOM_STATUS_LABELS[room.status] || room.status);
  const type = escapeHtml(ROOM_TYPE_LABELS[room.roomType] || room.roomType);
  const id = escapeHtml(room.roomId);
  return `
    <tr>
      <td>${id}</td>
      <td class="room-owner">${escapeHtml(room.roomOwner)}</td>
      <td>${escapeHtml(room.roomClientCount)}/2</td>
      <td>${status} · ${type}</td>
      <td>
        ${canJoin(room) ? `<button class="menu-btn small primary" data-join="${id}">Join</button>` : ''}
        ${canWatch(room) ? `<button class="menu-btn small secondary" data-watch="${id}">Watch</button>` : ''}
      </td>
    </tr>`;
}

/**
 * Show room list.
 * @param {{ rooms: import('../game/room-list.js').RoomSummary[] }} payload
 */
export function showRoomList(payload) {
  const tableRows = payload.rooms.length === 0
    ? '<tr><td colspan="5" class="empty-state">No rooms available</td></tr>'
    : sortRooms(payload.rooms).map(roomRow).join('');

  showOverlay(`
    <div class="menu-panel wide">
      <h2 class="menu-title">Available Rooms</h2>
      <div class="room-list">
        <table class="room-table">
          <thead><tr><th>ID</th><th>Owner</th><th>Players</th><th>Status</th><th>Actions</th></tr></thead>
          <tbody>${tableRows}</tbody>
        </table>
      </div>
      <div class="menu-row">
        <button id="btn-refresh" class="menu-btn secondary">↻ Refresh</button>
        <button id="btn-back" class="menu-btn ghost">← Back</button>
      </div>
    </div>
  `);
  overlay().querySelectorAll('[data-join]').forEach(btn => {
    btn.addEventListener('click', () => connectionService.sendJoinRoom(parseInt(btn.dataset.join, 10)));
  });
  overlay().querySelectorAll('[data-watch]').forEach(btn => {
    btn.addEventListener('click', () => connectionService.sendWatchGame(parseInt(btn.dataset.watch, 10)));
  });
  document.getElementById('btn-refresh').addEventListener('click', () => {
    connectionService.sendGetRooms();
  });
  document.getElementById('btn-back').addEventListener('click', showPvpMenu);
}

/**
 * Show a waiting screen with a Leave button.
 * @param {string} title - plain text
 * @param {string} subject - trusted HTML
 * @param {string} message - plain text
 */
function showWaitingScreen(title, subject, message) {
  showOverlay(`
    <div class="menu-panel">
      <h2 class="menu-title">${escapeHtml(title)}</h2>
      <p>${subject}</p>
      <div class="spinner"></div>
      <p class="menu-subtitle">${escapeHtml(message)}</p>
      <button id="btn-leave" class="menu-btn danger">Leave</button>
    </div>
  `);
  document.getElementById('btn-leave').addEventListener('click', leaveRoom);
}

/** Show waiting room. */
export function showWaitingRoom() {
  showWaitingScreen(
    'Waiting Room',
    `Room ID: <span class="accent">${escapeHtml(gameState.roomId)}</span>`,
    'Waiting for opponent…'
  );
}

/**
 * Show the screen for a spectator whose room has no game yet.
 * @param {string} owner
 */
export function showSpectatorWaitingRoom(owner) {
  showWaitingScreen(
    'Spectating',
    `Room of <span class="accent">${escapeHtml(owner)}</span>`,
    'Waiting for the game to start…'
  );
}

// Register server event handlers for menu navigation
eventBus.on(ClientEventCode.SHOW_ROOMS, showRoomList);
eventBus.on(ClientEventCode.ROOM_CREATE_SUCCESS, showWaitingRoom);

// For a room with a game, GAME_STARTING and the moves so far follow at once and
// menu-scene takes over; without one, nothing else arrives until it begins.
eventBus.on(ClientEventCode.GAME_WATCH_SUCCESSFUL, (data) => {
  if (data.status === 'WAITING') showSpectatorWaitingRoom(data.owner);
});

// Server emits NICKNAME_SET with invalidLength=0 on connect to prompt the user,
// and with invalidLength>0 when it rejects a submitted nickname.
eventBus.on(ClientEventCode.NICKNAME_SET, (data) => {
  if (data.invalidLength === 0) return;
  showToast(NICKNAME_RULE, 'error');
  gameState.nickname = '';
  showNicknameScreen();
});
