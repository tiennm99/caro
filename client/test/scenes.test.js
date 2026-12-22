// @vitest-environment jsdom
import { beforeEach, describe, expect, it, vi } from 'vitest';

vi.mock('../src/services/connection-service.js', () => ({
  connectionService: { sendGameMove: vi.fn(), sendNickname: vi.fn() }
}));

// Just enough of Phaser for the scenes to be created and shut down.
vi.mock('phaser', () => {
  const chain = () => new Proxy(function () {}, {
    get: (_target, key) => (key === Symbol.toPrimitive ? () => 0 : chain()),
    apply: () => chain()
  });
  class Scene {
    constructor() {
      this.add = chain();
      this.tweens = chain();
      this.cameras = chain();
      this.input = { on: vi.fn() };
      this.scene = { start: vi.fn() };
      this.shutdownHandlers = [];
      this.events = { once: (_event, handler) => this.shutdownHandlers.push(handler) };
    }
    stop() { this.shutdownHandlers.splice(0).forEach(handler => handler()); }
  }
  class Graphics {
    constructor(scene) {
      this.scene = scene;
      for (const name of ['setPosition', 'setScale', 'setDepth', 'clear', 'destroy', 'fillStyle',
        'fillRect', 'fillCircle', 'lineStyle', 'lineBetween', 'strokeCircle']) this[name] = vi.fn();
    }
  }
  return { default: { Scene, GameObjects: { Graphics }, Scenes: { Events: { SHUTDOWN: 'shutdown' } } } };
});

import { connectionService } from '../src/services/connection-service.js';
import { eventBus } from '../src/services/event-bus.js';
import { gameState } from '../src/services/game-state-service.js';
import { ClientEventCode, LocalEvent } from '../src/config/protocol-constants.js';
import { GameScene } from '../src/scenes/game-scene.js';
import { MenuScene } from '../src/scenes/menu-scene.js';
import { $, connect, emit, exit, move, OTHER_ID, OWN_ID, startGame } from './helpers.js';

const countListeners = () => [...eventBus._listeners.values()].reduce((sum, set) => sum + set.size, 0);

const menu = new MenuScene();
const game = new GameScene();

beforeEach(() => {
  menu.stop();
  game.stop();
  document.body.innerHTML = '<div id="ui-overlay"></div>';
  gameState.nickname = 'Ann';
  gameState.reset();
  connect();
  vi.clearAllMocks();
});

describe('scene lifecycle', () => {
  it('opens the nickname screen only without a nickname', () => {
    gameState.nickname = '';
    menu.create();
    expect($('#input-nickname')).not.toBeNull();
    menu.stop();
    gameState.nickname = 'Ann';
    menu.create();
    expect($('.menu-subtitle').textContent).toBe('Welcome, Ann');
  });

  it('starts the game scene exactly once per game, however many were played', () => {
    const before = countListeners();
    for (let i = 0; i < 5; i++) {
      menu.create();
      menu.scene.start.mockClear();
      startGame();
      expect(menu.scene.start).toHaveBeenCalledExactlyOnceWith('GameScene');
      menu.stop();
      game.create();
      exit({ id: OWN_ID });
      expect(game.scene.start).toHaveBeenLastCalledWith('MenuScene');
      game.stop();
      expect(countListeners()).toBe(before);
    }
  });

  it('goes back to the menu when the game ended before the scene was created', () => {
    startGame();
    exit();
    game.create();
    expect(game.scene.start).toHaveBeenCalledExactlyOnceWith('MenuScene');
  });

  it('draws the moves a spectator missed, and the result of a finished game', () => {
    vi.useFakeTimers();
    startGame({ black: 20, white: 21 });
    for (let i = 0; i < 10; i++) move(i, i % 3, i % 2 ? 'WHITE' : 'BLACK');
    emit(ClientEventCode.GAME_OVER, { result: 'WHITE_WIN', winnerNickname: 'Bob' });
    game.create();
    expect(game.stones).toHaveLength(10);
    expect(document.querySelectorAll('.move-entry')).toHaveLength(10);
    expect($('#game-over')).toBeNull();
    vi.advanceTimersByTime(1000);
    expect($('#game-over')).not.toBeNull();
    vi.useRealTimers();
  });

  it('clears the board for a rematch, with a pending result card dropped', () => {
    vi.useFakeTimers();
    startGame();
    game.create();
    move(0, 0, 'BLACK');
    emit(ClientEventCode.GAME_OVER, { result: 'BLACK_WIN', winnerNickname: 'Ann' });
    startGame({ black: OTHER_ID, white: OWN_ID });
    vi.advanceTimersByTime(2000);
    expect(game.stones).toHaveLength(0);
    expect(document.querySelectorAll('.move-entry')).toHaveLength(0);
    expect($('#game-over')).toBeNull();
    expect($('#panel-white .you-tag')).not.toBeNull();
    vi.useRealTimers();
  });

  it('stops the pulse of the winning line on a rematch', () => {
    vi.useFakeTimers();
    startGame();
    game.create();
    const originalTweens = game.tweens;
    game.tweens = { add: vi.fn(), killTweensOf: vi.fn() };
    for (let col = 0; col < 5; col++) {
      move(0, col, 'BLACK');
      if (col < 4) move(1, col, 'WHITE');
    }
    emit(ClientEventCode.GAME_OVER, { result: 'BLACK_WIN', winnerNickname: 'Ann' });
    const marker = game.winMarker;
    expect(marker).not.toBeNull();
    startGame({ black: OTHER_ID, white: OWN_ID });
    expect(game.tweens.killTweensOf).toHaveBeenCalledExactlyOnceWith(marker);
    expect(game.winMarker).toBeNull();
    game.tweens = originalTweens;
    vi.useRealTimers();
  });

  it('drops the pending result card when the player goes to the lobby', () => {
    vi.useFakeTimers();
    startGame();
    game.create();
    emit(ClientEventCode.GAME_OVER, { result: 'DRAW', winnerNickname: '' });
    exit({ id: OWN_ID });
    expect(() => vi.advanceTimersByTime(2000)).not.toThrow();
    expect($('#game-over')).toBeNull();
    vi.useRealTimers();
  });
});

describe('board input', () => {
  it('sends a move on row 0 and column 0, and none for a taken cell or a lost connection', () => {
    startGame();
    game.create();
    game._handleClick({ x: 50, y: 50 });
    expect(connectionService.sendGameMove).toHaveBeenCalledExactlyOnceWith(0, 0);
    move(0, 0, 'BLACK');
    move(5, 0, 'WHITE');
    game._handleClick({ x: 50, y: 50 });
    emit(LocalEvent.WS_DISCONNECTED);
    game._handleClick({ x: 400, y: 400 });
    expect(connectionService.sendGameMove).toHaveBeenCalledOnce();
  });
});
