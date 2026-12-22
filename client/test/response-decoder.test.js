import { describe, expect, it } from 'vitest';
import { decodeResponse } from '../src/services/response-decoder.js';
import { miti99 } from '../src/generated/protocol.js';

const text = (value) => [...new TextEncoder().encode(value)];

/**
 * Bytes of a GameMoveSuccess as protobuf-java writes them: fields in order, and
 * nothing at all for a zero row or column.
 */
function moveFrame(row, col) {
  const body = [
    ...(row ? [0x08, row] : []),
    ...(col ? [0x10, col] : []),
    0x1a, 5, ...text('BLACK'),
    0x22, 3, ...text('Ann'),
    0x28, 7
  ];
  return Uint8Array.from([0x62, body.length, ...body]);
}

describe('decodeResponse', () => {
  it.each([[0, 0], [0, 5], [5, 0], [5, 5]])('keeps row %i and column %i as numbers', (row, col) => {
    expect(decodeResponse(moveFrame(row, col))).toEqual({
      caseName: 'gameMoveSuccess',
      payload: { row, col, piece: 'BLACK', playerNickname: 'Ann', playerId: 7 }
    });
  });

  it('fills in the prompt length, an empty room list and empty strings', () => {
    const { Response } = miti99.caro.protocol;
    const decode = (message) => decodeResponse(Response.encode(Response.create(message)).finish()).payload;
    expect(decode({ nicknameSet: {} })).toEqual({ invalidLength: 0 });
    expect(decode({ showRooms: {} })).toEqual({ rooms: [] });
    expect(decode({ clientExit: { reason: 'IDLE_TIMEOUT' } }))
      .toEqual({ roomId: 0, exitClientId: 0, exitClientNickname: '', reason: 'IDLE_TIMEOUT' });
  });

  it('returns null for a frame without a payload and throws on garbage', () => {
    expect(decodeResponse(new Uint8Array())).toBeNull();
    expect(() => decodeResponse(Uint8Array.from([0x62, 0x7f, 0x01]))).toThrow();
  });
});
