package com.miti99.caro.server.event.handler;

import com.miti99.caro.common.entity.ClientSide;
import com.miti99.caro.common.entity.Room;
import com.miti99.caro.server.event.request.ClientExitRequestRecord;
import com.miti99.caro.server.event.request.WatchGameExitRequestRecord;
import com.miti99.caro.server.room.RoomMembership;

public final class WatchGameExitHandler {

    private WatchGameExitHandler() {
    }

    /** Same as {@code client_exit}, except that it never takes a seated player out of a game. */
    public static void handle(ClientSide clientSide, WatchGameExitRequestRecord req) {
        Room room = RoomMembership.roomOf(clientSide);
        if (room != null && room.isSeated(clientSide)) {
            return;
        }
        ClientExitHandler.handle(clientSide, new ClientExitRequestRecord());
    }
}
