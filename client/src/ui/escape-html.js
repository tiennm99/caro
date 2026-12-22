/**
 * Escapes text for use inside an HTML template string.
 * @module escape-html
 */

const ENTITIES = Object.freeze({
  '&': '&amp;',
  '<': '&lt;',
  '>': '&gt;',
  '"': '&quot;',
  "'": '&#39;',
  '`': '&#96;'
});

/**
 * Every nickname, owner or other server string must pass through here before it
 * goes into innerHTML, in element content and in quoted attributes alike.
 * @param {*} value
 * @returns {string}
 */
export function escapeHtml(value) {
  return String(value ?? '').replace(/[&<>"'`]/g, ch => ENTITIES[ch]);
}
