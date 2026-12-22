import { describe, expect, it } from 'vitest';
import { findWinningCells } from '../src/game/winning-line.js';

const black = (row, col) => ({ row, col, piece: 'BLACK' });
const white = (row, col) => ({ row, col, piece: 'WHITE' });
const sorted = (cells) => cells.map(({ row, col }) => [row, col]).sort((a, b) => a[0] - b[0] || a[1] - b[1]);

/** Interleave white stones, none of which line up, between black's moves. */
function game(blackCells) {
  return blackCells.flatMap(([row, col], i) => (i === 0 ? [] : [white(14 - (i % 2), i * 3)]).concat(black(row, col)));
}

describe('findWinningCells', () => {
  it.each([
    ['horizontal on row 0', [[0, 0], [0, 1], [0, 3], [0, 4], [0, 2]]],
    ['vertical on column 0', [[4, 0], [3, 0], [2, 0], [1, 0], [0, 0]]],
    ['falling diagonal from the corner', [[0, 0], [1, 1], [2, 2], [3, 3], [4, 4]]],
    ['rising diagonal to row 0', [[4, 6], [3, 7], [1, 9], [0, 10], [2, 8]]],
    ['ending on the last row and column', [[10, 10], [11, 11], [12, 12], [13, 13], [14, 14]]],
  ])('finds a %s win', (_name, cells) => {
    expect(sorted(findWinningCells(game(cells)))).toEqual(sorted(cells.map(([row, col]) => ({ row, col }))));
  });

  it('marks both lines when the last stone completes two', () => {
    const cells = [[7, 3], [7, 4], [7, 5], [7, 6], [3, 7], [4, 7], [5, 7], [6, 7], [7, 7]];
    expect(findWinningCells(game(cells))).toHaveLength(9);
  });

  it('finds nothing before the first move, on four in a row, or across a gap or colour', () => {
    expect(findWinningCells([])).toEqual([]);
    expect(findWinningCells(game([[7, 1], [7, 2], [7, 3], [7, 4]]))).toEqual([]);
    expect(findWinningCells(game([[7, 1], [7, 2], [7, 3], [7, 5], [7, 6]]))).toEqual([]);
    expect(findWinningCells([black(7, 1), black(7, 2), white(7, 3), black(7, 4), black(7, 5)])).toEqual([]);
  });

  it('finds nothing on a full board without a five', () => {
    const moves = [];
    for (let row = 0; row < 15; row++) {
      for (let col = 0; col < 15; col++) {
        const isBlack = (Math.floor(col / 2) + row) % 2 === 0;
        moves.push(isBlack ? black(row, col) : white(row, col));
      }
    }
    expect(moves).toHaveLength(225);
    expect(findWinningCells(moves)).toEqual([]);
  });
});
