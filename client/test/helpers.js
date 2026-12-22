/** Shared builders for the tests that drive the client through the event bus. */

import { eventBus } from '../src/services/event-bus.js';
import { ClientEventCode } from '../src/config/protocol-constants.js';

export const OWN_ID = 7;
export const OTHER_ID = 8;

export const emit = (event, data = {}) => eventBus.emit(event, data);

export const $ = (selector) => document.querySelector(selector);

export const toasts = () => [...document.querySelectorAll('.toast')].map(t => t.textContent);

/** Greet the client as the server does on every connection. */
export function connect(clientId = OWN_ID) {
  emit(ClientEventCode.CLIENT_CONNECT, { clientId });
  emit(ClientEventCode.NICKNAME_SET, { invalidLength: 0 });
}

export function startGame({ black = OWN_ID, white = OTHER_ID, blackName = 'Ann', whiteName = 'Bob' } = {}) {
  emit(ClientEventCode.GAME_STARTING, {
    roomId: 1,
    blackPlayerId: black,
    blackPlayerNickname: blackName,
    whitePlayerId: white,
    whitePlayerNickname: whiteName,
    boardSize: 15
  });
}

export function move(row, col, piece) {
  emit(ClientEventCode.GAME_MOVE_SUCCESS, { row, col, piece, playerNickname: '', playerId: 0 });
}

export function exit({ id = OTHER_ID, name = 'Bob', reason = 'LEFT' } = {}) {
  emit(ClientEventCode.CLIENT_EXIT, { roomId: 1, exitClientId: id, exitClientNickname: name, reason });
}
