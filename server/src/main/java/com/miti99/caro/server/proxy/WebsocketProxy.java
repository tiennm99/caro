package com.miti99.caro.server.proxy;

import java.net.InetSocketAddress;
import java.util.concurrent.ScheduledFuture;

import com.miti99.caro.common.print.SimplePrinter;
import com.miti99.caro.server.GameThread;
import com.miti99.caro.server.timer.RoomClearTask;

import io.netty.bootstrap.ServerBootstrap;
import io.netty.channel.Channel;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.epoll.Epoll;
import io.netty.channel.epoll.EpollEventLoopGroup;
import io.netty.channel.epoll.EpollServerSocketChannel;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.nio.NioServerSocketChannel;

public class WebsocketProxy {

    private static final long ROOM_SWEEP_MILLIS = 3000L;

    private final WebsocketChannelInitializer channelInitializer;

    public WebsocketProxy() {
        this(new WebsocketChannelInitializer());
    }

    public WebsocketProxy(WebsocketChannelInitializer channelInitializer) {
        this.channelInitializer = channelInitializer;
    }

    /** Runs the server until its listening socket closes. */
    public void start(int port) throws InterruptedException {
        Channel server = bind(port);
        SimplePrinter.serverLog("The websocket server was successfully started on port " + port);
        server.closeFuture().sync();
    }

    /**
     * Opens the server and returns its listening channel. Closing that channel also
     * stops the room sweep and the event loops.
     */
    public Channel bind(int port) throws InterruptedException {
        EventLoopGroup parentGroup = Epoll.isAvailable() ? new EpollEventLoopGroup() : new NioEventLoopGroup();
        EventLoopGroup childGroup = Epoll.isAvailable() ? new EpollEventLoopGroup() : new NioEventLoopGroup();
        boolean bound = false;
        try {
            Channel server = new ServerBootstrap()
                    .group(parentGroup, childGroup)
                    .channel(Epoll.isAvailable() ? EpollServerSocketChannel.class : NioServerSocketChannel.class)
                    .localAddress(new InetSocketAddress(port))
                    .childHandler(channelInitializer)
                    .bind().sync().channel();
            bound = true;

            ScheduledFuture<?> sweep = GameThread.scheduleEvery(new RoomClearTask(), ROOM_SWEEP_MILLIS);
            server.closeFuture().addListener(closed -> {
                sweep.cancel(false);
                parentGroup.shutdownGracefully();
                childGroup.shutdownGracefully();
            });
            return server;
        } finally {
            if (!bound) {
                parentGroup.shutdownGracefully();
                childGroup.shutdownGracefully();
            }
        }
    }
}
