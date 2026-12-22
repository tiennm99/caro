/**
 * MenuScene — shows DOM overlay menus (nickname, lobby, PVP/PVE).
 * Phaser canvas shows a subtle background; all interaction is via DOM.
 * @module menu-scene
 */

import Phaser from 'phaser';
import { eventBus } from '../services/event-bus.js';
import { gameState } from '../services/game-state-service.js';
import { ClientEventCode, LocalEvent } from '../config/protocol-constants.js';
import { showLobby, showNicknameScreen, hideOverlay } from '../ui/menu-ui.js';

export class MenuScene extends Phaser.Scene {
  constructor() {
    super({ key: 'MenuScene' });
    this._onGameStarting = this._onGameStarting.bind(this);
    this._removeListeners = this._removeListeners.bind(this);
  }

  create() {
    // Subtle background
    this.cameras.main.setBackgroundColor('#1a1a2e');

    // Grid pattern background decoration
    const g = this.add.graphics();
    g.lineStyle(1, 0x16213e, 0.4);
    for (let i = 0; i < 800; i += 40) {
      g.lineBetween(i, 0, i, 800);
      g.lineBetween(0, i, 800, i);
    }

    if (gameState.nickname) showLobby();
    else showNicknameScreen();

    eventBus.on(ClientEventCode.GAME_STARTING, this._onGameStarting);
    eventBus.on(LocalEvent.GO_TO_LOBBY, showLobby);
    this.events.once(Phaser.Scenes.Events.SHUTDOWN, this._removeListeners);
  }

  /**
   * Handle game starting — transition to GameScene.
   * @private
   */
  _onGameStarting() {
    hideOverlay();
    this.scene.start('GameScene');
  }

  /** @private */
  _removeListeners() {
    eventBus.off(ClientEventCode.GAME_STARTING, this._onGameStarting);
    eventBus.off(LocalEvent.GO_TO_LOBBY, showLobby);
  }
}
