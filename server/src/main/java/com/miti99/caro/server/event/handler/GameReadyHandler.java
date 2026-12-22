package com.miti99.caro.server.event.handler;

import com.miti99.caro.common.entity.ClientSide;
import com.miti99.caro.common.entity.Room;
import com.miti99.caro.common.enums.RoomStatus;
import com.miti99.caro.protocol.GameReadyResponse;
import com.miti99.caro.protocol.Response;
import com.miti99.caro.server.event.request.GameReadyRequestRecord;
import com.miti99.caro.server.room.GameFlow;
import com.miti99.caro.server.room.RoomMembership;
import com.miti99.caro.server.room.RoomMessages;

/**
 * A seated player's vote for a rematch after the game has ended.
 */
public final class GameReadyHandler {

    private GameReadyHandler() {
    }

    public static void handle(ClientSide clientSide, GameReadyRequestRecord req) {
        Room room = RoomMembership.roomOf(clientSide);
        if (room == null || !room.isSeated(clientSide) || room.getStatus() != RoomStatus.FINISHED) {
            return;
        }
        if (!room.getRematchVotes().add(clientSide.getId())) {
            return;
        }
        RoomMembership.touch(room);

        RoomMessages.broadcast(room, Response.newBuilder()
                .setGameReady(GameReadyResponse.newBuilder()
                        .setClientNickname(RoomMessages.nicknameOf(clientSide))
                        .setStatus("READY")
                        .setClientId(clientSide.getId()))
                .build());

        if (everyHumanVoted(room)) {
            GameFlow.rematch(room);
        }
    }

    private static boolean everyHumanVoted(Room room) {
        for (ClientSide client : room.getClientSideList()) {
            if (client.getChannel() != null && !room.getRematchVotes().contains(client.getId())) {
                return false;
            }
        }
        return true;
    }
}
