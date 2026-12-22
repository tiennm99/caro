package com.miti99.caro.server;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

import com.miti99.caro.common.print.SimplePrinter;

/**
 * The one thread that reads and changes rooms. Requests, disconnects, robot
 * moves and the room sweep all run here in order, so the game code needs no
 * locks.
 */
public final class GameThread {

    private static final ScheduledExecutorService EXECUTOR = Executors.newSingleThreadScheduledExecutor(task -> {
        Thread thread = new Thread(task, "game-logic");
        thread.setDaemon(true);
        return thread;
    });

    private GameThread() {
    }

    public static void execute(Runnable task) {
        EXECUTOR.execute(guarded(task));
    }

    public static void schedule(Runnable task, long delayNanos) {
        EXECUTOR.schedule(guarded(task), delayNanos, TimeUnit.NANOSECONDS);
    }

    public static ScheduledFuture<?> scheduleEvery(Runnable task, long periodMillis) {
        return EXECUTOR.scheduleWithFixedDelay(guarded(task), periodMillis, periodMillis, TimeUnit.MILLISECONDS);
    }

    /** A failing task is logged; without this it would vanish, and a repeating one would stop. */
    private static Runnable guarded(Runnable task) {
        return () -> {
            try {
                task.run();
            } catch (RuntimeException e) {
                SimplePrinter.serverLog("ERROR in game logic: " + e);
                e.printStackTrace();
            }
        };
    }
}
