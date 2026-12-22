package com.miti99.caro.server.event.handler;

import com.miti99.caro.common.channel.ChannelUtils;
import com.miti99.caro.common.entity.ClientSide;
import com.miti99.caro.common.entity.Room;
import com.miti99.caro.common.enums.RoomType;
import com.miti99.caro.protocol.PveDifficultyNotSupportResponse;
import com.miti99.caro.protocol.Response;
import com.miti99.caro.server.ServerContains;
import com.miti99.caro.server.event.request.CreatePveRoomRequestRecord;
import com.miti99.caro.server.room.ExitReason;
import com.miti99.caro.server.room.GameFlow;
import com.miti99.caro.server.room.RoomMembership;
import com.miti99.caro.server.room.RoomMessages;

public final class CreatePveRoomHandler {

    private CreatePveRoomHandler() {
    }

    public static void handle(ClientSide clientSide, CreatePveRoomRequestRecord req) {
        int difficulty = req.difficulty();
        if (difficulty < 1 || difficulty > 3) {
            ChannelUtils.push(clientSide.getChannel(), Response.newBuilder()
                    .setPveDifficultyNotSupport(PveDifficultyNotSupportResponse.getDefaultInstance())
                    .build());
            return;
        }
        RoomMembership.leaveCurrentRoom(clientSide, ExitReason.LEFT);

        Room room = new Room(ServerContains.getServerId());
        room.setType(RoomType.PVE);
        room.setRoomOwner(RoomMessages.nicknameOf(clientSide));
        room.setDifficultyCoefficient(difficulty);
        RoomMembership.seat(room, clientSide);

        // A robot is a seat without a channel; it is no connected client, so it stays out of the registry
        ClientSide robot = new ClientSide(-ServerContains.getClientId(), null);
        robot.setNickname("AI_" + getDifficultyName(difficulty));
        RoomMembership.seat(room, robot);

        ServerContains.addRoom(room);
        GameFlow.start(room, clientSide.getId(), robot.getId());
    }

    private static String getDifficultyName(int difficulty) {
        return switch (difficulty) {
            case 2 -> "Medium";
            case 3 -> "Hard";
            default -> "Easy";
        };
    }
}
