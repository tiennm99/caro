package com.miti99.caro.server.tests;

import static com.miti99.caro.protocol.Response.PayloadCase.*;
import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.miti99.caro.common.entity.Room;
import com.miti99.caro.common.enums.PieceType;
import com.miti99.caro.protocol.ClientExitResponse;
import com.miti99.caro.protocol.GameStartingResponse;
import com.miti99.caro.protocol.Response;
import com.miti99.caro.protocol.Response.PayloadCase;
import com.miti99.caro.protocol.RoomSummary;
import com.miti99.caro.server.ServerContains;
import com.miti99.caro.server.event.handler.ClientOfflineHandler;
import com.miti99.caro.server.event.request.CreateRoomRequestRecord;
import com.miti99.caro.server.event.request.GetRoomsRequestRecord;
import com.miti99.caro.server.event.request.SetNicknameRequestRecord;
import com.miti99.caro.server.event.request.WatchGameExitRequestRecord;
import com.miti99.caro.server.room.GameFlow;
import com.miti99.caro.server.room.RobotScheduler;
import com.miti99.caro.server.timer.RoomClearTask;

public class GameHandlersTest {

	private static final long MINUTE = 60_000;

	private long now;
	private TestPlayer black;
	private TestPlayer white;
	private TestPlayer watcher;

	@BeforeEach
	public void setUp() {
		ServerContains.reset();
		ServerContains.setClock(() -> now);
		GameFlow.setRobotScheduler((search, apply) -> {
			apply.accept(search.get());
			return CompletableFuture.completedFuture(null);
		});
		black = new TestPlayer("black");
		white = new TestPlayer("white");
		watcher = new TestPlayer("watcher");
	}

	@AfterEach
	public void tearDown() {
		ServerContains.reset();
		GameFlow.setRobotScheduler(RobotScheduler.DELAYED);
	}

	/** Two seated players and a watcher in a running game, with all messages so far read. */
	private Room startGame() {
		int roomId = black.createRoom();
		white.join(roomId);
		watcher.watch(roomId);
		drain();
		return ServerContains.getRoom(roomId);
	}

	/** As {@link #startGame()}, played until black has five in row 7. */
	private Room finishGame() {
		Room room = startGame();
		for (int col = 0; col < 4; col++) {
			black.move(7, col);
			white.move(8, col);
		}
		black.move(7, 4);
		assertEquals(List.of(GAME_MOVE_SUCCESS, GAME_OVER), white.receivedKinds().reversed().subList(0, 2).reversed());
		drain();
		return room;
	}

	private void drain() {
		black.received();
		white.received();
		watcher.received();
	}

	private static ClientExitResponse onlyExit(TestPlayer player) {
		List<Response> responses = player.received();
		assertEquals(1, responses.size(), () -> "got " + responses);
		assertEquals(CLIENT_EXIT, responses.getFirst().getPayloadCase());
		return responses.getFirst().getClientExit();
	}

	private static void assertExit(ClientExitResponse exit, int roomId, TestPlayer leaver, String reason) {
		assertEquals(roomId, exit.getRoomId());
		assertEquals(leaver.id(), exit.getExitClientId());
		assertEquals(leaver.client.getNickname(), exit.getExitClientNickname());
		assertEquals(reason, exit.getReason());
	}

	// --- Leaving ---

	@Test
	public void testPlayerExitClosesRoomForEveryone() {
		Room room = startGame();
		white.exit();
		for (TestPlayer player : List.of(black, white, watcher)) {
			assertExit(onlyExit(player), room.getId(), white, "LEFT");
			assertEquals(0, player.client.getRoomId());
		}
		assertNull(ServerContains.getRoom(room.getId()));
	}

	@Test
	public void testWatcherExitLeavesTheGameAlone() {
		Room room = startGame();
		watcher.exit();
		assertExit(onlyExit(watcher), room.getId(), watcher, "LEFT");

		black.move(0, 0);
		assertEquals(List.of(GAME_MOVE_SUCCESS), black.receivedKinds());
		assertEquals(List.of(GAME_MOVE_SUCCESS), white.receivedKinds());
		assertEquals(List.of(), watcher.receivedKinds());
	}

	@Test
	public void testWatchGameExitLeavesTheGameAlone() {
		Room room = startGame();
		watcher.send(new WatchGameExitRequestRecord());
		assertExit(onlyExit(watcher), room.getId(), watcher, "LEFT");

		black.move(0, 0);
		assertEquals(List.of(GAME_MOVE_SUCCESS), white.receivedKinds());
		assertEquals(List.of(), watcher.receivedKinds());
	}

	@Test
	public void testWatchGameExitFromPlayerIsIgnored() {
		Room room = startGame();
		black.send(new WatchGameExitRequestRecord());
		assertEquals(List.of(), black.receivedKinds());
		assertSame(room, ServerContains.getRoom(black.client.getRoomId()));
	}

	@Test
	public void testExitWithoutRoomIsAnswered() {
		black.exit();
		assertExit(onlyExit(black), 0, black, "LEFT");
		black.send(new WatchGameExitRequestRecord());
		assertExit(onlyExit(black), 0, black, "LEFT");
	}

	@Test
	public void testPlayerDisconnectClosesRoom() {
		Room room = startGame();
		ClientOfflineHandler.handle(white.client);
		assertExit(onlyExit(black), room.getId(), white, "DISCONNECTED");
		assertExit(onlyExit(watcher), room.getId(), white, "DISCONNECTED");
		assertEquals(List.of(), white.receivedKinds());
		assertNull(ServerContains.getRoom(room.getId()));
		assertFalse(ServerContains.CLIENT_SIDE_MAP.containsKey(white.id()));
	}

	@Test
	public void testWatcherDisconnectIsSilent() {
		Room room = startGame();
		ClientOfflineHandler.handle(watcher.client);
		assertEquals(List.of(), black.receivedKinds());
		assertTrue(room.getWatcherList().isEmpty());
		assertFalse(ServerContains.CLIENT_SIDE_MAP.containsKey(watcher.id()));
		black.move(7, 7);
		assertEquals(List.of(GAME_MOVE_SUCCESS), white.receivedKinds());
	}

	// --- One room per client ---

	@Test
	public void testOwnerCannotJoinOwnRoom() {
		int roomId = black.createRoom();
		black.join(roomId);
		assertEquals(List.of(ROOM_JOIN_FAIL_FULL), black.receivedKinds());
		assertEquals(1, ServerContains.getRoom(roomId).getClientSideList().size());
	}

	@Test
	public void testCreatingARoomMidGameLeavesTheOldOne() {
		Room room = startGame();
		black.send(new CreateRoomRequestRecord());
		assertExit(onlyExit(white), room.getId(), black, "LEFT");
		assertExit(onlyExit(watcher), room.getId(), black, "LEFT");
		assertEquals(List.of(ROOM_CREATE_SUCCESS), black.receivedKinds());
		assertNull(ServerContains.getRoom(room.getId()));
		assertEquals(1, ServerContains.getRoomMap().size());
	}

	@Test
	public void testFailedRequestsKeepTheCurrentRoom() {
		Room room = startGame();
		TestPlayer other = new TestPlayer("other");
		other.createPveRoom(1);

		black.join(-1);
		black.join(other.client.getRoomId());
		black.watch(-1);
		black.createPveRoom(9);
		assertEquals(List.of(ROOM_JOIN_FAIL_NOT_FOUND, ROOM_JOIN_FAIL_FULL, ROOM_JOIN_FAIL_NOT_FOUND,
				PVE_DIFFICULTY_NOT_SUPPORT), black.receivedKinds());
		assertEquals(List.of(), white.receivedKinds());
		assertSame(room, ServerContains.getRoom(black.client.getRoomId()));
	}

	@Test
	public void testRepeatedCreateOwnsOneRoom() {
		for (int i = 0; i < 50; i++) {
			black.send(new CreateRoomRequestRecord());
		}
		assertEquals(1, ServerContains.getRoomMap().size());
		assertEquals(black.client.getRoomId(), ServerContains.getRoomMap().keySet().iterator().next());
		assertFalse(black.receivedKinds().contains(CLIENT_EXIT));
	}

	@Test
	public void testWatchingTwiceKeepsOneEntry() {
		Room room = startGame();
		black.move(0, 0);
		drain();
		watcher.watch(room.getId());
		assertEquals(List.of(WATCH_GAME_SUCCESS, GAME_STARTING, GAME_MOVE_SUCCESS), watcher.receivedKinds());
		assertEquals(1, room.getWatcherList().size());
	}

	@Test
	public void testPlayerCannotWatchOwnGame() {
		Room room = startGame();
		black.watch(room.getId());
		assertEquals(List.of(), black.receivedKinds());
		assertEquals(1, room.getWatcherList().size());
	}

	@Test
	public void testWatcherCanTakeTheFreeSeat() {
		int roomId = black.createRoom();
		watcher.watch(roomId);
		assertEquals(List.of(WATCH_GAME_SUCCESS), watcher.receivedKinds());
		watcher.join(roomId);
		assertEquals(List.of(ROOM_JOIN_SUCCESS, GAME_STARTING), watcher.receivedKinds());
		assertTrue(ServerContains.getRoom(roomId).getWatcherList().isEmpty());
	}

	@Test
	public void testWatcherOfWaitingRoomSeesTheGameStart() {
		int roomId = black.createRoom();
		watcher.watch(roomId);
		assertEquals("WAITING", watcher.received().getFirst().getWatchGameSuccess().getStatus());
		white.join(roomId);
		assertEquals(List.of(GAME_STARTING), watcher.receivedKinds());
	}

	@Test
	public void testPveRoomsLeaveNothingBehind() {
		ServerContains.CLIENT_SIDE_MAP.clear();
		TestPlayer player = new TestPlayer("solo");
		for (int i = 0; i < 200; i++) {
			player.createPveRoom(1);
			player.exit();
		}
		assertEquals(1, ServerContains.CLIENT_SIDE_MAP.size());
		assertTrue(ServerContains.getRoomMap().isEmpty());
	}

	@Test
	public void testGetRoomsReportsStatus() {
		int finished = finishGame().getId();
		TestPlayer solo = new TestPlayer("solo");
		solo.createPveRoom(1);
		TestPlayer waiting = new TestPlayer("waiting");
		int waitingRoom = waiting.createRoom();

		TestPlayer viewer = new TestPlayer("viewer");
		viewer.send(new GetRoomsRequestRecord());
		Map<Integer, String> statuses = viewer.received().getFirst().getShowRooms().getRoomsList().stream()
				.collect(Collectors.toMap(RoomSummary::getRoomId, RoomSummary::getStatus));
		assertEquals(Map.of(finished, "FINISHED", solo.client.getRoomId(), "PLAYING", waitingRoom, "WAITING"),
				statuses);
	}

	// --- Moves ---

	@Test
	public void testMoveChecks() {
		Room room = startGame();
		watcher.move(0, 0);
		assertEquals(List.of(GAME_MOVE_INVALID), watcher.receivedKinds());
		white.move(-1, 0);
		assertEquals(List.of(GAME_MOVE_NOT_YOUR_TURN), white.receivedKinds());
		black.move(15, 0);
		assertEquals(List.of(GAME_MOVE_OUT_OF_BOUNDS), black.receivedKinds());
		black.move(0, 0);
		white.received();
		white.move(0, 0);
		assertEquals(List.of(GAME_MOVE_OCCUPIED), white.receivedKinds());
		assertEquals(1, room.getMoveHistory().size());
	}

	@Test
	public void testMoveOutsideAnyRoom() {
		black.move(0, 0);
		assertEquals(List.of(ROOM_PLAY_FAIL_NOT_FOUND), black.receivedKinds());
	}

	@Test
	public void testMoveInWaitingRoomIsInvalid() {
		black.createRoom();
		black.move(0, 0);
		assertEquals(List.of(GAME_MOVE_INVALID), black.receivedKinds());
	}

	@Test
	public void testNoMovesAfterTheGameIsOver() {
		finishGame();
		white.move(8, 4);
		assertEquals(List.of(GAME_MOVE_INVALID), white.receivedKinds());
		assertEquals(List.of(), black.receivedKinds());
	}

	// --- Rematch ---

	@Test
	public void testRematchSwapsColoursOnceBothVoted() {
		Room room = finishGame();
		black.ready();
		for (TestPlayer player : List.of(black, white, watcher)) {
			List<Response> responses = player.received();
			assertEquals(1, responses.size());
			assertEquals(black.id(), responses.getFirst().getGameReady().getClientId());
			assertEquals("READY", responses.getFirst().getGameReady().getStatus());
		}

		black.ready();
		watcher.ready();
		assertEquals(List.of(), black.receivedKinds());
		assertEquals(List.of(), white.receivedKinds());

		white.ready();
		for (TestPlayer player : List.of(black, white, watcher)) {
			List<Response> responses = player.received();
			assertEquals(List.of(GAME_READY, GAME_STARTING),
					responses.stream().map(Response::getPayloadCase).toList());
			GameStartingResponse starting = responses.getLast().getGameStarting();
			assertEquals(white.id(), starting.getBlackPlayerId());
			assertEquals(black.id(), starting.getWhitePlayerId());
		}
		assertEquals(0, room.getGameBoard().getMoveCount());
		assertTrue(room.getMoveHistory().isEmpty());

		black.move(7, 7);
		assertEquals(List.of(GAME_MOVE_NOT_YOUR_TURN), black.receivedKinds());
		white.move(7, 7);
		assertEquals(PieceType.BLACK, room.getGameBoard().getPiece(7, 7));
	}

	@Test
	public void testVotesDoNotCarryOverToTheNextGame() {
		Room room = finishGame();
		black.ready();
		white.ready();
		for (int col = 0; col < 4; col++) {
			white.move(7, col);
			black.move(8, col);
		}
		white.move(7, 4);
		drain();
		white.ready();
		assertEquals(List.of(GAME_READY), black.receivedKinds());
		assertEquals("FINISHED", room.getStatus().name());
	}

	@Test
	public void testReadyDuringPlayIsIgnored() {
		startGame();
		black.ready();
		white.ready();
		assertEquals(List.of(), black.receivedKinds());
		assertEquals(List.of(), white.receivedKinds());
	}

	@Test
	public void testPveRematchLetsTheRobotOpen() {
		black.createPveRoom(3);
		Room room = ServerContains.getRoom(black.client.getRoomId());
		int robotId = room.getWhitePlayerId();
		while (!room.getGameBoard().isGameOver()) {
			playAnywhere(room);
		}
		black.received();

		black.ready();
		List<Response> responses = black.received();
		assertEquals(List.of(GAME_READY, GAME_STARTING, GAME_MOVE_SUCCESS),
				responses.stream().map(Response::getPayloadCase).toList());
		assertEquals(robotId, responses.get(1).getGameStarting().getBlackPlayerId());
		assertEquals(black.id(), responses.get(1).getGameStarting().getWhitePlayerId());
		assertEquals(robotId, responses.get(2).getGameMoveSuccess().getPlayerId());
		assertEquals("BLACK", responses.get(2).getGameMoveSuccess().getPiece());
	}

	/** Fills the first free cell from the top, which no level needs long to beat. */
	private void playAnywhere(Room room) {
		for (int cell = 0; cell < 225; cell++) {
			if (room.getGameBoard().isValidMove(cell / 15, cell % 15)) {
				black.move(cell / 15, cell % 15);
				return;
			}
		}
	}

	@Test
	public void testWatchingAFinishedGameReplaysItToTheEnd() {
		Room room = finishGame();
		TestPlayer late = new TestPlayer("late");
		late.watch(room.getId());
		List<Response> responses = late.received();
		assertEquals("FINISHED", responses.getFirst().getWatchGameSuccess().getStatus());
		assertEquals(GAME_STARTING, responses.get(1).getPayloadCase());
		assertEquals(9, responses.stream().map(Response::getPayloadCase).filter(GAME_MOVE_SUCCESS::equals).count());
		assertEquals(12, responses.size());
		assertEquals("BLACK_WIN", responses.getLast().getGameOver().getResult());
		assertEquals("black", responses.getLast().getGameOver().getWinnerNickname());
	}

	// --- Idle rooms ---

	@Test
	public void testSweepClosesOnlyIdleRooms() {
		Room room = startGame();
		now += 9 * MINUTE;
		new RoomClearTask().run();
		assertSame(room, ServerContains.getRoom(room.getId()));

		black.move(0, 0);
		now += 9 * MINUTE;
		new RoomClearTask().run();
		assertSame(room, ServerContains.getRoom(room.getId()));
		drain();

		now += 2 * MINUTE;
		new RoomClearTask().run();
		assertNull(ServerContains.getRoom(room.getId()));
		for (TestPlayer player : List.of(black, white, watcher)) {
			ClientExitResponse exit = onlyExit(player);
			assertEquals(room.getId(), exit.getRoomId());
			assertEquals(0, exit.getExitClientId());
			assertEquals("", exit.getExitClientNickname());
			assertEquals("IDLE_TIMEOUT", exit.getReason());
			assertEquals(0, player.client.getRoomId());
		}
	}

	@Test
	public void testLookupsDoNotKeepAWaitingRoomOpen() {
		int roomId = black.createRoom();
		now += 9 * MINUTE;
		new RoomClearTask().run();
		assertNotNull(ServerContains.getRoom(roomId));

		white.send(new GetRoomsRequestRecord());
		watcher.watch(roomId);
		black.join(roomId);
		now += MINUTE;
		new RoomClearTask().run();
		assertNull(ServerContains.getRoom(roomId));
	}

	@Test
	public void testSweepLeavesTheNewRoomOfAMovedClientAlone() {
		int oldId = black.createRoom();
		Room old = ServerContains.getRoom(oldId);
		now += 11 * MINUTE;
		int liveId = black.createRoom();
		// Put the expired room back with its former player still listed
		old.getClientSideMap().put(black.id(), black.client);
		old.getClientSideList().add(black.client);
		ServerContains.addRoom(old);

		new RoomClearTask().run();
		assertNull(ServerContains.getRoom(oldId));
		assertNotNull(ServerContains.getRoom(liveId));
		assertEquals(liveId, black.client.getRoomId());
	}

	// --- Nicknames ---

	@Test
	public void testNicknameRules() {
		assertNicknameRejected("", 1);
		assertNicknameRejected("   ", 1);
		assertNicknameRejected("a\nb", 3);
		assertNicknameRejected("12345678901", 11);
		assertEquals("black", black.client.getNickname());

		black.send(new SetNicknameRequestRecord(" <b>x</b> "));
		assertEquals(List.of(PayloadCase.SHOW_OPTIONS), black.receivedKinds());
		assertEquals("<b>x</b>", black.client.getNickname());
	}

	private void assertNicknameRejected(String nickname, int invalidLength) {
		black.send(new SetNicknameRequestRecord(nickname));
		List<Response> responses = black.received();
		assertEquals(1, responses.size());
		assertEquals(NICKNAME_SET, responses.getFirst().getPayloadCase());
		assertEquals(invalidLength, responses.getFirst().getNicknameSet().getInvalidLength());
	}
}
