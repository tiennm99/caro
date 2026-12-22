/**
 * Sound effects. One AudioContext serves the whole page; browsers only allow it
 * to start from a user gesture, so it is created on the first pointer press.
 * @module sound-service
 */

import { loadMuted, saveMuted } from './preferences.js';

/** Replayed moves arrive in a burst; stones closer together than this stay silent. */
const MIN_STONE_GAP_MS = 60;

/** @type {AudioContext|null} */
let audioCtx = null;
let muted = loadMuted();
let lastStoneAt = -Infinity;

document.addEventListener('pointerdown', () => {
  const AudioContextClass = window.AudioContext || window.webkitAudioContext;
  if (!audioCtx && AudioContextClass) audioCtx = new AudioContextClass();
}, { once: true });

/** @returns {boolean} */
export function isMuted() { return muted; }

/** @param {boolean} value */
export function setMuted(value) {
  muted = value;
  saveMuted(value);
}

/**
 * @param {number} frequency
 * @param {OscillatorType} type
 * @param {number} duration - seconds
 */
function playTone(frequency, type, duration) {
  if (!audioCtx || muted) return;
  try {
    if (audioCtx.state === 'suspended') audioCtx.resume();
    const osc = audioCtx.createOscillator();
    const gain = audioCtx.createGain();
    osc.connect(gain);
    gain.connect(audioCtx.destination);
    osc.type = type;
    osc.frequency.value = frequency;
    gain.gain.setValueAtTime(0.12, audioCtx.currentTime);
    gain.gain.exponentialRampToValueAtTime(0.001, audioCtx.currentTime + duration);
    osc.start();
    osc.stop(audioCtx.currentTime + duration);
  } catch (_) { /* sound is optional */ }
}

/** Play the click of a stone being placed. */
export function playStoneSound() {
  const now = performance.now();
  if (now - lastStoneAt < MIN_STONE_GAP_MS) return;
  lastStoneAt = now;
  playTone(800, 'sine', 0.08);
}

/**
 * Play the end-of-game tune.
 * @param {boolean} isWin
 */
export function playResultSound(isWin) {
  const frequencies = isWin ? [523, 659, 784] : [400, 300];
  frequencies.forEach((frequency, i) => {
    setTimeout(() => playTone(frequency, isWin ? 'sine' : 'triangle', 0.2), i * 150);
  });
}
