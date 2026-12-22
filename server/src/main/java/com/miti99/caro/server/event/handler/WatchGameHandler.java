package com.miti99.caro.server.event.handler;

import com.miti99.caro.common.channel.ChannelUtils;
import com.miti99.caro.common.entity.ClientSide;
import com.miti99.caro.common.entity.GameMove;
import com.miti99.caro.common.entity.Room;
import com.miti99.caro.common.enums.RoomStatus;
import com.miti99.caro.protocol.Response;
import com.miti99.caro.protocol.RoomJoinFailNotFoundResponse;
import com.miti99.caro.protocol.WatchGameSuccessResponse;
import com.miti99.caro.server.ServerContains;
import com.miti99.caro.server.event.request.WatchGameRequestRecord;
import com.miti99.caro.server.room.ExitReason;
import com.miti99.caro.server.room.RoomMembership;
import com.miti99.caro.server.room.RoomMessages;

import io.netty.channel.Channel;

public final class WatchGameHandler {

    private WatchGameHandler() {
    }

    public static void handle(ClientSide clientSide, WatchGameRequestRecord req) {
        int roomId = req.roomId();
        Room room = ServerContains.getRoom(roomId);

        if (room == null) {
            ChannelUtils.push(clientSide.getChannel(), Response.newBuilder()
                    .setRoomJoinFailNotFound(RoomJoinFailNotFoundResponse.newBuilder().setRoomId(roomId))
                    .build());
            return;
        }
        if (room.isSeated(clientSide)) {
            return;
        }

        if (RoomMembership.roomOf(clientSide) != room) {
            RoomMembership.leaveCurrentRoom(clientSide, ExitReason.LEFT);
            RoomMembership.watch(room, clientSide);
        }
        bootstrapWatcher(clientSide.getChannel(), room);
    }

    /** Sends the players and every move so far, so the watcher's board matches the room. */
    private static void bootstrapWatcher(Channel watcherChannel, Room room) {
        ChannelUtils.push(watcherChannel, Response.newBuilder()
                .setWatchGameSuccess(WatchGameSuccessResponse.newBuilder()
                        .setOwner(room.getRoomOwner())
                        .setStatus(room.getStatus().name()))
                .build());
        if (room.getStatus() == RoomStatus.WAITING) {
            return;
        }

        ChannelUtils.push(watcherChannel, RoomMessages.gameStarting(room));
        for (GameMove move : room.getMoveHistory()) {
            ChannelUtils.push(watcherChannel, RoomMessages.moveSuccess(room, move));
        }
        if (room.getStatus() == RoomStatus.FINISHED) {
            ChannelUtils.push(watcherChannel, RoomMessages.gameOver(room));
        }
    }
}
