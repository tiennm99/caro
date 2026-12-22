// @vitest-environment jsdom
import { beforeEach, describe, expect, it, vi } from 'vitest';

vi.mock('../src/services/connection-service.js', () => ({
  connectionService: {
    sendNickname: vi.fn(),
    sendGameReady: vi.fn(),
    sendClientExit: vi.fn(),
    sendWatchGameExit: vi.fn(),
    sendGetRooms: vi.fn(),
    sendJoinRoom: vi.fn(),
    sendWatchGame: vi.fn(),
    sendCreateRoom: vi.fn(),
    sendCreatePveRoom: vi.fn()
  }
}));

import { connectionService } from '../src/services/connection-service.js';
import { eventBus } from '../src/services/event-bus.js';
import { gameState } from '../src/services/game-state-service.js';
import { ClientEventCode, LocalEvent } from '../src/config/protocol-constants.js';
import { showGameHud, showGameOver, updateRematchState, updateTurnIndicator } from '../src/ui/game-ui.js';
import { showLobby, showNicknameScreen } from '../src/ui/menu-ui.js';
import { $, connect, emit, exit, move, OTHER_ID, OWN_ID, startGame, toasts } from './helpers.js';

const lobbyRequests = vi.fn();
eventBus.on(LocalEvent.GO_TO_LOBBY, lobbyRequests);

let hidden = false;
Object.defineProperty(document, 'hidden', { get: () => hidden });

beforeEach(() => {
  document.body.innerHTML = '<div id="ui-overlay"></div>';
  localStorage.clear();
  hidden = false;
  gameState.nickname = 'Ann';
  gameState.reset();
  connect();
  vi.clearAllMocks();
});

function finishGame(result = 'BLACK_WIN', winnerNickname = 'Ann') {
  emit(ClientEventCode.GAME_OVER, { result, winnerNickname });
  showGameOver();
}

describe('untrusted text', () => {
  const names = ["<style a='", "' onload='", "'+alert()'"];
  const rooms = names.map((roomOwner, i) => ({
    roomId: i + 1, roomOwner, roomClientCount: 1, roomType: 'PVP', status: 'WAITING'
  }));

  it('shows room owners as literal text and keeps the buttons working', () => {
    emit(ClientEventCode.SHOW_ROOMS, { rooms });
    expect([...document.querySelectorAll('.room-owner')].map(c => c.textContent)).toEqual(names);
    expect(document.querySelectorAll('.room-table tbody tr')).toHaveLength(3);
    $('#btn-refresh').click();
    expect(connectionService.sendGetRooms).toHaveBeenCalledOnce();
    $('#btn-back').click();
    expect($('#btn-create')).not.toBeNull();
  });

  it('shows player names literally in the HUD, on the result card and in the lobby', () => {
    const name = '<b>x</b>';
    startGame({ blackName: name, whiteName: name });
    showGameHud();
    finishGame('BLACK_WIN', name);
    expect($('#hud-black-name').textContent).toBe(name);
    expect($('#hud-white-name').textContent).toBe(name);
    expect($('.winner-name').textContent).toBe(`Winner: ${name}`);
    gameState.nickname = name;
    showLobby();
    expect($('.accent').textContent).toBe(name);
    emit(ClientEventCode.GAME_WATCH_SUCCESSFUL, { owner: name, status: 'WAITING' });
    expect($('.accent').textContent).toBe(name);
    expect($('#ui-overlay b')).toBeNull();
  });
});

describe('nickname', () => {
  it('is remembered once accepted and prefilled next time', () => {
    showNicknameScreen();
    $('#input-nickname').value = ' "Zoe" ';
    $('#btn-play').click();
    expect(connectionService.sendNickname).toHaveBeenCalledWith('"Zoe"');
    emit(ClientEventCode.SHOW_OPTIONS);
    showNicknameScreen();
    expect($('#input-nickname').value).toBe('"Zoe"');
  });

  it('explains the rule when it is rejected here or by the server', () => {
    showNicknameScreen();
    $('#input-nickname').value = '   ';
    $('#btn-play').click();
    expect(connectionService.sendNickname).not.toHaveBeenCalled();
    emit(ClientEventCode.NICKNAME_SET, { invalidLength: 11 });
    expect(toasts()).toEqual(Array(2).fill('Nickname must be 1 to 10 visible characters'));
    expect(gameState.nickname).toBe('');
  });
});

describe('room list', () => {
  it('offers only what each room allows', () => {
    const room = (roomId, roomType, status) => ({ roomId, roomOwner: 'x', roomClientCount: 1, roomType, status });
    emit(ClientEventCode.SHOW_ROOMS, {
      rooms: [room(1, 'PVE', 'PLAYING'), room(2, 'PVP', 'FINISHED'), room(3, 'PVP', 'WAITING')]
    });
    const buttons = [...document.querySelectorAll('.room-table tbody tr')]
      .map(tr => [...tr.querySelectorAll('button')].map(b => b.textContent + (b.dataset.join || b.dataset.watch)));
    expect(buttons).toEqual([['Join3'], ['Watch1'], ['Watch2']]);
  });

  it('says when there are no rooms', () => {
    emit(ClientEventCode.SHOW_ROOMS, { rooms: [] });
    expect($('.empty-state').textContent).toBe('No rooms available');
  });
});

describe('roles', () => {
  it('come from the ids in every game start', () => {
    startGame({ black: 20, white: 21 });
    expect([gameState.isSpectating, gameState.canMove()]).toEqual([true, false]);
    startGame();
    expect([gameState.isSpectating, gameState.isBlack, gameState.canMove()]).toEqual([false, true, true]);
    startGame({ black: OTHER_ID, white: OWN_ID });
    expect([gameState.isSpectating, gameState.isBlack, gameState.canMove()]).toEqual([false, false, false]);
  });

  it('decide which exit is sent', () => {
    startGame({ black: 20, white: 21 });
    showGameHud();
    $('#btn-exit-game').click();
    expect(connectionService.sendWatchGameExit).toHaveBeenCalledOnce();
    expect(connectionService.sendClientExit).not.toHaveBeenCalled();
    startGame();
    showGameHud();
    $('#btn-exit-game').click();
    expect(connectionService.sendClientExit).toHaveBeenCalledOnce();
  });

  it('let a watcher leave a room that has no game yet', () => {
    emit(ClientEventCode.GAME_WATCH_SUCCESSFUL, { owner: 'Bob', status: 'WAITING' });
    $('#btn-leave').click();
    expect(connectionService.sendWatchGameExit).toHaveBeenCalledOnce();
  });
});

describe('turn text', () => {
  it('names whose turn it is and marks the own panel', () => {
    startGame();
    showGameHud();
    expect($('#turn-text').textContent).toBe('Your turn');
    expect($('#panel-black .you-tag')).not.toBeNull();
    expect($('#panel-white .you-tag')).toBeNull();
    move(0, 0, 'BLACK');
    updateTurnIndicator();
    expect($('#turn-text').textContent).toBe('Waiting for Bob');
  });

  it('fills the history with the moves already played', () => {
    startGame({ black: 20, white: 21 });
    move(0, 0, 'BLACK');
    move(5, 0, 'WHITE');
    showGameHud();
    expect([...document.querySelectorAll('.move-entry')].map(e => e.textContent)).toEqual(['#1 ● A1', '#2 ○ A6']);
    expect($('#turn-text').textContent).toBe('Ann to move');
    expect($('.you-tag')).toBeNull();
  });

  it('flags the turn in the title of a background tab only', () => {
    startGame();
    expect(document.title).not.toContain('Your turn');
    hidden = true;
    startGame({ black: OTHER_ID, white: OWN_ID });
    expect(document.title).not.toContain('Your turn');
    move(7, 7, 'BLACK');
    expect(document.title).toContain('Your turn');
    hidden = false;
    document.dispatchEvent(new Event('visibilitychange'));
    expect(document.title).not.toContain('Your turn');
  });

  it('stops flagging the turn when the connection is lost', () => {
    hidden = true;
    startGame();
    expect(document.title).toContain('Your turn');
    emit(LocalEvent.WS_DISCONNECTED);
    expect(document.title).not.toContain('Your turn');
  });
});

describe('result card', () => {
  beforeEach(() => {
    startGame();
    showGameHud();
    finishGame();
  });

  it('votes for a rematch once and names the opponent', () => {
    $('#btn-rematch').click();
    $('#btn-rematch').click();
    expect(connectionService.sendGameReady).toHaveBeenCalledOnce();
    expect($('#btn-rematch').disabled).toBe(true);
    expect($('#rematch-status').textContent).toBe('Waiting for Bob…');
  });

  it('shows the request of the other player and keeps the button', () => {
    emit(ClientEventCode.GAME_READY, { clientId: OTHER_ID, clientNickname: 'Bob', status: 'READY' });
    updateRematchState();
    expect($('#rematch-status').textContent).toBe('Bob wants a rematch');
    expect($('#btn-rematch').disabled).toBe(false);
  });

  it('forgets the votes when the next game starts', () => {
    $('#btn-rematch').click();
    startGame({ black: OTHER_ID, white: OWN_ID });
    expect([gameState.result, gameState.myRematchVote, gameState.moves]).toEqual([null, false, []]);
  });

  it('can be hidden to view the board, and brought back', () => {
    $('#btn-view-board').click();
    expect([$('#game-over').hidden, $('#btn-show-result').hidden]).toEqual([true, false]);
    $('#btn-show-result').click();
    expect([$('#game-over').hidden, $('#btn-show-result').hidden]).toEqual([false, true]);
  });

  it('offers a spectator no rematch', () => {
    startGame({ black: 20, white: 21 });
    finishGame();
    expect($('#btn-rematch')).toBeNull();
    expect($('.result-text').textContent).toBe('Game Over');
  });

  it('stays when the opponent leaves, and exits without the server', () => {
    exit();
    updateRematchState();
    expect(lobbyRequests).not.toHaveBeenCalled();
    expect(toasts()).toEqual(['Bob left the room']);
    expect([$('#btn-rematch').disabled, $('#btn-rematch').textContent]).toEqual([true, 'Bob left the room']);
    $('#btn-exit-lobby').click();
    expect(connectionService.sendClientExit).not.toHaveBeenCalled();
    expect(lobbyRequests).toHaveBeenCalledOnce();
  });
});

describe('a room closing', () => {
  it.each([
    ['own exit', { id: OWN_ID, name: 'Ann' }, []],
    ['opponent leaving', {}, ['Bob left the room']],
    ['opponent disconnecting', { reason: 'DISCONNECTED' }, ['Bob disconnected']],
    ['idle room', { id: 0, name: '', reason: 'IDLE_TIMEOUT' }, ['The room was closed for inactivity']],
  ])('returns to the lobby and explains itself: %s', (_name, data, messages) => {
    startGame();
    exit(data);
    expect(toasts()).toEqual(messages);
    expect(lobbyRequests).toHaveBeenCalledOnce();
    expect(gameState.inRoom).toBe(false);
  });

  it('is handled when the server no longer knows the room', () => {
    startGame();
    emit(ClientEventCode.ROOM_PLAY_FAIL_INEXIST);
    expect(toasts()).toHaveLength(1);
    expect(lobbyRequests).toHaveBeenCalledOnce();
  });
});

describe('a lost connection', () => {
  it('shows one banner, blocks moves, then returns to the lobby with the same nickname', () => {
    startGame();
    emit(LocalEvent.WS_DISCONNECTED);
    emit(LocalEvent.WS_DISCONNECTED);
    expect(document.querySelectorAll('#connection-banner')).toHaveLength(1);
    expect(toasts()).toEqual([]);
    expect(gameState.canMove()).toBe(false);

    connect(30);
    expect($('#connection-banner')).toBeNull();
    expect(connectionService.sendNickname).toHaveBeenCalledWith('Ann');
    emit(ClientEventCode.SHOW_OPTIONS);
    expect(lobbyRequests).toHaveBeenCalledOnce();
    expect(toasts()).toEqual(['The connection was lost and the game ended']);
  });

  it('lets the player leave while the server is away', () => {
    startGame();
    showGameHud();
    emit(LocalEvent.WS_DISCONNECTED);
    $('#btn-exit-game').click();
    expect(lobbyRequests).toHaveBeenCalledOnce();
  });
});

describe('sound button', () => {
  it('toggles and is remembered', () => {
    startGame();
    showGameHud();
    expect($('#btn-toggle-sound').getAttribute('aria-pressed')).toBe('false');
    $('#btn-toggle-sound').click();
    expect($('#btn-toggle-sound').getAttribute('aria-pressed')).toBe('true');
    expect(localStorage.getItem('caro.muted')).toBe('1');
    $('#btn-toggle-sound').click();
  });
});
