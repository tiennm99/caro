package com.miti99.caro.server.tests;

import static com.miti99.caro.protocol.Response.PayloadCase.*;
import static org.junit.jupiter.api.Assertions.*;

import java.lang.management.ManagementFactory;
import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.miti99.caro.protocol.ClientExitRequest;
import com.miti99.caro.protocol.ClientExitResponse;
import com.miti99.caro.protocol.CreatePveRoomRequest;
import com.miti99.caro.protocol.CreateRoomRequest;
import com.miti99.caro.protocol.GameMoveRequest;
import com.miti99.caro.protocol.GameStartingResponse;
import com.miti99.caro.protocol.GetRoomsRequest;
import com.miti99.caro.protocol.JoinRoomRequest;
import com.miti99.caro.protocol.Request;
import com.miti99.caro.protocol.Response;
import com.miti99.caro.protocol.WatchGameRequest;
import com.miti99.caro.server.GameThread;
import com.miti99.caro.server.ServerContains;
import com.miti99.caro.server.proxy.WebsocketChannelInitializer;
import com.miti99.caro.server.proxy.WebsocketProxy;

import io.netty.channel.Channel;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.nio.NioEventLoopGroup;

/**
 * Drives a real server over real sockets.
 */
public class WebsocketServerTest {

	private EventLoopGroup clientGroup;
	private Channel server;

	@BeforeEach
	public void setUp() throws InterruptedException {
		ServerContains.reset();
		clientGroup = new NioEventLoopGroup(4);
		server = new WebsocketProxy().bind(0);
	}

	@AfterEach
	public void tearDown() throws InterruptedException {
		clientGroup.shutdownGracefully(0, 1, TimeUnit.SECONDS).await(5, TimeUnit.SECONDS);
		server.close().sync();
		runOnGameThread();
		ServerContains.reset();
	}

	private TestSocket connect() throws InterruptedException {
		return connectTo(server);
	}

	private TestSocket connectTo(Channel target) throws InterruptedException {
		return new TestSocket(clientGroup, ((InetSocketAddress) target.localAddress()).getPort()).awaitGreeting();
	}

	/** Waits until the game thread has worked through everything it was given so far. */
	private static void runOnGameThread() throws InterruptedException {
		CountDownLatch done = new CountDownLatch(1);
		GameThread.execute(done::countDown);
		assertTrue(done.await(5, TimeUnit.SECONDS));
	}

	private static Request.Builder createRoom() {
		return Request.newBuilder().setCreateRoom(CreateRoomRequest.getDefaultInstance());
	}

	private static Request.Builder join(int roomId) {
		return Request.newBuilder().setJoinRoom(JoinRoomRequest.newBuilder().setRoomId(roomId));
	}

	private static Request.Builder move(int row, int col) {
		return Request.newBuilder().setGameMove(GameMoveRequest.newBuilder().setRow(row).setCol(col));
	}

	private static Request.Builder createPveRoom(int difficulty) {
		return Request.newBuilder().setCreatePveRoom(CreatePveRoomRequest.newBuilder().setDifficulty(difficulty));
	}

	private static Request.Builder getRooms() {
		return Request.newBuilder().setGetRooms(GetRoomsRequest.getDefaultInstance());
	}

	private static int createRoomWith(TestSocket owner) throws InterruptedException {
		owner.send(createRoom());
		return owner.await(ROOM_CREATE_SUCCESS).getRoomCreateSuccess().getId();
	}

	private static int startGame(TestSocket black, TestSocket white) throws InterruptedException {
		int roomId = createRoomWith(black);
		white.send(join(roomId));
		for (TestSocket player : List.of(black, white)) {
			player.await(ROOM_JOIN_SUCCESS);
			player.await(GAME_STARTING);
		}
		return roomId;
	}

	@Test
	public void testGreetsAtOnce() throws InterruptedException {
		connect();
		long start = System.nanoTime();
		TestSocket socket = connect();
		long millis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
		assertTrue(socket.clientId > 0);
		assertTrue(millis < 1000, "greeting took " + millis + " ms");
	}

	@Test
	public void testConnectionsDoNotCostThreads() throws InterruptedException {
		// Enough connections to start every event loop of the server first
		for (int i = 0; i < 2 * Runtime.getRuntime().availableProcessors() + 4; i++) {
			connect();
		}
		int before = ManagementFactory.getThreadMXBean().getThreadCount();
		for (int i = 0; i < 200; i++) {
			connect();
		}
		int added = ManagementFactory.getThreadMXBean().getThreadCount() - before;
		assertTrue(added <= 5, "200 connections added " + added + " threads");
	}

	@Test
	public void testConcurrentJoinsSeatOnePlayer() throws InterruptedException {
		TestSocket owner = connect();
		int roomId = createRoomWith(owner);
		List<TestSocket> rivals = new ArrayList<>();
		for (int i = 0; i < 20; i++) {
			rivals.add(connect());
		}
		CountDownLatch go = new CountDownLatch(1);
		List<Thread> senders = new ArrayList<>();
		for (TestSocket rival : rivals) {
			senders.add(Thread.ofVirtual().start(() -> {
				try {
					go.await();
				} catch (InterruptedException e) {
					throw new IllegalStateException(e);
				}
				rival.send(join(roomId));
			}));
		}
		go.countDown();
		for (Thread sender : senders) {
			sender.join();
		}

		int joined = 0;
		int full = 0;
		for (TestSocket rival : rivals) {
			Response answer = rival.next();
			if (answer.getPayloadCase() == ROOM_JOIN_SUCCESS) {
				joined++;
			} else if (answer.getPayloadCase() == ROOM_JOIN_FAIL_FULL) {
				full++;
			}
		}
		assertEquals(1, joined);
		assertEquals(19, full);
		assertEquals(2, ServerContains.getRoom(roomId).getClientSideList().size());
	}

	@Test
	public void testClosedPlayerConnectionEndsTheGame() throws InterruptedException {
		TestSocket black = connect();
		TestSocket white = connect();
		int roomId = startGame(black, white);
		white.drop();

		ClientExitResponse exit = black.await(CLIENT_EXIT).getClientExit();
		assertEquals("DISCONNECTED", exit.getReason());
		assertEquals(white.clientId, exit.getExitClientId());
		assertEquals(roomId, exit.getRoomId());
		black.send(getRooms());
		assertEquals(0, black.await(SHOW_ROOMS).getShowRooms().getRoomsCount());
		assertFalse(ServerContains.CLIENT_SIDE_MAP.containsKey(white.clientId));
		assertTrue(ServerContains.CLIENT_SIDE_MAP.containsKey(black.clientId));
	}

	@Test
	public void testClosedWatcherConnectionIsSilent() throws InterruptedException {
		TestSocket black = connect();
		TestSocket white = connect();
		TestSocket watcher = connect();
		int roomId = startGame(black, white);
		watcher.send(Request.newBuilder().setWatchGame(WatchGameRequest.newBuilder().setRoomId(roomId)));
		watcher.await(WATCH_GAME_SUCCESS);
		watcher.await(GAME_STARTING);

		watcher.drop();
		awaitUnregistered(watcher);
		black.send(move(0, 0));
		black.await(GAME_MOVE_SUCCESS);
		white.await(GAME_MOVE_SUCCESS);
	}

	@Test
	public void testClosedOwnerConnectionRemovesTheWaitingRoom() throws InterruptedException {
		TestSocket owner = connect();
		createRoomWith(owner);
		owner.drop();
		awaitUnregistered(owner);
		runOnGameThread();
		assertTrue(ServerContains.getRoomMap().isEmpty());
	}

	private static void awaitUnregistered(TestSocket socket) throws InterruptedException {
		long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
		while (ServerContains.CLIENT_SIDE_MAP.containsKey(socket.clientId)) {
			assertTrue(System.nanoTime() < deadline, "client is still registered");
			Thread.sleep(10);
		}
	}

	@Test
	public void testQuietConnectionIsPinged() throws InterruptedException {
		assertEquals(30_000, WebsocketChannelInitializer.WRITER_IDLE_MILLIS);
		Channel impatient = new WebsocketProxy(new WebsocketChannelInitializer(60_000, 200)).bind(0);
		try {
			TestSocket socket = connectTo(impatient);
			assertTrue(socket.pinged.await(5, TimeUnit.SECONDS));
		} finally {
			impatient.close().sync();
		}
	}

	@Test
	public void testSilentClientIsDisconnected() throws InterruptedException {
		assertEquals(150_000, WebsocketChannelInitializer.READER_IDLE_MILLIS);
		Channel impatient = new WebsocketProxy(new WebsocketChannelInitializer(300, 60_000)).bind(0);
		try {
			TestSocket socket = connectTo(impatient);
			assertTrue(socket.closesWithin(5));
			awaitUnregistered(socket);
		} finally {
			impatient.close().sync();
		}
	}

	@Test
	public void testOversizedFrameClosesTheConnection() throws InterruptedException {
		TestSocket socket = connect();
		socket.sendBytes(new byte[2048]);
		assertTrue(socket.closesWithin(5));
		awaitUnregistered(socket);
	}

	@Test
	public void testUnreadableFramesAreIgnored() throws InterruptedException {
		TestSocket black = connect();
		TestSocket white = connect();
		startGame(black, white);
		black.send(move(7, 7));
		black.await(GAME_MOVE_SUCCESS);

		black.sendBytes(new byte[0]);
		black.sendBytes(new byte[]{(byte) 0xff, (byte) 0xff});
		// Field 8 as an empty message: the game_starting request of old clients
		black.sendBytes(new byte[]{8 << 3 | 2, 0});
		black.send(getRooms());
		assertEquals("PLAYING", black.await(SHOW_ROOMS).getShowRooms().getRooms(0).getStatus());
		assertEquals(1, ServerContains.getRoomMap().values().iterator().next().getMoveHistory().size());
	}

	@Test
	public void testRobotAnswersAfterAPause() throws InterruptedException {
		TestSocket player = connect();
		player.send(createPveRoom(3));
		GameStartingResponse starting = player.await(GAME_STARTING).getGameStarting();
		assertEquals(player.clientId, starting.getBlackPlayerId());

		long start = System.nanoTime();
		player.send(move(7, 7));
		assertEquals(player.clientId, player.await(GAME_MOVE_SUCCESS).getGameMoveSuccess().getPlayerId());
		assertEquals(starting.getWhitePlayerId(),
				player.await(GAME_MOVE_SUCCESS).getGameMoveSuccess().getPlayerId());
		long millis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
		assertTrue(millis >= 400, "robot answered after " + millis + " ms");
	}

	@Test
	public void testLeavingWhileTheRobotThinksCancelsItsMove() throws InterruptedException {
		TestSocket player = connect();
		player.send(createPveRoom(2));
		player.await(GAME_STARTING);
		player.send(move(7, 7));
		player.send(Request.newBuilder().setClientExit(ClientExitRequest.getDefaultInstance()));
		player.await(GAME_MOVE_SUCCESS);
		player.await(CLIENT_EXIT);
		assertNull(player.responses.poll(1, TimeUnit.SECONDS));

		player.send(getRooms());
		assertEquals(0, player.await(SHOW_ROOMS).getShowRooms().getRoomsCount());
	}

	@Test
	public void testAbandonedRobotGamesDoNotDelayOthers() throws InterruptedException {
		TestSocket player = connect();
		player.send(createPveRoom(1));
		player.await(GAME_STARTING);

		TestSocket quitter = connect();
		for (int i = 0; i < 3000; i++) {
			// Creating a room leaves the one before it
			quitter.send(createPveRoom(3));
			quitter.send(move(7, 7));
		}
		quitter.send(getRooms());
		while (quitter.next().getPayloadCase() != SHOW_ROOMS) {
			// Wait until the server has handled every request
		}

		long start = System.nanoTime();
		player.send(move(7, 7));
		player.await(GAME_MOVE_SUCCESS);
		player.await(GAME_MOVE_SUCCESS);
		long millis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
		assertTrue(millis < 3000, "robot answered after " + millis + " ms");
	}
}
