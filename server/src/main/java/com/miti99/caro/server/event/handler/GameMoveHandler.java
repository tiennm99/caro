package com.miti99.caro.server.event.handler;

import com.miti99.caro.common.channel.ChannelUtils;
import com.miti99.caro.common.entity.Board;
import com.miti99.caro.common.entity.ClientSide;
import com.miti99.caro.common.entity.Room;
import com.miti99.caro.common.enums.PieceType;
import com.miti99.caro.common.enums.RoomStatus;
import com.miti99.caro.protocol.GameMoveInvalidResponse;
import com.miti99.caro.protocol.GameMoveNotYourTurnResponse;
import com.miti99.caro.protocol.GameMoveOccupiedResponse;
import com.miti99.caro.protocol.GameMoveOutOfBoundsResponse;
import com.miti99.caro.protocol.Response;
import com.miti99.caro.protocol.RoomPlayFailNotFoundResponse;
import com.miti99.caro.server.event.request.GameMoveRequestRecord;
import com.miti99.caro.server.room.GameFlow;
import com.miti99.caro.server.room.RoomMembership;

public final class GameMoveHandler {

    private GameMoveHandler() {
    }

    public static void handle(ClientSide clientSide, GameMoveRequestRecord req) {
        Room room = RoomMembership.roomOf(clientSide);
        if (room == null) {
            ChannelUtils.push(clientSide.getChannel(), Response.newBuilder()
                    .setRoomPlayFailNotFound(RoomPlayFailNotFoundResponse.getDefaultInstance())
                    .build());
            return;
        }

        if (!room.isSeated(clientSide) || room.getStatus() != RoomStatus.PLAYING) {
            ChannelUtils.push(clientSide.getChannel(), Response.newBuilder()
                    .setGameMoveInvalid(GameMoveInvalidResponse.getDefaultInstance())
                    .build());
            return;
        }

        int row = req.row();
        int col = req.col();

        if (!room.isPlayerTurn(clientSide.getId())) {
            ChannelUtils.push(clientSide.getChannel(), Response.newBuilder()
                    .setGameMoveNotYourTurn(GameMoveNotYourTurnResponse.getDefaultInstance())
                    .build());
            return;
        }

        if (row < 0 || row >= Board.BOARD_SIZE || col < 0 || col >= Board.BOARD_SIZE) {
            ChannelUtils.push(clientSide.getChannel(), Response.newBuilder()
                    .setGameMoveOutOfBounds(GameMoveOutOfBoundsResponse.getDefaultInstance())
                    .build());
            return;
        }

        if (room.getGameBoard().getPiece(row, col) != PieceType.EMPTY) {
            ChannelUtils.push(clientSide.getChannel(), Response.newBuilder()
                    .setGameMoveOccupied(GameMoveOccupiedResponse.getDefaultInstance())
                    .build());
            return;
        }

        GameFlow.play(room, row, col, clientSide.getId());
    }
}
