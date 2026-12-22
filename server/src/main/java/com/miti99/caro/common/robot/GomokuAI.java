package com.miti99.caro.common.robot;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.TimeUnit;

import com.miti99.caro.common.entity.Board;
import com.miti99.caro.common.entity.GameMove;
import com.miti99.caro.common.enums.PieceType;

/**
 * Picks moves for the robot. Easy (1) mostly wanders near the action, Medium (2)
 * plays the best-looking cell, and Hard (3) searches a few moves ahead.
 */
public class GomokuAI {

	private static final int MAX_DEPTH = 4;
	private static final int MAX_BRANCHES = 12;
	private static final long SEARCH_BUDGET_NANOS = TimeUnit.MILLISECONDS.toNanos(300);

	/** Score of a won position. Wins that take longer are worth a little less. */
	private static final int WIN = 1_000_000_000;
	private static final int WIN_PER_PLY = 1_000;
	private static final int WIN_THRESHOLD = WIN / 2;

	/** Medium treats moves within this share of the best one as equally good. */
	private static final double NEAR_EQUAL = 0.95;

	/** Random preference per root move, small enough to only separate similar positions. */
	private static final int ROOT_NOISE = 20;

	private final Random random;
	private final PieceType aiPiece;
	private final int own;
	private final int opponent;

	/** Set when the search runs out of time; the unfinished results are then dropped. */
	private boolean outOfTime;
	private long deadline;

	/** A cell and how good a stone there looks without searching. */
	private record Candidate(int cell, int attack, int defence) {

		/** An own shape beats the same shape of the opponent, but not a stronger one. */
		int score() {
			return attack + attack / 2 + defence;
		}
	}

	public GomokuAI(PieceType aiPiece) {
		this(aiPiece, new Random());
	}

	public GomokuAI(PieceType aiPiece, Random random) {
		this.aiPiece = aiPiece;
		this.random = random;
		// Neighbouring seeds share almost the same first value, so skip it
		random.nextInt();
		this.own = SearchGrid.colourOf(aiPiece);
		this.opponent = SearchGrid.opponentOf(own);
	}

	/** Returns the next move, or null when the board is full. */
	public GameMove getNextMove(Board board, int difficulty) {
		SearchGrid grid = new SearchGrid(board);
		if (grid.isEmptyBoard()) {
			return moveAt(SearchGrid.CELLS / 2);
		}
		List<Candidate> candidates = candidates(grid, own);
		if (candidates.isEmpty()) {
			return null;
		}
		Candidate choice = switch (difficulty) {
			case 2 -> chooseMedium(candidates);
			case 3 -> chooseHard(grid, candidates);
			default -> chooseEasy(candidates);
		};
		return moveAt(choice.cell());
	}

	private Candidate chooseEasy(List<Candidate> candidates) {
		for (Candidate candidate : candidates) {
			if (candidate.attack() == SearchGrid.FIVE) {
				return candidate;
			}
		}
		if (random.nextBoolean()) {
			for (Candidate candidate : candidates) {
				if (candidate.defence() == SearchGrid.FIVE) {
					return candidate;
				}
			}
		}
		return candidates.get(random.nextInt(candidates.size()));
	}

	private Candidate chooseMedium(List<Candidate> candidates) {
		int best = candidates.stream().mapToInt(Candidate::score).max().orElseThrow();
		List<Candidate> nearlyBest = candidates.stream()
				.filter(candidate -> candidate.score() >= best * NEAR_EQUAL)
				.toList();
		return nearlyBest.get(random.nextInt(nearlyBest.size()));
	}

	/** Iterative deepening: each pass searches one ply further and tries the best move so far first. */
	private Candidate chooseHard(SearchGrid grid, List<Candidate> candidates) {
		List<Candidate> moves = branches(candidates);
		Candidate best = moves.getFirst();
		if (moves.size() == 1 || best.attack() >= SearchGrid.OPEN_FOUR) {
			return best;
		}
		int[] noise = random.ints(SearchGrid.CELLS, 0, ROOT_NOISE).toArray();
		outOfTime = false;
		deadline = System.nanoTime() + SEARCH_BUDGET_NANOS;

		for (int depth = 1; depth <= MAX_DEPTH && !outOfTime; depth++) {
			int bestScore = -Integer.MAX_VALUE;
			for (Candidate move : List.copyOf(moves)) {
				int bonus = noise[move.cell()];
				grid.place(move.cell(), own);
				int alpha = Math.max(bestScore, -WIN) - bonus;
				int score = bonus - search(grid, opponent, depth - 1, 1, -WIN, -alpha);
				grid.remove(move.cell());
				if (outOfTime) {
					break;
				}
				if (score > bestScore) {
					bestScore = score;
					best = move;
				}
			}
			moves.remove(best);
			moves.addFirst(best);
			if (Math.abs(bestScore) > WIN_THRESHOLD) {
				break;
			}
		}
		return best;
	}

	/** Negamax with alpha-beta pruning. The score is from the view of {@code colour}, who is to move. */
	private int search(SearchGrid grid, int colour, int depth, int ply, int alpha, int beta) {
		if (System.nanoTime() - deadline > 0) {
			outOfTime = true;
			return 0;
		}
		List<Candidate> candidates = candidates(grid, colour);
		if (candidates.isEmpty()) {
			return 0;
		}

		int bestAttack = 0;
		int fivesToBlock = 0;
		for (Candidate candidate : candidates) {
			bestAttack = Math.max(bestAttack, candidate.attack());
			if (candidate.defence() == SearchGrid.FIVE) {
				fivesToBlock++;
			}
		}
		if (bestAttack == SearchGrid.FIVE) {
			return WIN - ply * WIN_PER_PLY;
		}
		if (fivesToBlock >= 2) {
			return -(WIN - (ply + 1) * WIN_PER_PLY);
		}
		if (fivesToBlock == 0 && bestAttack == SearchGrid.OPEN_FOUR) {
			return WIN - (ply + 2) * WIN_PER_PLY;
		}
		if (depth == 0) {
			return evaluate(candidates);
		}

		int best = -WIN;
		for (Candidate move : branches(candidates)) {
			grid.place(move.cell(), colour);
			int score = -search(grid, SearchGrid.opponentOf(colour), depth - 1, ply + 1, -beta, -Math.max(alpha, best));
			grid.remove(move.cell());
			if (outOfTime) {
				return 0;
			}
			best = Math.max(best, score);
			if (best >= beta) {
				break;
			}
		}
		return best;
	}

	/** The potential of every cell for the side to move against that for the other side. */
	private static int evaluate(List<Candidate> candidates) {
		int attack = 0;
		int defence = 0;
		for (Candidate candidate : candidates) {
			attack += potential(candidate.attack());
			defence += potential(candidate.defence());
		}
		return attack + attack / 4 - defence;
	}

	/** Flattens the ranks, so that one strong cell does not hide the rest of the position. */
	private static int potential(int value) {
		if (value >= SearchGrid.OPEN_FOUR) {
			return 6_000;
		}
		return value >= SearchGrid.DOUBLE_THREE ? 4_000 : value;
	}

	/** The moves worth searching, best first. */
	private static List<Candidate> branches(List<Candidate> candidates) {
		List<Candidate> sorted = new ArrayList<>(candidates);
		sorted.sort((a, b) -> Integer.compare(b.score(), a.score()));
		// The opponent is one stone from winning: only a win or a block matters
		if (sorted.getFirst().score() >= SearchGrid.FIVE) {
			sorted.removeIf(candidate -> candidate.score() < SearchGrid.FIVE);
		}
		return sorted.size() > MAX_BRANCHES ? new ArrayList<>(sorted.subList(0, MAX_BRANCHES)) : sorted;
	}

	private static List<Candidate> candidates(SearchGrid grid, int colour) {
		int other = SearchGrid.opponentOf(colour);
		List<Candidate> found = new ArrayList<>();
		for (int cell = 0; cell < SearchGrid.CELLS; cell++) {
			if (grid.isCandidate(cell)) {
				found.add(new Candidate(cell, grid.valueOf(cell, colour), grid.valueOf(cell, other)));
			}
		}
		return found;
	}

	private GameMove moveAt(int cell) {
		return new GameMove(cell / SearchGrid.SIZE, cell % SearchGrid.SIZE, aiPiece, -1);
	}
}
