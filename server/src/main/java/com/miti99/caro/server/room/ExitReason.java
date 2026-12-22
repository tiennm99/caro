package com.miti99.caro.server.room;

/** Why a client left a room or the room closed. The constant names are sent to clients as they are. */
public enum ExitReason {

    LEFT,

    DISCONNECTED,

    IDLE_TIMEOUT

}
