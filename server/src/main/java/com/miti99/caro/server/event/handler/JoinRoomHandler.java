package com.miti99.caro.server.event.handler;

import com.miti99.caro.common.channel.ChannelUtils;
import com.miti99.caro.common.entity.ClientSide;
import com.miti99.caro.common.entity.Room;
import com.miti99.caro.protocol.Response;
import com.miti99.caro.protocol.RoomJoinFailFullResponse;
import com.miti99.caro.protocol.RoomJoinFailNotFoundResponse;
import com.miti99.caro.protocol.RoomJoinSuccessResponse;
import com.miti99.caro.server.ServerContains;
import com.miti99.caro.server.event.request.JoinRoomRequestRecord;
import com.miti99.caro.server.room.ExitReason;
import com.miti99.caro.server.room.GameFlow;
import com.miti99.caro.server.room.RoomMembership;
import com.miti99.caro.server.room.RoomMessages;

public final class JoinRoomHandler {

    private JoinRoomHandler() {
    }

    public static void handle(ClientSide clientSide, JoinRoomRequestRecord req) {
        int roomId = req.roomId();
        Room room = ServerContains.getRoom(roomId);

        if (room == null) {
            ChannelUtils.push(clientSide.getChannel(), Response.newBuilder()
                    .setRoomJoinFailNotFound(RoomJoinFailNotFoundResponse.newBuilder().setRoomId(roomId))
                    .build());
            return;
        }

        // Gomoku is 2-player, and nobody plays against themselves
        if (room.getClientSideList().size() >= 2 || room.isSeated(clientSide)) {
            ChannelUtils.push(clientSide.getChannel(), Response.newBuilder()
                    .setRoomJoinFailFull(RoomJoinFailFullResponse.newBuilder()
                            .setRoomId(room.getId())
                            .setRoomOwner(room.getRoomOwner()))
                    .build());
            return;
        }

        RoomMembership.leaveCurrentRoom(clientSide, ExitReason.LEFT);
        ClientSide owner = room.getClientSideList().getFirst();
        RoomMembership.seat(room, clientSide);

        Response joinSuccess = Response.newBuilder()
                .setRoomJoinSuccess(RoomJoinSuccessResponse.newBuilder()
                        .setClientId(clientSide.getId())
                        .setClientNickname(RoomMessages.nicknameOf(clientSide))
                        .setRoomId(room.getId())
                        .setRoomOwner(room.getRoomOwner())
                        .setRoomClientCount(room.getClientSideList().size()))
                .build();
        for (ClientSide client : room.getClientSideList()) {
            ChannelUtils.push(client.getChannel(), joinSuccess);
        }

        GameFlow.start(room, owner.getId(), clientSide.getId());
    }
}
