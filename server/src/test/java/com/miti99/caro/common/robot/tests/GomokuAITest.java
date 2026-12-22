package com.miti99.caro.common.robot.tests;

import java.util.HashSet;
import java.util.Random;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import com.miti99.caro.common.entity.Board;
import com.miti99.caro.common.entity.GameMove;
import com.miti99.caro.common.enums.GameResult;
import com.miti99.caro.common.enums.PieceType;
import com.miti99.caro.common.robot.GomokuAI;

import static org.junit.jupiter.api.Assertions.*;

public class GomokuAITest {

	@Test
	public void testEasyAIReturnsValidMove() {
		Board board = new Board();
		board.makeMove(7, 7, PieceType.BLACK);

		GomokuAI ai = new GomokuAI(PieceType.WHITE);
		GameMove move = ai.getNextMove(board, 1);

		assertNotNull(move);
		assertTrue(board.isValidMove(move.getRow(), move.getCol()));
		assertEquals(PieceType.WHITE, move.getPiece());
	}

	@Test
	public void testMediumAIReturnsValidMove() {
		Board board = new Board();
		board.makeMove(7, 7, PieceType.BLACK);

		GomokuAI ai = new GomokuAI(PieceType.WHITE);
		GameMove move = ai.getNextMove(board, 2);

		assertNotNull(move);
		assertTrue(board.isValidMove(move.getRow(), move.getCol()));
	}

	@Test
	public void testHardAIReturnsValidMove() {
		Board board = new Board();
		board.makeMove(7, 7, PieceType.BLACK);

		GomokuAI ai = new GomokuAI(PieceType.WHITE);
		GameMove move = ai.getNextMove(board, 3);

		assertNotNull(move);
		assertTrue(board.isValidMove(move.getRow(), move.getCol()));
	}

	@Test
	public void testMediumAITakesWinningMove() {
		Board board = new Board();
		// AI (WHITE) has 4 in a row at row 5, cols 0-3
		board.makeMove(5, 0, PieceType.WHITE);
		board.makeMove(5, 1, PieceType.WHITE);
		board.makeMove(5, 2, PieceType.WHITE);
		board.makeMove(5, 3, PieceType.WHITE);

		GomokuAI ai = new GomokuAI(PieceType.WHITE);
		GameMove move = ai.getNextMove(board, 2);

		assertNotNull(move);
		// AI should place at (5,4) to win
		assertEquals(5, move.getRow());
		assertEquals(4, move.getCol());
	}

	@Test
	public void testMediumAIBlocksOpponentWin() {
		Board board = new Board();
		// Opponent (BLACK) has 4 in a row at row 3, cols 2-5
		board.makeMove(3, 2, PieceType.BLACK);
		board.makeMove(3, 3, PieceType.BLACK);
		board.makeMove(3, 4, PieceType.BLACK);
		board.makeMove(3, 5, PieceType.BLACK);

		GomokuAI ai = new GomokuAI(PieceType.WHITE);
		GameMove move = ai.getNextMove(board, 2);

		assertNotNull(move);
		// AI should block at (3,1) or (3,6)
		assertEquals(3, move.getRow());
		assertTrue(move.getCol() == 1 || move.getCol() == 6);
	}

	@Test
	public void testAIOnEmptyBoard() {
		Board board = new Board();
		GomokuAI ai = new GomokuAI(PieceType.BLACK);
		GameMove move = ai.getNextMove(board, 2);

		assertNotNull(move);
		assertTrue(board.isValidMove(move.getRow(), move.getCol()));
	}

	@Test
	public void testAIAsBlackPiece() {
		Board board = new Board();
		GomokuAI ai = new GomokuAI(PieceType.BLACK);
		GameMove move = ai.getNextMove(board, 1);

		assertNotNull(move);
		assertEquals(PieceType.BLACK, move.getPiece());
	}

	@Test
	public void testDefaultDifficultyFallsBackToEasy() {
		Board board = new Board();
		board.makeMove(7, 7, PieceType.BLACK);

		GomokuAI ai = new GomokuAI(PieceType.WHITE);
		// Invalid difficulty should fall back to easy
		GameMove move = ai.getNextMove(board, 99);

		assertNotNull(move);
		assertTrue(board.isValidMove(move.getRow(), move.getCol()));
	}

	// --- Playing strength ---

	private static final int SEEDS = 10;

	private static Board boardOf(int[][] black, int[][] white) {
		Board board = new Board();
		for (int[] cell : black) {
			assertTrue(board.makeMove(cell[0], cell[1], PieceType.BLACK));
		}
		for (int[] cell : white) {
			assertTrue(board.makeMove(cell[0], cell[1], PieceType.WHITE));
		}
		return board;
	}

	private static GameMove reply(Board board, PieceType piece, int difficulty, int seed) {
		return new GomokuAI(piece, new Random(seed)).getNextMove(board, difficulty);
	}

	/** True when black can place one stone in the row that leaves two cells each making five. */
	private static boolean blackCanMakeOpenFourInRow(Board board, int row) {
		for (int col = 0; col < Board.BOARD_SIZE; col++) {
			Board next = board.copy();
			if (!next.makeMove(row, col, PieceType.BLACK)) {
				continue;
			}
			int fives = 0;
			for (int last = 0; last < Board.BOARD_SIZE; last++) {
				Board end = next.copy();
				if (end.makeMove(row, last, PieceType.BLACK) && end.isGameOver()) {
					fives++;
				}
			}
			if (fives >= 2) {
				return true;
			}
		}
		return false;
	}

	@ParameterizedTest
	@ValueSource(ints = {2, 3})
	public void testStopsOpenThree(int difficulty) {
		int[][][] threes = {
				{{7, 6}, {7, 7}, {7, 8}},
				{{7, 5}, {7, 6}, {7, 8}},
		};
		for (int[][] three : threes) {
			for (int seed = 0; seed < SEEDS; seed++) {
				Board board = boardOf(three, new int[][]{{2, 2}, {12, 11}});
				assertTrue(blackCanMakeOpenFourInRow(board, 7));
				GameMove move = reply(board, PieceType.WHITE, difficulty, seed);
				assertTrue(board.makeMove(move.getRow(), move.getCol(), PieceType.WHITE));
				assertFalse(blackCanMakeOpenFourInRow(board, 7), "after " + move);
			}
		}
	}

	@ParameterizedTest
	@ValueSource(ints = {2, 3})
	public void testBlocksHalfOpenFourAndGappedFour(int difficulty) {
		for (int seed = 0; seed < SEEDS; seed++) {
			Board halfOpen = boardOf(new int[][]{{3, 2}, {3, 3}, {3, 4}, {3, 5}}, new int[][]{{3, 1}, {9, 9}, {9, 10}});
			GameMove move = reply(halfOpen, PieceType.WHITE, difficulty, seed);
			assertEquals("3,6", move.getRow() + "," + move.getCol());

			Board gapped = boardOf(new int[][]{{3, 2}, {3, 3}, {3, 5}, {3, 6}}, new int[][]{{9, 9}, {9, 10}, {9, 11}});
			move = reply(gapped, PieceType.WHITE, difficulty, seed);
			assertEquals("3,4", move.getRow() + "," + move.getCol());
		}
	}

	@ParameterizedTest
	@ValueSource(ints = {1, 2, 3})
	public void testTakesOwnFiveBeforeBlocking(int difficulty) {
		for (int seed = 0; seed < SEEDS; seed++) {
			Board board = boardOf(
					new int[][]{{3, 2}, {3, 3}, {3, 4}, {3, 5}},
					new int[][]{{3, 1}, {9, 4}, {9, 5}, {9, 6}, {9, 8}});
			GameMove move = reply(board, PieceType.WHITE, difficulty, seed);
			assertEquals("9,7", move.getRow() + "," + move.getCol());
		}
	}

	@ParameterizedTest
	@ValueSource(ints = {2, 3})
	public void testTurnsOwnOpenThreeIntoOpenFour(int difficulty) {
		for (int seed = 0; seed < SEEDS; seed++) {
			Board board = boardOf(new int[][]{{7, 6}, {7, 7}, {7, 8}}, new int[][]{{2, 2}, {12, 11}, {2, 12}});
			GameMove move = reply(board, PieceType.BLACK, difficulty, seed);
			assertEquals(7, move.getRow());
			assertTrue(move.getCol() == 5 || move.getCol() == 9, "played " + move);
		}
	}

	@Test
	public void testEasyBlocksAFiveOnlySometimes() {
		int blocked = 0;
		for (int seed = 0; seed < 200; seed++) {
			Board board = boardOf(new int[][]{{3, 2}, {3, 3}, {3, 4}, {3, 5}}, new int[][]{{3, 1}, {9, 9}, {9, 10}});
			GameMove move = reply(board, PieceType.WHITE, 1, seed);
			if (move.getRow() == 3 && move.getCol() == 6) {
				blocked++;
			}
		}
		assertTrue(blocked > 60 && blocked < 150, "blocked " + blocked + " of 200");
	}

	@ParameterizedTest
	@ValueSource(ints = {2, 3})
	public void testDoesNotLoseToStonesPlacedInALine(int difficulty) {
		for (int seed = 0; seed < SEEDS; seed++) {
			GomokuAI ai = new GomokuAI(PieceType.WHITE, new Random(seed));
			Board board = new Board();
			for (int col = 4; col <= 8; col++) {
				board.makeMove(11, col, PieceType.BLACK);
				assertNotEquals(GameResult.BLACK_WIN, board.getResult());
				if (board.isGameOver()) {
					break;
				}
				GameMove move = ai.getNextMove(board, difficulty);
				board.makeMove(move.getRow(), move.getCol(), PieceType.WHITE);
			}
		}
	}

	@ParameterizedTest
	@ValueSource(ints = {1, 2, 3})
	public void testRepliesToTheSameOpeningVary(int difficulty) {
		Set<String> replies = new HashSet<>();
		for (int seed = 0; seed < SEEDS; seed++) {
			GameMove move = reply(boardOf(new int[][]{{7, 7}}, new int[][]{}), PieceType.WHITE, difficulty, seed);
			replies.add(move.getRow() + "," + move.getCol());
		}
		assertTrue(replies.size() > 1, "only played " + replies);
	}

	@Test
	public void testNoMoveOnFullBoard() {
		Board board = new Board();
		for (int row = 0; row < Board.BOARD_SIZE; row++) {
			for (int col = 0; col < Board.BOARD_SIZE; col++) {
				// Pairs of stones, shifted by two on every row, never line up five
				boolean black = (2 * row + col) % 4 < 2;
				assertTrue(board.makeMove(row, col, black ? PieceType.BLACK : PieceType.WHITE));
			}
		}
		assertEquals(GameResult.DRAW, board.getResult());
		for (int difficulty = 1; difficulty <= 3; difficulty++) {
			assertNull(new GomokuAI(PieceType.WHITE).getNextMove(board, difficulty));
		}
	}

	@Test
	public void testLevelsAreOrderedByStrength() {
		int mediumOverEasy = 0;
		int hardOverMedium = 0;
		int mediumOverHard = 0;
		for (int seed = 0; seed < 20; seed++) {
			if (playGame(2, 1, seed) > 0) {
				mediumOverEasy++;
			}
			int score = playGame(3, 2, seed);
			if (score > 0) {
				hardOverMedium++;
			} else if (score < 0) {
				mediumOverHard++;
			}
		}
		System.out.println("medium-easy " + mediumOverEasy + "/20, hard-medium " + hardOverMedium + ":" + mediumOverHard);
		assertTrue(mediumOverEasy >= 18, "Medium beat Easy " + mediumOverEasy + " times");
		assertTrue(hardOverMedium > mediumOverHard, "Hard against Medium " + hardOverMedium + ":" + mediumOverHard);
	}

	/** Plays a game with colours alternating by seed. Positive when the first level wins, 0 for a draw. */
	private static int playGame(int first, int second, int seed) {
		boolean firstIsBlack = seed % 2 == 0;
		GomokuAI black = new GomokuAI(PieceType.BLACK, new Random(seed));
		GomokuAI white = new GomokuAI(PieceType.WHITE, new Random(1000 + seed));
		Board board = new Board();
		while (!board.isGameOver()) {
			boolean blackToMove = board.getMoveCount() % 2 == 0;
			int difficulty = blackToMove == firstIsBlack ? first : second;
			long start = System.nanoTime();
			GameMove move = (blackToMove ? black : white).getNextMove(board, difficulty);
			long millis = (System.nanoTime() - start) / 1_000_000;
			assertTrue(millis < 1000, "level " + difficulty + " took " + millis + " ms");
			assertTrue(board.makeMove(move.getRow(), move.getCol(), move.getPiece()));
		}
		if (board.getResult() == GameResult.DRAW) {
			return 0;
		}
		return (board.getResult() == GameResult.BLACK_WIN) == firstIsBlack ? 1 : -1;
	}
}
