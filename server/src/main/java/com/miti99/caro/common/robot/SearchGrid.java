package com.miti99.caro.common.robot;

import java.util.Arrays;

import com.miti99.caro.common.entity.Board;
import com.miti99.caro.common.enums.PieceType;

/**
 * A board for the robot's search: flat, quick to change and undo, and able to say
 * how much a stone on an empty cell would be worth to either colour.
 */
final class SearchGrid {

	static final int SIZE = Board.BOARD_SIZE;
	static final int CELLS = SIZE * SIZE;

	static final int BLACK = 1;
	static final int WHITE = 2;

	/** Each rank outweighs any sum of the ranks below it. */
	static final int FIVE = 100_000_000;
	static final int OPEN_FOUR = 1_000_000;
	static final int FOUR_AND_THREE = 200_000;
	static final int DOUBLE_THREE = 100_000;

	/** Value of a single line, by {@link LineShape} ordinal. */
	private static final int[] LINE_VALUES = {FIVE, OPEN_FOUR, 1_500, 1_200, 1_000, 120, 100, 10, 0};

	/** Empty cells this close to a stone are worth looking at. */
	private static final int NEAR = 2;

	private static final int[][] DIRECTIONS = {{0, 1}, {1, 0}, {1, 1}, {1, -1}};
	private static final int LINE_CELLS = 2 * LineShape.REACH;

	/** For each cell and direction, the cells of that line in order; {@code CELLS} is off the board. */
	private static final int[][] LINES = new int[CELLS][DIRECTIONS.length * LINE_CELLS];
	private static final int[][] NEIGHBOURS = new int[CELLS][];

	static {
		for (int cell = 0; cell < CELLS; cell++) {
			int row = cell / SIZE;
			int col = cell % SIZE;
			int next = 0;
			for (int[] direction : DIRECTIONS) {
				for (int step = -LineShape.REACH; step <= LineShape.REACH; step++) {
					if (step != 0) {
						LINES[cell][next++] = indexOf(row + step * direction[0], col + step * direction[1]);
					}
				}
			}
			NEIGHBOURS[cell] = neighboursOf(row, col);
		}
	}

	/** Stones by cell, with one extra cell that stands for everything off the board. */
	private final int[] stones = new int[CELLS + 1];

	/** Number of stones within reach of each cell. */
	private final int[] nearby = new int[CELLS];

	private int stoneCount;

	SearchGrid(Board board) {
		stones[CELLS] = BLACK | WHITE;
		for (int cell = 0; cell < CELLS; cell++) {
			PieceType piece = board.getPiece(cell / SIZE, cell % SIZE);
			if (piece != PieceType.EMPTY) {
				place(cell, colourOf(piece));
			}
		}
	}

	static int colourOf(PieceType piece) {
		return piece == PieceType.BLACK ? BLACK : WHITE;
	}

	static int opponentOf(int colour) {
		return BLACK + WHITE - colour;
	}

	void place(int cell, int colour) {
		stones[cell] = colour;
		stoneCount++;
		for (int neighbour : NEIGHBOURS[cell]) {
			nearby[neighbour]++;
		}
	}

	void remove(int cell) {
		stones[cell] = 0;
		stoneCount--;
		for (int neighbour : NEIGHBOURS[cell]) {
			nearby[neighbour]--;
		}
	}

	boolean isEmptyBoard() {
		return stoneCount == 0;
	}

	boolean isCandidate(int cell) {
		return stones[cell] == 0 && nearby[cell] > 0;
	}

	/** Value for {@code colour} of placing a stone on the empty {@code cell}. */
	int valueOf(int cell, int colour) {
		int[] line = LINES[cell];
		int sum = 0;
		int fours = 0;
		int threes = 0;
		for (int from = 0; from < line.length; from += LINE_CELLS) {
			LineShape shape = LineShape.of(codeOf(line, from, colour));
			switch (shape) {
				case FIVE -> {
					return FIVE;
				}
				case FOUR -> fours++;
				case OPEN_THREE, BROKEN_THREE -> threes++;
				default -> {
				}
			}
			sum += LINE_VALUES[shape.ordinal()];
		}
		if (sum >= OPEN_FOUR || fours >= 2) {
			return OPEN_FOUR;
		}
		if (fours == 1 && threes > 0) {
			return FOUR_AND_THREE;
		}
		if (threes >= 2) {
			return DOUBLE_THREE;
		}
		return sum;
	}

	private int codeOf(int[] line, int from, int colour) {
		int code = 0;
		for (int i = from + LINE_CELLS - 1; i >= from; i--) {
			int stone = stones[line[i]];
			int state = stone == 0 ? LineShape.EMPTY : stone == colour ? LineShape.OWN : LineShape.CLOSED;
			code = code * 3 + state;
		}
		return code;
	}

	private static int indexOf(int row, int col) {
		boolean onBoard = row >= 0 && row < SIZE && col >= 0 && col < SIZE;
		return onBoard ? row * SIZE + col : CELLS;
	}

	private static int[] neighboursOf(int row, int col) {
		int[] found = new int[(2 * NEAR + 1) * (2 * NEAR + 1)];
		int count = 0;
		for (int r = row - NEAR; r <= row + NEAR; r++) {
			for (int c = col - NEAR; c <= col + NEAR; c++) {
				int index = indexOf(r, c);
				if (index != CELLS && (r != row || c != col)) {
					found[count++] = index;
				}
			}
		}
		return Arrays.copyOf(found, count);
	}
}
