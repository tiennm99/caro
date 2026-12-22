package com.miti99.caro.server.room;

import com.miti99.caro.common.entity.Board;
import com.miti99.caro.common.entity.ClientSide;
import com.miti99.caro.common.entity.GameMove;
import com.miti99.caro.common.entity.Room;
import com.miti99.caro.common.enums.RoomStatus;
import com.miti99.caro.common.enums.RoomType;
import com.miti99.caro.common.helper.GomokuHelper;
import com.miti99.caro.common.robot.GomokuAI;
import com.miti99.caro.server.ServerContains;

/**
 * Runs a game in a room: start, moves, end, and the robot's turns.
 */
public final class GameFlow {

    private static volatile RobotScheduler robotScheduler = RobotScheduler.DELAYED;

    private GameFlow() {
    }

    /** Lets tests run the robot in the calling thread. */
    public static void setRobotScheduler(RobotScheduler scheduler) {
        robotScheduler = scheduler;
    }

    public static void start(Room room, int blackPlayerId, int whitePlayerId) {
        room.startGame(blackPlayerId, whitePlayerId);
        RoomMembership.touch(room);
        RoomMessages.broadcast(room, RoomMessages.gameStarting(room));
        scheduleRobotTurn(room);
    }

    /** Starts the next game with the colours swapped. */
    public static void rematch(Room room) {
        start(room, room.getWhitePlayerId(), room.getBlackPlayerId());
    }

    /** Plays a move that is already known to be legal and announces the outcome. */
    public static void play(Room room, int row, int col, int playerId) {
        GomokuHelper.makeMove(room, row, col, playerId);
        RoomMembership.touch(room);
        RoomMessages.broadcast(room, RoomMessages.moveSuccess(room, room.getMoveHistory().getLast()));

        if (GomokuHelper.isGameOver(room)) {
            room.setStatus(RoomStatus.FINISHED);
            RoomMessages.broadcast(room, RoomMessages.gameOver(room));
            return;
        }
        scheduleRobotTurn(room);
    }

    private static void scheduleRobotTurn(Room room) {
        if (room.getType() != RoomType.PVE) {
            return;
        }
        ClientSide robot = findRobot(room);
        if (robot == null || !room.isPlayerTurn(robot.getId())) {
            return;
        }

        int gameNumber = room.getGameNumber();
        int difficulty = room.getDifficultyCoefficient();
        Board board = room.getGameBoard().copy();
        GomokuAI ai = new GomokuAI(room.getPlayerPiece(robot.getId()));
        room.setRobotSearch(robotScheduler.schedule(
                () -> ai.getNextMove(board, difficulty),
                move -> playRobotMove(room, gameNumber, robot, move)));
    }

    /** The room may have closed or moved on to another game while the robot was thinking. */
    private static void playRobotMove(Room room, int gameNumber, ClientSide robot, GameMove move) {
        if (move == null
                || ServerContains.getRoom(room.getId()) != room
                || room.getStatus() != RoomStatus.PLAYING
                || room.getGameNumber() != gameNumber
                || !room.isPlayerTurn(robot.getId())) {
            return;
        }
        play(room, move.getRow(), move.getCol(), robot.getId());
    }

    private static ClientSide findRobot(Room room) {
        for (ClientSide client : room.getClientSideList()) {
            if (client.getChannel() == null) {
                return client;
            }
        }
        return null;
    }
}
