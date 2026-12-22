import { describe, expect, it } from 'vitest';
import { escapeHtml } from '../src/ui/escape-html.js';
import { isValidNickname } from '../src/game/nickname.js';
import { canJoin, canWatch, sortRooms } from '../src/game/room-list.js';

describe('escapeHtml', () => {
  it('escapes every character that can leave text or an attribute', () => {
    expect(escapeHtml(`&<>"'\``)).toBe('&amp;&lt;&gt;&quot;&#39;&#96;');
    expect(escapeHtml('&amp;')).toBe('&amp;amp;');
  });

  it('accepts numbers and missing values', () => {
    expect(escapeHtml(0)).toBe('0');
    expect(escapeHtml(null)).toBe('');
    expect(escapeHtml(undefined)).toBe('');
  });
});

describe('isValidNickname', () => {
  it('takes 1 to 10 characters without control characters', () => {
    expect(isValidNickname('a')).toBe(true);
    expect(isValidNickname('1234567890')).toBe(true);
    expect(isValidNickname('Tiến')).toBe(true);
    expect(isValidNickname('')).toBe(false);
    expect(isValidNickname('12345678901')).toBe(false);
    expect(isValidNickname('a\u0007b')).toBe(false);
    expect(isValidNickname('a\u0085b')).toBe(false);
  });
});

describe('room list rules', () => {
  const room = (roomId, roomType, status) => ({ roomId, roomType, status, roomOwner: 'x', roomClientCount: 1 });

  it('offers Join only for waiting PvP rooms and Watch only once a game exists', () => {
    const offers = (type, status) => [canJoin(room(1, type, status)), canWatch(room(1, type, status))];
    expect(offers('PVP', 'WAITING')).toEqual([true, false]);
    expect(offers('PVP', 'PLAYING')).toEqual([false, true]);
    expect(offers('PVP', 'FINISHED')).toEqual([false, true]);
    expect(offers('PVE', 'PLAYING')).toEqual([false, true]);
    expect(offers('PVE', 'WAITING')).toEqual([false, false]);
  });

  it('lists joinable rooms first, then by id, without touching the input', () => {
    const rooms = [room(3, 'PVP', 'PLAYING'), room(9, 'PVP', 'WAITING'), room(1, 'PVE', 'PLAYING'), room(4, 'PVP', 'WAITING')];
    expect(sortRooms(rooms).map(r => r.roomId)).toEqual([4, 9, 1, 3]);
    expect(rooms[0].roomId).toBe(3);
  });
});
