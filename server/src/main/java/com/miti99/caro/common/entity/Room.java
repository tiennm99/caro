package com.miti99.caro.common.entity;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentSkipListMap;
import java.util.concurrent.Future;

import com.miti99.caro.common.enums.RoomStatus;
import com.miti99.caro.common.enums.RoomType;
import com.miti99.caro.common.enums.PieceType;

public class Room {

	private int id;

	private String roomOwner;

	private RoomStatus status;

	private RoomType type;

	private Map<Integer, ClientSide> clientSideMap;

	private LinkedList<ClientSide> clientSideList;

	private Board gameBoard;

	private int blackPlayerId = -1;

	private int whitePlayerId = -1;

	private PieceType currentTurn = PieceType.BLACK;

	private int difficultyCoefficient;

	/** Last time something happened in the room; an idle room expires. */
	private long lastActivityTime;

	/** Goes up with every game, so late work can tell a rematch from the game it was started for. */
	private int gameNumber;

	/** Ids of the players who asked for a rematch since the game ended. */
	private final Set<Integer> rematchVotes = new HashSet<>();

	private List<GameMove> moveHistory;

	/** The latest search for a robot move, or null when there was none. */
	private Future<?> robotSearch;

	/** List of spectators */
	private List<ClientSide> watcherList = new ArrayList<>(5);

	public Room() {
	}

	public Room(int id) {
		this.id = id;
		this.clientSideMap = new ConcurrentSkipListMap<>();
		this.clientSideList = new LinkedList<>();
		this.status = RoomStatus.WAITING;
		this.gameBoard = new Board();
		this.moveHistory = new ArrayList<>();
		this.currentTurn = PieceType.BLACK;
	}

	public long getLastActivityTime() {
		return lastActivityTime;
	}

	public void setLastActivityTime(long lastActivityTime) {
		this.lastActivityTime = lastActivityTime;
	}

	public int getGameNumber() {
		return gameNumber;
	}

	public Set<Integer> getRematchVotes() {
		return rematchVotes;
	}

	public void setRobotSearch(Future<?> robotSearch) {
		this.robotSearch = robotSearch;
	}

	/** Drops a search still waiting for its turn, so a closed room does not hold up the others. */
	public void cancelRobotSearch() {
		if (robotSearch != null) {
			robotSearch.cancel(false);
		}
	}

	public final int getDifficultyCoefficient() {
		return difficultyCoefficient;
	}

	public final void setDifficultyCoefficient(int difficultyCoefficient) {
		this.difficultyCoefficient = difficultyCoefficient;
	}

	public final RoomType getType() {
		return type;
	}

	public final void setType(RoomType type) {
		this.type = type;
	}

	public final Board getGameBoard() {
		return gameBoard;
	}

	public final void setGameBoard(Board gameBoard) {
		this.gameBoard = gameBoard;
	}

	public int getBlackPlayerId() {
		return blackPlayerId;
	}

	public void setBlackPlayerId(int blackPlayerId) {
		this.blackPlayerId = blackPlayerId;
	}

	public int getWhitePlayerId() {
		return whitePlayerId;
	}

	public void setWhitePlayerId(int whitePlayerId) {
		this.whitePlayerId = whitePlayerId;
	}

	public PieceType getCurrentTurn() {
		return currentTurn;
	}

	public void setCurrentTurn(PieceType currentTurn) {
		this.currentTurn = currentTurn;
	}

	public void switchTurn() {
		this.currentTurn = (this.currentTurn == PieceType.BLACK) ? PieceType.WHITE : PieceType.BLACK;
	}

	public LinkedList<ClientSide> getClientSideList() {
		return clientSideList;
	}

	public void setClientSideList(LinkedList<ClientSide> clientSideList) {
		this.clientSideList = clientSideList;
	}

	public List<GameMove> getMoveHistory() {
		return moveHistory;
	}

	public void setMoveHistory(List<GameMove> moveHistory) {
		this.moveHistory = moveHistory;
	}

	public void addMove(GameMove move) {
		this.moveHistory.add(move);
	}

	/** Clears the board and starts a new game with the given colours. */
	public void startGame(int blackPlayerId, int whitePlayerId) {
		resetGame();
		this.blackPlayerId = blackPlayerId;
		this.whitePlayerId = whitePlayerId;
		this.rematchVotes.clear();
		this.gameNumber++;
		this.status = RoomStatus.PLAYING;
	}

	public boolean isSeated(ClientSide client) {
		return clientSideMap.containsKey(client.getId());
	}

	public void resetGame() {
		this.gameBoard.reset();
		this.moveHistory.clear();
		this.currentTurn = PieceType.BLACK;
	}

	public final String getRoomOwner() {
		return roomOwner;
	}

	public final void setRoomOwner(String roomOwner) {
		this.roomOwner = roomOwner;
	}

	public final int getId() {
		return id;
	}

	public final void setId(int id) {
		this.id = id;
	}

	public final RoomStatus getStatus() {
		return status;
	}

	public final void setStatus(RoomStatus status) {
		this.status = status;
	}

	public final Map<Integer, ClientSide> getClientSideMap() {
		return clientSideMap;
	}

	public final void setClientSideMap(Map<Integer, ClientSide> clientSideMap) {
		this.clientSideMap = clientSideMap;
	}

	public boolean isPlayerTurn(int playerId) {
		return (currentTurn == PieceType.BLACK && playerId == blackPlayerId) ||
			   (currentTurn == PieceType.WHITE && playerId == whitePlayerId);
	}

	public PieceType getPlayerPiece(int playerId) {
		if (playerId == blackPlayerId) {
			return PieceType.BLACK;
		} else if (playerId == whitePlayerId) {
			return PieceType.WHITE;
		}
		return PieceType.EMPTY;
	}

	public List<ClientSide> getWatcherList() {
		return watcherList;
	}
}
