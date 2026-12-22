package com.miti99.caro.server.tests;

import java.util.ArrayList;
import java.util.List;

import com.google.protobuf.InvalidProtocolBufferException;
import com.miti99.caro.common.entity.ClientSide;
import com.miti99.caro.protocol.Response;
import com.miti99.caro.protocol.Response.PayloadCase;
import com.miti99.caro.server.ServerContains;
import com.miti99.caro.server.event.RequestDispatcher;
import com.miti99.caro.server.event.request.ClientExitRequestRecord;
import com.miti99.caro.server.event.request.ClientRequest;
import com.miti99.caro.server.event.request.CreatePveRoomRequestRecord;
import com.miti99.caro.server.event.request.CreateRoomRequestRecord;
import com.miti99.caro.server.event.request.GameMoveRequestRecord;
import com.miti99.caro.server.event.request.GameReadyRequestRecord;
import com.miti99.caro.server.event.request.JoinRoomRequestRecord;
import com.miti99.caro.server.event.request.WatchGameRequestRecord;

import io.netty.buffer.ByteBufUtil;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.handler.codec.http.websocketx.BinaryWebSocketFrame;

/**
 * A registered client on an in-memory channel, for calling handlers in the test's own thread.
 */
final class TestPlayer {

	final ClientSide client;
	private final EmbeddedChannel channel = new EmbeddedChannel();

	TestPlayer(String nickname) {
		client = new ClientSide(ServerContains.getClientId(), channel);
		client.setNickname(nickname);
		ServerContains.CLIENT_SIDE_MAP.put(client.getId(), client);
	}

	int id() {
		return client.getId();
	}

	void send(ClientRequest request) {
		RequestDispatcher.dispatch(client, request);
	}

	/** Creates a waiting room, discards the answer and returns the room id. */
	int createRoom() {
		send(new CreateRoomRequestRecord());
		return received().getLast().getRoomCreateSuccess().getId();
	}

	void createPveRoom(int difficulty) {
		send(new CreatePveRoomRequestRecord(difficulty));
	}

	void join(int roomId) {
		send(new JoinRoomRequestRecord(roomId));
	}

	void watch(int roomId) {
		send(new WatchGameRequestRecord(roomId));
	}

	void move(int row, int col) {
		send(new GameMoveRequestRecord(row, col));
	}

	void ready() {
		send(new GameReadyRequestRecord());
	}

	void exit() {
		send(new ClientExitRequestRecord());
	}

	/** Everything sent to this client since the last call. */
	List<Response> received() {
		List<Response> responses = new ArrayList<>();
		BinaryWebSocketFrame frame;
		while ((frame = channel.readOutbound()) != null) {
			try {
				responses.add(Response.parseFrom(ByteBufUtil.getBytes(frame.content())));
			} catch (InvalidProtocolBufferException e) {
				throw new AssertionError(e);
			} finally {
				frame.release();
			}
		}
		return responses;
	}

	/** The kinds of message sent to this client since the last call. */
	List<PayloadCase> receivedKinds() {
		return received().stream().map(Response::getPayloadCase).toList();
	}
}
