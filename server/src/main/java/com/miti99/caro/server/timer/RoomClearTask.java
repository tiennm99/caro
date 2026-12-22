package com.miti99.caro.server.timer;

import java.util.concurrent.TimeUnit;

import com.miti99.caro.common.entity.Room;
import com.miti99.caro.common.print.SimplePrinter;
import com.miti99.caro.server.ServerContains;
import com.miti99.caro.server.room.ExitReason;
import com.miti99.caro.server.room.RoomMembership;

/**
 * Closes the rooms where nothing has happened for a while. Runs on the game thread.
 */
public class RoomClearTask implements Runnable {

	public static final long IDLE_LIMIT_MILLIS = TimeUnit.MINUTES.toMillis(10);

	private final long idleLimitMillis;

	public RoomClearTask() {
		this(IDLE_LIMIT_MILLIS);
	}

	public RoomClearTask(long idleLimitMillis) {
		this.idleLimitMillis = idleLimitMillis;
	}

	@Override
	public void run() {
		long now = ServerContains.now();
		for (Room room : ServerContains.getRoomMap().values()) {
			if (now - room.getLastActivityTime() >= idleLimitMillis) {
				SimplePrinter.serverLog("room " + room.getId() + " has been idle for too long, closed!");
				RoomMembership.closeRoom(room, null, ExitReason.IDLE_TIMEOUT);
			}
		}
	}
}
