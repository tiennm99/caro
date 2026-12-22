package com.miti99.caro.server.room;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.Supplier;

import com.miti99.caro.common.entity.GameMove;
import com.miti99.caro.common.print.SimplePrinter;
import com.miti99.caro.server.GameThread;

/**
 * Decides where and when a robot's search runs and its move is applied.
 */
@FunctionalInterface
public interface RobotScheduler {

    long MIN_REPLY_NANOS = TimeUnit.MILLISECONDS.toNanos(400);

    int SEARCH_THREADS = 2;

    /**
     * Searches on a small pool so a slow search never holds up other rooms, then
     * applies the move on the game thread no sooner than {@link #MIN_REPLY_NANOS}
     * after this call, so the player sees two separate moves.
     */
    RobotScheduler DELAYED = new RobotScheduler() {

        private final ExecutorService searchPool = Executors.newFixedThreadPool(SEARCH_THREADS, task -> {
            Thread thread = new Thread(task, "robot-search");
            thread.setDaemon(true);
            return thread;
        });

        @Override
        public Future<?> schedule(Supplier<GameMove> search, Consumer<GameMove> apply) {
            long requestedAt = System.nanoTime();
            return searchPool.submit(() -> {
                try {
                    GameMove move = search.get();
                    long remaining = MIN_REPLY_NANOS - (System.nanoTime() - requestedAt);
                    GameThread.schedule(() -> apply.accept(move), Math.max(0, remaining));
                } catch (RuntimeException | Error e) {
                    SimplePrinter.serverLog("ERROR in robot search: " + e);
                    e.printStackTrace();
                }
            });
        }
    };

    /**
     * @param search finds the move; touches no shared state
     * @param apply  plays the move; must run on the game thread
     * @return cancelling it drops a search that has not started yet
     */
    Future<?> schedule(Supplier<GameMove> search, Consumer<GameMove> apply);
}
