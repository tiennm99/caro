package com.miti99.caro.common.robot;

/**
 * What a stone makes of one line through it, from strongest to weakest.
 *
 * <p>A line is the four cells on each side of the stone, which is every cell that
 * can share a five with it. Each cell counts as empty, own, or closed (an opponent
 * stone or the edge). Shapes are defined by what the next own stone would make, so
 * gaps such as {@code XX_X} need no special cases. All 3^8 lines are worked out once.
 */
enum LineShape {

	/** Five or more in a row. */
	FIVE,

	/** Two different cells would each make a five, so one stone cannot stop it. */
	OPEN_FOUR,

	/** One cell would make a five. */
	FOUR,

	/** Several cells would make an open four. */
	OPEN_THREE,

	/** One cell would make an open four, usually the gap in {@code XX_X}. */
	BROKEN_THREE,

	/** Can become a four, but not an open one. */
	CLOSED_THREE,

	/** Can become a three that threatens an open four. */
	OPEN_TWO,

	/** Can become a closed three. */
	CLOSED_TWO,

	NONE;

	/** Cells looked at on each side of the stone. */
	static final int REACH = 4;

	static final int EMPTY = 0;
	static final int OWN = 1;
	static final int CLOSED = 2;

	private static final int CELLS = 2 * REACH;
	private static final int[] POWERS = new int[CELLS];
	private static final LineShape[] TABLE;

	static {
		int size = 1;
		for (int i = 0; i < CELLS; i++) {
			POWERS[i] = size;
			size *= 3;
		}
		TABLE = new LineShape[size];
		for (int code = 0; code < size; code++) {
			classify(code);
		}
	}

	/**
	 * @param code base-3 number whose digit {@code i} is the state of the i-th cell of
	 *             the line, read from one end to the other and skipping the stone itself
	 */
	static LineShape of(int code) {
		return TABLE[code];
	}

	private static LineShape classify(int code) {
		if (TABLE[code] == null) {
			TABLE[code] = compute(code);
		}
		return TABLE[code];
	}

	private static LineShape compute(int code) {
		if (runLength(code) >= 5) {
			return FIVE;
		}
		int[] next = new int[values().length];
		for (int i = 0; i < CELLS; i++) {
			if (stateAt(code, i) == EMPTY) {
				next[classify(code + POWERS[i] * OWN).ordinal()]++;
			}
		}
		if (next[FIVE.ordinal()] >= 2) {
			return OPEN_FOUR;
		}
		if (next[FIVE.ordinal()] == 1) {
			return FOUR;
		}
		if (next[OPEN_FOUR.ordinal()] >= 2) {
			return OPEN_THREE;
		}
		if (next[OPEN_FOUR.ordinal()] == 1) {
			return BROKEN_THREE;
		}
		if (next[FOUR.ordinal()] > 0) {
			return CLOSED_THREE;
		}
		if (next[OPEN_THREE.ordinal()] + next[BROKEN_THREE.ordinal()] > 0) {
			return OPEN_TWO;
		}
		return next[CLOSED_THREE.ordinal()] > 0 ? CLOSED_TWO : NONE;
	}

	private static int runLength(int code) {
		int run = 1;
		for (int i = REACH - 1; i >= 0 && stateAt(code, i) == OWN; i--) {
			run++;
		}
		for (int i = REACH; i < CELLS && stateAt(code, i) == OWN; i++) {
			run++;
		}
		return run;
	}

	private static int stateAt(int code, int cell) {
		return code / POWERS[cell] % 3;
	}
}
