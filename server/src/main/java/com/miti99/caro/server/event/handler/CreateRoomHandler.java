package com.miti99.caro.server.event.handler;

import com.miti99.caro.common.channel.ChannelUtils;
import com.miti99.caro.common.entity.ClientSide;
import com.miti99.caro.common.entity.Room;
import com.miti99.caro.common.enums.RoomType;
import com.miti99.caro.protocol.Response;
import com.miti99.caro.protocol.RoomCreateSuccessResponse;
import com.miti99.caro.server.ServerContains;
import com.miti99.caro.server.event.request.CreateRoomRequestRecord;
import com.miti99.caro.server.room.ExitReason;
import com.miti99.caro.server.room.RoomMembership;
import com.miti99.caro.server.room.RoomMessages;

public final class CreateRoomHandler {

    private CreateRoomHandler() {
    }

    public static void handle(ClientSide clientSide, CreateRoomRequestRecord req) {
        RoomMembership.leaveCurrentRoom(clientSide, ExitReason.LEFT);

        Room room = new Room(ServerContains.getServerId());
        room.setType(RoomType.PVP);
        room.setRoomOwner(RoomMessages.nicknameOf(clientSide));
        RoomMembership.seat(room, clientSide);
        ServerContains.addRoom(room);

        ChannelUtils.push(clientSide.getChannel(), Response.newBuilder()
                .setRoomCreateSuccess(RoomCreateSuccessResponse.newBuilder()
                        .setId(room.getId())
                        .setRoomOwner(room.getRoomOwner())
                        .setRoomType(room.getType().name()))
                .build());
    }
}
