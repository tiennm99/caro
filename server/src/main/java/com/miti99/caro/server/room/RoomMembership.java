package com.miti99.caro.server.room;

import com.miti99.caro.common.channel.ChannelUtils;
import com.miti99.caro.common.entity.ClientSide;
import com.miti99.caro.common.entity.Room;
import com.miti99.caro.server.ServerContains;

/**
 * The only place that changes who is in a room. A client is in at most one room,
 * either seated or watching.
 */
public final class RoomMembership {

    private RoomMembership() {
    }

    /** The room the client is seated in or watching, or null. */
    public static Room roomOf(ClientSide client) {
        return ServerContains.getRoom(client.getRoomId());
    }

    /** Seats a client that is in no room. */
    public static void seat(Room room, ClientSide client) {
        room.getClientSideMap().put(client.getId(), client);
        room.getClientSideList().add(client);
        client.setRoomId(room.getId());
        touch(room);
    }

    /** Adds a client that is in no room as a watcher. */
    public static void watch(Room room, ClientSide client) {
        room.getWatcherList().add(client);
        client.setRoomId(room.getId());
    }

    /** A seated player leaves, which closes the room for everyone, the player included. */
    public static void leaveAsPlayer(Room room, ClientSide player, ExitReason reason) {
        closeRoom(room, player, reason);
    }

    /** A watcher leaves. Nobody else is told, because the game goes on. */
    public static void leaveAsWatcher(Room room, ClientSide watcher) {
        room.getWatcherList().remove(watcher);
        clearRoom(room, watcher);
    }

    /**
     * Takes the client out of its room, if it is in one, without telling the client
     * itself: it is either gone or already on its way into another room.
     */
    public static void leaveCurrentRoom(ClientSide client, ExitReason reason) {
        Room room = roomOf(client);
        if (room == null) {
            return;
        }
        if (!room.isSeated(client)) {
            leaveAsWatcher(room, client);
            return;
        }
        room.getClientSideMap().remove(client.getId());
        room.getClientSideList().remove(client);
        clearRoom(room, client);
        closeRoom(room, client, reason);
    }

    /**
     * Removes the room and tells everyone still in it.
     *
     * @param exiting the client that caused it, or null when the server closes the room
     */
    public static void closeRoom(Room room, ClientSide exiting, ExitReason reason) {
        ServerContains.removeRoom(room.getId());
        room.cancelRobotSearch();
        for (ClientSide client : room.getClientSideList()) {
            clearRoom(room, client);
        }
        for (ClientSide watcher : room.getWatcherList()) {
            clearRoom(room, watcher);
        }
        RoomMessages.broadcast(room, RoomMessages.clientExit(room.getId(), exiting, reason));
    }

    /** Answers a client that asked to leave while it was in no room. */
    public static void answerNotInRoom(ClientSide client) {
        ChannelUtils.push(client.getChannel(), RoomMessages.clientExit(0, client, ExitReason.LEFT));
    }

    /** Restarts the room's idle clock. */
    public static void touch(Room room) {
        room.setLastActivityTime(ServerContains.now());
    }

    /** A client that has moved on to another room keeps its new membership. */
    private static void clearRoom(Room room, ClientSide client) {
        if (client.getRoomId() == room.getId()) {
            client.setRoomId(0);
        }
    }
}
