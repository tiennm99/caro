package com.miti99.caro.server;

import java.util.Map;
import java.util.concurrent.ConcurrentSkipListMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.LongSupplier;

import com.miti99.caro.common.entity.ClientSide;
import com.miti99.caro.common.entity.Room;

public class ServerContains {

	private static final LongSupplier MONOTONIC_MILLIS = () -> TimeUnit.NANOSECONDS.toMillis(System.nanoTime());

	/**
	 * Server port
	 */
	public static int port = 1999;

	/**
	 * The map of server side
	 */
	private final static Map<Integer, Room> ROOM_MAP = new ConcurrentSkipListMap<>();

	/**
	 * Every connected client, whether or not it is in a room. Robots are not in here.
	 */
	public final static Map<Integer, ClientSide> CLIENT_SIDE_MAP = new ConcurrentSkipListMap<>();

	private final static AtomicInteger CLIENT_ATOMIC_ID = new AtomicInteger(1);

	private final static AtomicInteger SERVER_ATOMIC_ID = new AtomicInteger(1);

	private static volatile LongSupplier clock = MONOTONIC_MILLIS;

	public final static int getClientId() {
		return CLIENT_ATOMIC_ID.getAndIncrement();
	}

	public final static int getServerId() {
		return SERVER_ATOMIC_ID.getAndIncrement();
	}

	/**
	 * Milliseconds from an arbitrary origin, for measuring how long a room has been idle.
	 */
	public static long now() {
		return clock.getAsLong();
	}

	public static void setClock(LongSupplier clock) {
		ServerContains.clock = clock;
	}

	/**
	 * Get room by id. A lookup does not count as activity in the room.
	 *
	 * @param id room id
	 * @return the room, or null when it does not exist
	 */
	public static Room getRoom(int id) {
		return ROOM_MAP.get(id);
	}

	public static Map<Integer, Room> getRoomMap() {
		return ROOM_MAP;
	}

	public static Room removeRoom(int id) {
		return ROOM_MAP.remove(id);
	}

	public static Room addRoom(Room room) {
		return ROOM_MAP.put(room.getId(), room);
	}

	/**
	 * Forgets every room and client and restores the real clock, so tests start clean.
	 */
	public static void reset() {
		ROOM_MAP.clear();
		CLIENT_SIDE_MAP.clear();
		clock = MONOTONIC_MILLIS;
	}
}
