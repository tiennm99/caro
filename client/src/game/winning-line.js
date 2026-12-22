/**
 * Finds the stones that won a game. Pure.
 * @module winning-line
 */

const WIN_LENGTH = 5;

/** Horizontal, vertical and both diagonals, as [row step, column step]. */
const DIRECTIONS = [[0, 1], [1, 0], [1, 1], [1, -1]];

/**
 * Find the cells of the winning line. Only the last move can have won, so the
 * search looks at the lines through it.
 * @param {{ row: number, col: number, piece: string }[]} moves - in playing order
 * @returns {{ row: number, col: number }[]} empty when the last move did not win
 */
export function findWinningCells(moves) {
  if (moves.length === 0) return [];
  const last = moves[moves.length - 1];
  const key = (row, col) => `${row},${col}`;
  const own = new Set(moves.filter(m => m.piece === last.piece).map(m => key(m.row, m.col)));
  /** @type {Map<string, { row: number, col: number }>} */
  const winning = new Map();

  for (const [dRow, dCol] of DIRECTIONS) {
    let row = last.row;
    let col = last.col;
    while (own.has(key(row - dRow, col - dCol))) { row -= dRow; col -= dCol; }
    const line = [];
    while (own.has(key(row, col))) {
      line.push({ row, col });
      row += dRow;
      col += dCol;
    }
    if (line.length < WIN_LENGTH) continue;
    for (const cell of line) winning.set(key(cell.row, cell.col), cell);
  }
  return [...winning.values()];
}
