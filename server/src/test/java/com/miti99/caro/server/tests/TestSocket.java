package com.miti99.caro.server.tests;

import java.net.InetSocketAddress;
import java.net.URI;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import com.miti99.caro.protocol.Request;
import com.miti99.caro.protocol.Response;
import com.miti99.caro.protocol.Response.PayloadCase;
import com.miti99.caro.server.proxy.WebsocketChannelInitializer;

import io.netty.bootstrap.Bootstrap;
import io.netty.buffer.ByteBufUtil;
import io.netty.buffer.Unpooled;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.channel.socket.nio.NioSocketChannel;
import io.netty.handler.codec.http.HttpClientCodec;
import io.netty.handler.codec.http.HttpObjectAggregator;
import io.netty.handler.codec.http.websocketx.BinaryWebSocketFrame;
import io.netty.handler.codec.http.websocketx.PingWebSocketFrame;
import io.netty.handler.codec.http.websocketx.WebSocketClientProtocolConfig;
import io.netty.handler.codec.http.websocketx.WebSocketClientProtocolHandler;
import io.netty.handler.codec.http.websocketx.WebSocketFrame;

/**
 * A websocket client that talks to a running server.
 */
final class TestSocket {

	private static final long TIMEOUT_SECONDS = 5;

	final BlockingQueue<Response> responses = new LinkedBlockingQueue<>();
	final CountDownLatch pinged = new CountDownLatch(1);
	private final Channel channel;

	/** Set by {@link #awaitGreeting()}. */
	int clientId;

	TestSocket(EventLoopGroup group, int port) throws InterruptedException {
		WebSocketClientProtocolConfig config = WebSocketClientProtocolConfig.newBuilder()
				.webSocketUri(URI.create("ws://localhost:" + port + WebsocketChannelInitializer.PATH))
				.dropPongFrames(false)
				.handleCloseFrames(false)
				.build();
		channel = new Bootstrap()
				.group(group)
				.channel(NioSocketChannel.class)
				.handler(new ChannelInitializer<Channel>() {
					@Override
					protected void initChannel(Channel ch) {
						ch.pipeline()
								.addLast(new HttpClientCodec())
								.addLast(new HttpObjectAggregator(8192))
								.addLast(new PingWatcher())
								.addLast(new WebSocketClientProtocolHandler(config))
								.addLast(new Receiver());
					}
				})
				.connect(new InetSocketAddress("localhost", port)).sync().channel();
	}

	/** Reads the two messages every new connection gets. */
	TestSocket awaitGreeting() throws InterruptedException {
		clientId = await(PayloadCase.CLIENT_CONNECT).getClientConnect().getClientId();
		Response prompt = next();
		if (prompt.getPayloadCase() != PayloadCase.NICKNAME_SET || prompt.getNicknameSet().getInvalidLength() != 0) {
			throw new AssertionError("expected the nickname prompt, got " + prompt);
		}
		return this;
	}

	Response next() throws InterruptedException {
		Response response = responses.poll(TIMEOUT_SECONDS, TimeUnit.SECONDS);
		if (response == null) {
			throw new AssertionError("no message within " + TIMEOUT_SECONDS + " s");
		}
		return response;
	}

	/** The next message, which must be of the given kind. */
	Response await(PayloadCase kind) throws InterruptedException {
		Response response = next();
		if (response.getPayloadCase() != kind) {
			throw new AssertionError("expected " + kind + ", got " + response);
		}
		return response;
	}

	void send(Request.Builder request) {
		sendBytes(request.build().toByteArray());
	}

	void sendBytes(byte[] bytes) {
		channel.writeAndFlush(new BinaryWebSocketFrame(Unpooled.wrappedBuffer(bytes)));
	}

	/** Drops the connection without a websocket close handshake. */
	void drop() {
		channel.close();
	}

	boolean closesWithin(long seconds) throws InterruptedException {
		return channel.closeFuture().await(seconds, TimeUnit.SECONDS);
	}

	/** Sits before the protocol handler, which answers pings and swallows them. */
	private final class PingWatcher extends ChannelInboundHandlerAdapter {

		@Override
		public void channelRead(ChannelHandlerContext ctx, Object msg) {
			if (msg instanceof PingWebSocketFrame) {
				pinged.countDown();
			}
			ctx.fireChannelRead(msg);
		}
	}

	private final class Receiver extends SimpleChannelInboundHandler<WebSocketFrame> {

		@Override
		protected void channelRead0(ChannelHandlerContext ctx, WebSocketFrame frame) throws Exception {
			if (frame instanceof BinaryWebSocketFrame) {
				responses.add(Response.parseFrom(ByteBufUtil.getBytes(frame.content())));
			}
		}
	}
}
