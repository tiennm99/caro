package com.miti99.caro.server.event.handler;

import com.miti99.caro.common.channel.ChannelUtils;
import com.miti99.caro.common.entity.ClientSide;
import com.miti99.caro.common.entity.Room;
import com.miti99.caro.server.event.request.ClientExitRequestRecord;
import com.miti99.caro.server.room.ExitReason;
import com.miti99.caro.server.room.RoomMembership;
import com.miti99.caro.server.room.RoomMessages;

public final class ClientExitHandler {

    private ClientExitHandler() {
    }

    public static void handle(ClientSide clientSide, ClientExitRequestRecord req) {
        Room room = RoomMembership.roomOf(clientSide);
        if (room == null) {
            RoomMembership.answerNotInRoom(clientSide);
        } else if (room.isSeated(clientSide)) {
            RoomMembership.leaveAsPlayer(room, clientSide, ExitReason.LEFT);
        } else {
            RoomMembership.leaveAsWatcher(room, clientSide);
            ChannelUtils.push(clientSide.getChannel(),
                    RoomMessages.clientExit(room.getId(), clientSide, ExitReason.LEFT));
        }
    }
}
