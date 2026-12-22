/**
 * Nickname rules, kept in step with the server's.
 * @module nickname
 */

export const MAX_NICKNAME_LENGTH = 10;

export const NICKNAME_RULE = 'Nickname must be 1 to 10 visible characters';

/**
 * @param {string} nickname - already trimmed
 * @returns {boolean}
 */
export function isValidNickname(nickname) {
  return nickname.length >= 1
    && nickname.length <= MAX_NICKNAME_LENGTH
    && !/\p{Cc}/u.test(nickname);
}
