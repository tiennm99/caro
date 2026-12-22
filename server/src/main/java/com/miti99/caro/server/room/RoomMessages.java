package com.miti99.caro.server.room;

import com.miti99.caro.common.channel.ChannelUtils;
import com.miti99.caro.common.entity.Board;
import com.miti99.caro.common.entity.ClientSide;
import com.miti99.caro.common.entity.GameMove;
import com.miti99.caro.common.entity.Room;
import com.miti99.caro.common.enums.GameResult;
import com.miti99.caro.protocol.ClientExitResponse;
import com.miti99.caro.protocol.GameMoveSuccessResponse;
import com.miti99.caro.protocol.GameOverResponse;
import com.miti99.caro.protocol.GameStartingResponse;
import com.miti99.caro.protocol.Response;

/**
 * Builds the messages that describe a room and sends them to everyone in it.
 */
public final class RoomMessages {

    private RoomMessages() {
    }

    /** Sends to the seated humans and the watchers. */
    public static void broadcast(Room room, Response response) {
        for (ClientSide client : room.getClientSideList()) {
            ChannelUtils.push(client.getChannel(), response);
        }
        for (ClientSide watcher : room.getWatcherList()) {
            ChannelUtils.push(watcher.getChannel(), response);
        }
    }

    public static Response gameStarting(Room room) {
        return Response.newBuilder()
                .setGameStarting(GameStartingResponse.newBuilder()
                        .setRoomId(room.getId())
                        .setBlackPlayerId(room.getBlackPlayerId())
                        .setBlackPlayerNickname(playerNickname(room, room.getBlackPlayerId()))
                        .setWhitePlayerId(room.getWhitePlayerId())
                        .setWhitePlayerNickname(playerNickname(room, room.getWhitePlayerId()))
                        .setBoardSize(Board.BOARD_SIZE))
                .build();
    }

    public static Response moveSuccess(Room room, GameMove move) {
        return Response.newBuilder()
                .setGameMoveSuccess(GameMoveSuccessResponse.newBuilder()
                        .setRow(move.getRow())
                        .setCol(move.getCol())
                        .setPiece(move.getPiece().name())
                        .setPlayerNickname(playerNickname(room, move.getPlayerId()))
                        .setPlayerId(move.getPlayerId()))
                .build();
    }

    public static Response gameOver(Room room) {
        GameResult result = room.getGameBoard().getResult();
        String winnerNickname = switch (result) {
            case BLACK_WIN -> playerNickname(room, room.getBlackPlayerId());
            case WHITE_WIN -> playerNickname(room, room.getWhitePlayerId());
            case DRAW, IN_PROGRESS -> "";
        };
        return Response.newBuilder()
                .setGameOver(GameOverResponse.newBuilder()
                        .setResult(result.name())
                        .setWinnerNickname(winnerNickname))
                .build();
    }

    /**
     * @param exiting the client that left, or null when the server closed the room
     */
    public static Response clientExit(int roomId, ClientSide exiting, ExitReason reason) {
        ClientExitResponse.Builder exit = ClientExitResponse.newBuilder()
                .setRoomId(roomId)
                .setReason(reason.name());
        if (exiting != null) {
            exit.setExitClientId(exiting.getId()).setExitClientNickname(nicknameOf(exiting));
        }
        return Response.newBuilder().setClientExit(exit).build();
    }

    public static String nicknameOf(ClientSide client) {
        return client == null || client.getNickname() == null ? "" : client.getNickname();
    }

    private static String playerNickname(Room room, int playerId) {
        return nicknameOf(room.getClientSideMap().get(playerId));
    }
}
