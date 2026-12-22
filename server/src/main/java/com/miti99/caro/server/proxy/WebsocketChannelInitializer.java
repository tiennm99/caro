package com.miti99.caro.server.proxy;

import java.util.concurrent.TimeUnit;

import com.miti99.caro.server.handler.WebsocketTransferHandler;

import io.netty.channel.Channel;
import io.netty.channel.ChannelInitializer;
import io.netty.handler.codec.http.HttpObjectAggregator;
import io.netty.handler.codec.http.HttpServerCodec;
import io.netty.handler.codec.http.websocketx.WebSocketServerProtocolConfig;
import io.netty.handler.codec.http.websocketx.WebSocketServerProtocolHandler;
import io.netty.handler.stream.ChunkedWriteHandler;
import io.netty.handler.timeout.IdleStateHandler;

/**
 * Builds the pipeline of one client connection.
 */
public class WebsocketChannelInitializer extends ChannelInitializer<Channel> {

    public static final String PATH = "/ratel";

    /** Every legitimate request is far smaller than this. */
    public static final int MAX_FRAME_BYTES = 1024;

    /** Three missed client heartbeats. */
    public static final long READER_IDLE_MILLIS = TimeUnit.SECONDS.toMillis(150);

    /** Shorter than the read timeout of common reverse proxies. */
    public static final long WRITER_IDLE_MILLIS = TimeUnit.SECONDS.toMillis(30);

    private final long readerIdleMillis;
    private final long writerIdleMillis;

    public WebsocketChannelInitializer() {
        this(READER_IDLE_MILLIS, WRITER_IDLE_MILLIS);
    }

    public WebsocketChannelInitializer(long readerIdleMillis, long writerIdleMillis) {
        this.readerIdleMillis = readerIdleMillis;
        this.writerIdleMillis = writerIdleMillis;
    }

    @Override
    protected void initChannel(Channel ch) {
        WebSocketServerProtocolConfig config = WebSocketServerProtocolConfig.newBuilder()
                .websocketPath(PATH)
                .maxFramePayloadLength(MAX_FRAME_BYTES)
                .build();
        ch.pipeline()
                .addLast(new IdleStateHandler(readerIdleMillis, writerIdleMillis, 0, TimeUnit.MILLISECONDS))
                .addLast(new HttpServerCodec())
                .addLast(new ChunkedWriteHandler())
                .addLast(new HttpObjectAggregator(8192))
                .addLast("ws", new WebSocketServerProtocolHandler(config))
                .addLast(new WebsocketTransferHandler());
    }
}
