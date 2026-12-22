/**
 * GameScene — renders the Gomoku board, handles clicks and move events.
 * Uses Board for grid rendering, Stone for pieces, DOM overlay for HUD.
 * @module game-scene
 */

import Phaser from 'phaser';
import { Board } from '../objects/board.js';
import { Stone, createLastMoveMarker, createWinMarker } from '../objects/stone.js';
import { eventBus } from '../services/event-bus.js';
import { gameState } from '../services/game-state-service.js';
import { connectionService } from '../services/connection-service.js';
import { playResultSound, playStoneSound } from '../services/sound-service.js';
import { ClientEventCode, LocalEvent } from '../config/protocol-constants.js';
import { findWinningCells } from '../game/winning-line.js';
import {
  showGameHud, updateTurnIndicator, addMoveToHistory, showGameOver, updateRematchState, isResultCardVisible
} from '../ui/game-ui.js';
import { showToast } from '../ui/toast.js';

/** Time to look at the winning line before the result card covers the board. */
const RESULT_CARD_DELAY_MS = 1000;

export class GameScene extends Phaser.Scene {
  constructor() {
    super({ key: 'GameScene' });
    /** @type {Board|null} */
    this.board = null;
    /** @type {Stone[]} */
    this.stones = [];
    /** @type {Phaser.GameObjects.Graphics|null} */
    this.lastMarker = null;
    /** @type {Phaser.GameObjects.Graphics|null} */
    this.hoverGraphic = null;
    /** @type {{ row: number, col: number }|null} */
    this.hoverPos = null;

    /** @type {Phaser.GameObjects.Graphics|null} */
    this.winMarker = null;
    /** @type {number|undefined} */
    this.resultTimer = undefined;

    /**
     * Event bus subscriptions, bound once so that shutdown removes the very
     * same functions that create added.
     * @type {[string, function][]}
     */
    this._listeners = [
      [ClientEventCode.GAME_MOVE_SUCCESS, this._onMoveSuccess.bind(this)],
      [ClientEventCode.GAME_OVER, this._onGameOver.bind(this)],
      [ClientEventCode.GAME_READY, this._onGameReady.bind(this)],
      [ClientEventCode.GAME_STARTING, this._onGameStarting.bind(this)],
      [LocalEvent.ROOM_CLOSED, updateRematchState],
      [LocalEvent.GO_TO_LOBBY, this._goToLobby.bind(this)],
    ];
    this._onShutdown = this._onShutdown.bind(this);
  }

  create() {
    // Scenes switch on the next frame, which a background tab delays for as long
    // as it is hidden. The game may be over and left by then.
    if (!gameState.hasGame) {
      this.scene.start('MenuScene');
      return;
    }

    this.board = new Board(this, 800);
    this.stones = [];
    this.lastMarker = null;
    this.winMarker = null;
    this.hoverPos = null;

    // Hover preview graphic
    this.hoverGraphic = this.add.graphics();
    this.hoverGraphic.setDepth(5);

    // Click handler
    this.input.on('pointerdown', this._handleClick, this);
    this.input.on('pointermove', this._handleHover, this);

    // Show game HUD overlay
    showGameHud();

    // Draw any existing moves (rejoin/spectate scenario)
    for (const move of gameState.moves) {
      this._placeStone(move.row, move.col, move.piece, false);
    }

    for (const [event, handler] of this._listeners) eventBus.on(event, handler);
    this.events.once(Phaser.Scenes.Events.SHUTDOWN, this._onShutdown);

    if (gameState.result) this._presentResult();
  }

  /**
   * Place a stone on the board.
   * @param {number} row
   * @param {number} col
   * @param {string} piece - 'BLACK' or 'WHITE'
   * @param {boolean} [animate=true]
   * @private
   */
  _placeStone(row, col, piece, animate = true) {
    const x = this.board.gridX(col);
    const y = this.board.gridY(row);
    const stone = new Stone(this, x, y, piece, this.board.getCellSize(), animate);
    stone.setDepth(10);
    this.stones.push(stone);

    // Update last move marker
    if (this.lastMarker) this.lastMarker.destroy();
    this.lastMarker = createLastMoveMarker(this, x, y);
    this.lastMarker.setDepth(15);
  }

  /**
   * Handle board click — send move to server.
   * @param {Phaser.Input.Pointer} pointer
   * @private
   */
  _handleClick(pointer) {
    if (!gameState.canMove()) return;
    const pos = this.board.pixelToGrid(pointer.x, pointer.y);
    if (!pos) return;
    if (gameState.isOccupied(pos.row, pos.col)) return;
    connectionService.sendGameMove(pos.row, pos.col);
  }

  /**
   * Handle hover — show preview stone.
   * Only clears/redraws when the target cell actually changes, otherwise the
   * preview flickers on every micro-movement (clear + early-return without redraw).
   * @param {Phaser.Input.Pointer} pointer
   * @private
   */
  _handleHover(pointer) {
    if (!gameState.canMove()) {
      this._clearHover();
      return;
    }
    const pos = this.board.pixelToGrid(pointer.x, pointer.y);
    if (!pos || gameState.isOccupied(pos.row, pos.col)) {
      this._clearHover();
      return;
    }
    // Still on the same cell — keep existing preview drawn, nothing to do.
    if (this.hoverPos && this.hoverPos.row === pos.row && this.hoverPos.col === pos.col) return;
    // Moved to a new cell — clear old preview and draw at new location.
    this.hoverGraphic.clear();
    this.hoverPos = pos;
    const x = this.board.gridX(pos.col);
    const y = this.board.gridY(pos.row);
    const color = gameState.isBlack ? 0x222222 : 0xf5f5f5;
    this.hoverGraphic.fillStyle(color, 0.35);
    this.hoverGraphic.fillCircle(x, y, this.board.getCellSize() * 0.43);
  }

  /** @private */
  _clearHover() {
    this.hoverGraphic.clear();
    this.hoverPos = null;
  }

  /**
   * Handle successful move from server.
   * @param {{ row: number, col: number, piece: string, playerNickname: string }} data
   * @private
   */
  _onMoveSuccess(data) {
    this._placeStone(data.row, data.col, data.piece, true);
    playStoneSound();
    addMoveToHistory(data);
    updateTurnIndicator();
    this._clearHover();
  }

  /** @private */
  _onGameOver() {
    this._presentResult();
    playResultSound(gameState.hasWon());
  }

  /**
   * Mark the winning stones, then show the result card once they have been seen.
   * @private
   */
  _presentResult() {
    updateTurnIndicator();
    this._clearHover();
    const cells = findWinningCells(gameState.moves)
      .map(({ row, col }) => ({ x: this.board.gridX(col), y: this.board.gridY(row) }));
    if (cells.length > 0) {
      this.winMarker = createWinMarker(this, cells, this.board.getCellSize());
      this.winMarker.setDepth(20);
    }
    this.resultTimer = setTimeout(showGameOver, RESULT_CARD_DELAY_MS);
  }

  /** @private */
  _onGameReady(data) {
    updateRematchState();
    if (data.clientId !== gameState.clientId && !isResultCardVisible()) {
      showToast(`${data.clientNickname} wants a rematch`);
    }
  }

  /** @private */
  _goToLobby() {
    clearTimeout(this.resultTimer);
    this.scene.start('MenuScene');
  }

  /**
   * Handle rematch — new game starting while already in GameScene.
   * @private
   */
  _onGameStarting() {
    clearTimeout(this.resultTimer);
    this.stones.forEach(s => s.destroy());
    this.stones = [];
    if (this.lastMarker) { this.lastMarker.destroy(); this.lastMarker = null; }
    if (this.winMarker) {
      // Phaser keeps an endless tween running after its target is destroyed
      this.tweens.killTweensOf(this.winMarker);
      this.winMarker.destroy();
      this.winMarker = null;
    }
    this._clearHover();
    showGameHud();
  }

  /** @private */
  _onShutdown() {
    clearTimeout(this.resultTimer);
    for (const [event, handler] of this._listeners) eventBus.off(event, handler);
  }
}
