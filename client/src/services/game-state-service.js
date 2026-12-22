/**
 * Game state service — stores all client-side game state.
 * Pure data container with reset methods, no game logic.
 * @module game-state-service
 */

import { eventBus } from './event-bus.js';
import { ClientEventCode, LocalEvent } from '../config/protocol-constants.js';

/**
 * @typedef {Object} MoveEntry
 * @property {number} row
 * @property {number} col
 * @property {string} piece - 'BLACK' or 'WHITE'
 * @property {string} playerNickname
 * @property {number} playerId
 */

class GameStateService {
  constructor() {
    /** @type {number|null} */
    this.clientId = null;
    /** @type {string} */
    this.nickname = '';
    /** @type {boolean} - false from a dropped socket until the server has greeted the new one */
    this.connected = false;
    /** @type {number|null} */
    this.roomId = null;
    /** @type {boolean} - seated in or watching a room the server still holds */
    this.inRoom = false;
    /** @type {boolean} - a game has started and is still on screen, finished or not */
    this.hasGame = false;
    /** @type {string} - why the room closed after the game was over, or empty */
    this.roomClosedNote = '';
    /** @type {{ result: string, winnerNickname: string }|null} - set once the game is over */
    this.result = null;
    /** @type {boolean} */
    this.myRematchVote = false;
    /** @type {string|null} - nickname of the other player asking for a rematch */
    this.rematchRequestedBy = null;
    /** @type {boolean} */
    this.isBlack = false;
    /** @type {boolean} */
    this.isSpectating = false;
    /** @type {string} - 'BLACK' or 'WHITE' */
    this.currentTurn = 'BLACK';
    /** @type {MoveEntry[]} */
    this.moves = [];
    /** @type {number} */
    this.boardSize = 15;
    /** @type {string} */
    this.blackPlayerNickname = '';
    /** @type {string} */
    this.whitePlayerNickname = '';
    /** @type {number} */
    this.blackPlayerId = -1;
    /** @type {number} */
    this.whitePlayerId = -1;

    this._registerHandlers();
  }

  /** @returns {boolean} */
  isMyTurn() {
    if (this.isSpectating || this.result) return false;
    const myPiece = this.isBlack ? 'BLACK' : 'WHITE';
    return this.currentTurn === myPiece;
  }

  /** @returns {boolean} true when a click on the board may be sent as a move */
  canMove() {
    return this.connected && this.inRoom && this.isMyTurn();
  }

  /** @returns {boolean} true when the finished game was won by this client */
  hasWon() {
    if (this.isSpectating || !this.result) return false;
    return this.result.result === (this.isBlack ? 'BLACK_WIN' : 'WHITE_WIN');
  }

  /** @returns {string} */
  currentPlayerNickname() {
    return this.currentTurn === 'BLACK' ? this.blackPlayerNickname : this.whitePlayerNickname;
  }

  /** @returns {string} */
  opponentNickname() {
    return this.isBlack ? this.whitePlayerNickname : this.blackPlayerNickname;
  }

  /** Reset room and game state (on exit or a lost connection). */
  reset() {
    this.roomId = null;
    this.inRoom = false;
    this.hasGame = false;
    this.isSpectating = false;
    this.resetBoard();
  }

  /** Reset board state (on new game / rematch). */
  resetBoard() {
    this.moves = [];
    this.currentTurn = 'BLACK';
    this.isBlack = false;
    this.blackPlayerNickname = '';
    this.whitePlayerNickname = '';
    this.blackPlayerId = -1;
    this.whitePlayerId = -1;
    this.result = null;
    this.roomClosedNote = '';
    this.myRematchVote = false;
    this.rematchRequestedBy = null;
  }

  /**
   * Check if a board position is occupied.
   * @param {number} row
   * @param {number} col
   * @returns {boolean}
   */
  isOccupied(row, col) {
    return this.moves.some(m => m.row === row && m.col === col);
  }

  /** @private */
  _registerHandlers() {
    eventBus.on(ClientEventCode.CLIENT_CONNECT, (data) => {
      this.clientId = data.clientId;
      this.connected = true;
    });

    eventBus.on(LocalEvent.WS_DISCONNECTED, () => { this.connected = false; });

    eventBus.on(ClientEventCode.ROOM_CREATE_SUCCESS, (data) => {
      this.reset();
      this.roomId = data.id;
      this.inRoom = true;
    });

    eventBus.on(ClientEventCode.GAME_WATCH_SUCCESSFUL, () => {
      this.reset();
      this.inRoom = true;
      this.isSpectating = true;
    });

    eventBus.on(ClientEventCode.GAME_STARTING, (data) => {
      this.resetBoard();
      this.roomId = data.roomId;
      this.inRoom = true;
      this.hasGame = true;
      this.blackPlayerId = data.blackPlayerId;
      this.blackPlayerNickname = data.blackPlayerNickname;
      this.whitePlayerId = data.whitePlayerId;
      this.whitePlayerNickname = data.whitePlayerNickname;
      this.boardSize = data.boardSize || 15;
      this.isBlack = (this.clientId === data.blackPlayerId);
      this.isSpectating = !this.isBlack && this.clientId !== data.whitePlayerId;
      this.currentTurn = 'BLACK';
    });

    eventBus.on(ClientEventCode.GAME_MOVE_SUCCESS, (data) => {
      this.moves.push(data);
      this.currentTurn = (data.piece === 'BLACK') ? 'WHITE' : 'BLACK';
    });

    eventBus.on(ClientEventCode.GAME_OVER, (data) => { this.result = data; });

    eventBus.on(ClientEventCode.GAME_READY, (data) => {
      if (data.clientId === this.clientId) this.myRematchVote = true;
      else this.rematchRequestedBy = data.clientNickname;
    });
  }
}

export const gameState = new GameStateService();
