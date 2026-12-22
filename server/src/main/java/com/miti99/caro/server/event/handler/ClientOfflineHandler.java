package com.miti99.caro.server.event.handler;

import com.miti99.caro.common.entity.ClientSide;
import com.miti99.caro.server.ServerContains;
import com.miti99.caro.server.room.ExitReason;
import com.miti99.caro.server.room.RoomMembership;

/**
 * Runs once on the game thread after a client's connection has closed, whatever
 * closed it. There is no wire-level request for this event, so it does not go
 * through the {@code RequestDispatcher}. A seated player's room closes for
 * everyone else in it; a watcher disappears silently.
 */
public final class ClientOfflineHandler {

    private ClientOfflineHandler() {
    }

    public static void handle(ClientSide clientSide) {
        ServerContains.CLIENT_SIDE_MAP.remove(clientSide.getId());
        RoomMembership.leaveCurrentRoom(clientSide, ExitReason.DISCONNECTED);
    }
}
