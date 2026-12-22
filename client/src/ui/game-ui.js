/**
 * Game UI — DOM overlay for player info, move history and game over.
 * Rendered on top of the Phaser canvas during gameplay.
 * @module game-ui
 */

import { connectionService } from '../services/connection-service.js';
import { gameState } from '../services/game-state-service.js';
import { isMuted, setMuted } from '../services/sound-service.js';
import { escapeHtml } from './escape-html.js';
import { leaveRoom } from './session-ui.js';

const overlay = () => document.getElementById('ui-overlay');

/**
 * Show the game HUD (player panels + move history + controls) for the game in
 * {@link gameState}, moves already played included.
 */
export function showGameHud() {
  const el = overlay();
  const you = '<span class="you-tag">You</span>';
  const isWhite = !gameState.isBlack && !gameState.isSpectating;
  el.innerHTML = `
    <div class="game-hud">
      <div class="hud-top">
        <div class="player-panel" id="panel-black">
          <span class="stone-dot black"></span>
          <span class="player-name" id="hud-black-name">${escapeHtml(gameState.blackPlayerNickname)}</span>
          ${gameState.isBlack ? you : ''}
          <span class="turn-dot" id="turn-black"></span>
        </div>
        <div class="hud-turn" id="turn-text" role="status"></div>
        <div class="player-panel" id="panel-white">
          <span class="stone-dot white"></span>
          <span class="player-name" id="hud-white-name">${escapeHtml(gameState.whitePlayerNickname)}</span>
          ${isWhite ? you : ''}
          <span class="turn-dot" id="turn-white"></span>
        </div>
      </div>
      <div class="hud-side" id="move-history">
        <div class="hud-side-title">Moves</div>
        <div class="move-list" id="move-list"></div>
      </div>
      <div class="hud-bottom">
        <button id="btn-exit-game" class="menu-btn danger small">Exit</button>
        <button id="btn-toggle-moves" class="menu-btn ghost small" aria-expanded="false" aria-controls="move-history">Moves</button>
        <button id="btn-toggle-sound" class="menu-btn ghost small" aria-label="Mute sound"></button>
        <button id="btn-show-result" class="menu-btn primary small" hidden>Show result</button>
      </div>
    </div>
  `;
  el.style.display = 'flex';
  document.getElementById('btn-exit-game').addEventListener('click', leaveRoom);
  document.getElementById('btn-show-result').addEventListener('click', () => toggleResultCard(true));

  const movesButton = document.getElementById('btn-toggle-moves');
  movesButton.addEventListener('click', () => {
    const open = document.getElementById('move-history').classList.toggle('open');
    movesButton.setAttribute('aria-expanded', String(open));
  });

  const soundButton = document.getElementById('btn-toggle-sound');
  const renderSoundButton = () => {
    soundButton.textContent = isMuted() ? '🔇' : '🔊';
    soundButton.setAttribute('aria-pressed', String(isMuted()));
  };
  soundButton.addEventListener('click', () => {
    setMuted(!isMuted());
    renderSoundButton();
  });
  renderSoundButton();

  gameState.moves.forEach((move, i) => addMoveToHistory(move, i + 1));
  updateTurnIndicator();
}

/** @returns {string} */
function turnText() {
  if (gameState.result) return 'Game over';
  if (gameState.isSpectating) return `${gameState.currentPlayerNickname()} to move`;
  if (gameState.isMyTurn()) return 'Your turn';
  return `Waiting for ${gameState.currentPlayerNickname()}`;
}

/** Update the turn dots and the turn text. */
export function updateTurnIndicator() {
  const blackDot = document.getElementById('turn-black');
  const whiteDot = document.getElementById('turn-white');
  const text = document.getElementById('turn-text');
  if (!blackDot || !whiteDot || !text) return;
  const playing = !gameState.result;
  blackDot.classList.toggle('active', playing && gameState.currentTurn === 'BLACK');
  whiteDot.classList.toggle('active', playing && gameState.currentTurn === 'WHITE');
  text.textContent = turnText();
  text.classList.toggle('mine', gameState.isMyTurn());
}

/**
 * Add a move entry to the history panel.
 * @param {{ row: number, col: number, piece: string }} data
 * @param {number} [number] - 1-based position in the game, the latest move by default
 */
export function addMoveToHistory(data, number = gameState.moves.length) {
  const list = document.getElementById('move-list');
  if (!list) return;
  const col = String.fromCharCode(65 + data.col);
  const row = data.row + 1;
  const div = document.createElement('div');
  div.className = `move-entry ${data.piece === 'BLACK' ? 'black' : 'white'}`;
  div.textContent = `#${number} ${data.piece === 'BLACK' ? '●' : '○'} ${col}${row}`;
  list.appendChild(div);
  list.scrollTop = list.scrollHeight;
}

/**
 * Show the result card for {@link gameState}'s finished game.
 * Win or lose comes from the result and the player's piece, not from comparing
 * nicknames: two players may share one.
 */
export function showGameOver() {
  hideGameOver();
  const { result, winnerNickname } = gameState.result;
  let resultText, resultClass;
  if (result === 'DRAW') {
    resultText = 'Draw!';
    resultClass = 'draw';
  } else if (gameState.isSpectating) {
    resultText = 'Game Over';
    resultClass = 'draw';
  } else {
    resultText = gameState.hasWon() ? 'You Win!' : 'You Lose!';
    resultClass = gameState.hasWon() ? 'win' : 'lose';
  }

  const card = document.createElement('div');
  card.id = 'game-over';
  card.className = 'game-over-overlay';
  card.innerHTML = `
    <div class="game-over-card">
      <div class="result-text ${resultClass}">${resultText}</div>
      ${winnerNickname ? `<div class="winner-name">Winner: ${escapeHtml(winnerNickname)}</div>` : ''}
      <div class="rematch-status" id="rematch-status" role="status"></div>
      <div class="game-over-buttons">
        ${gameState.isSpectating ? '' : '<button id="btn-rematch" class="menu-btn primary">Rematch</button>'}
        <button id="btn-view-board" class="menu-btn secondary">View board</button>
        <button id="btn-exit-lobby" class="menu-btn secondary">Exit to Lobby</button>
      </div>
    </div>
  `;
  overlay().appendChild(card);

  const rematchButton = document.getElementById('btn-rematch');
  if (rematchButton) {
    rematchButton.addEventListener('click', () => {
      if (!gameState.connected || gameState.myRematchVote) return;
      gameState.myRematchVote = true;
      connectionService.sendGameReady();
      updateRematchState();
    });
  }
  document.getElementById('btn-view-board').addEventListener('click', () => toggleResultCard(false));
  document.getElementById('btn-exit-lobby').addEventListener('click', leaveRoom);
  updateRematchState();
}

/** Remove the result card. */
export function hideGameOver() {
  const card = document.getElementById('game-over');
  if (card) card.remove();
}

/**
 * Hide the result card to look at the board, or bring it back.
 * @param {boolean} visible
 */
function toggleResultCard(visible) {
  const card = document.getElementById('game-over');
  if (!card) return;
  card.hidden = !visible;
  document.getElementById('btn-show-result').hidden = visible;
}

/** @returns {boolean} true while the result card is on screen */
export function isResultCardVisible() {
  const card = document.getElementById('game-over');
  return card !== null && !card.hidden;
}

/** Bring the rematch button and its status line in step with {@link gameState}. */
export function updateRematchState() {
  const status = document.getElementById('rematch-status');
  if (!status) return;
  const button = document.getElementById('btn-rematch');

  let text = '';
  if (gameState.roomClosedNote) {
    // A player reads the note on the button, a spectator has no button.
    if (!button) text = gameState.roomClosedNote;
  } else if (gameState.myRematchVote) {
    text = `Waiting for ${gameState.opponentNickname()}…`;
  } else if (gameState.rematchRequestedBy !== null) {
    text = `${gameState.rematchRequestedBy} wants a rematch`;
  }
  status.textContent = text;

  if (!button) return;
  button.disabled = gameState.myRematchVote || gameState.roomClosedNote !== '';
  button.textContent = gameState.roomClosedNote || 'Rematch';
}
