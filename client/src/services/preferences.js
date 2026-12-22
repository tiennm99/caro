/**
 * Small settings kept in localStorage. Every access is guarded: storage can be
 * blocked by the browser, and the game must still run without it.
 * @module preferences
 */

const NICKNAME_KEY = 'caro.nickname';
const MUTED_KEY = 'caro.muted';

/**
 * @param {string} key
 * @returns {string|null}
 */
function read(key) {
  try { return window.localStorage.getItem(key); } catch (_) { return null; }
}

/**
 * @param {string} key
 * @param {string} value
 */
function write(key, value) {
  try { window.localStorage.setItem(key, value); } catch (_) { /* not remembered */ }
}

/** @returns {string} the last accepted nickname, or an empty string */
export function loadNickname() { return read(NICKNAME_KEY) || ''; }

/** @param {string} nickname */
export function saveNickname(nickname) { write(NICKNAME_KEY, nickname); }

/** @returns {boolean} */
export function loadMuted() { return read(MUTED_KEY) === '1'; }

/** @param {boolean} muted */
export function saveMuted(muted) { write(MUTED_KEY, muted ? '1' : '0'); }
