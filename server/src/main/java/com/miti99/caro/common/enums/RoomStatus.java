package com.miti99.caro.common.enums;

/** Room lifecycle. The constant names are sent to clients as they are. */
public enum RoomStatus {

	/** Fewer than two seated players, no game yet. */
	WAITING("Waiting"),

	PLAYING("Playing"),

	/** The game is over and the room is open for a rematch. */
	FINISHED("Finished"),

	;

	private String msg;

	RoomStatus(String msg) {
		this.msg = msg;
	}

	public final String getMsg() {
		return msg;
	}

	public final void setMsg(String msg) {
		this.msg = msg;
	}

}
