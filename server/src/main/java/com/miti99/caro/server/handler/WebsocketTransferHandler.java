package com.miti99.caro.server.handler;

import java.io.IOException;

import com.google.protobuf.InvalidProtocolBufferException;
import com.miti99.caro.common.channel.ChannelUtils;
import com.miti99.caro.common.entity.ClientSide;
import com.miti99.caro.common.print.SimplePrinter;
import com.miti99.caro.protocol.ClientConnectResponse;
import com.miti99.caro.protocol.NicknameSetResponse;
import com.miti99.caro.protocol.Request;
import com.miti99.caro.protocol.Response;
import com.miti99.caro.server.GameThread;
import com.miti99.caro.server.ServerContains;
import com.miti99.caro.server.event.RequestConverter;
import com.miti99.caro.server.event.RequestDispatcher;
import com.miti99.caro.server.event.handler.ClientOfflineHandler;
import com.miti99.caro.server.event.request.ClientRequest;
import com.miti99.caro.server.event.request.HeartbeatRequestRecord;

import io.netty.buffer.ByteBufUtil;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.handler.codec.http.websocketx.BinaryWebSocketFrame;
import io.netty.handler.codec.http.websocketx.PingWebSocketFrame;
import io.netty.handler.codec.http.websocketx.WebSocketServerProtocolHandler;
import io.netty.handler.timeout.IdleState;
import io.netty.handler.timeout.IdleStateEvent;
import io.netty.util.AttributeKey;

/**
 * Connects a websocket to the game: it registers the client, parses its frames and
 * hands every request and the disconnect to the {@link GameThread}.
 */
public class WebsocketTransferHandler extends SimpleChannelInboundHandler<BinaryWebSocketFrame> {

    private static final AttributeKey<ClientSide> CLIENT = AttributeKey.valueOf("caro.client");

    @Override
    protected void channelRead0(ChannelHandlerContext ctx, BinaryWebSocketFrame frame) {
        ClientSide client = ctx.channel().attr(CLIENT).get();
        if (client == null) {
            return;
        }
        Request raw;
        try {
            raw = Request.parseFrom(ByteBufUtil.getBytes(frame.content()));
        } catch (InvalidProtocolBufferException e) {
            SimplePrinter.serverLog("WARN malformed request from " + client.getId() + ": " + e.getMessage());
            return;
        }
        if (raw.getPayloadCase() == Request.PayloadCase.PAYLOAD_NOT_SET) {
            SimplePrinter.serverLog("WARN request without a known payload from " + client.getId());
            return;
        }
        ClientRequest req = RequestConverter.convert(raw);
        if (req instanceof HeartbeatRequestRecord) {
            return;
        }
        GameThread.execute(() -> {
            SimplePrinter.serverLog(
                    client.getId() + " | " + client.getNickname() + " do: " + req.getClass().getSimpleName());
            RequestDispatcher.dispatch(client, req);
        });
    }

    @Override
    public void channelInactive(ChannelHandlerContext ctx) throws Exception {
        ClientSide client = ctx.channel().attr(CLIENT).getAndSet(null);
        if (client != null) {
            GameThread.execute(() -> {
                SimplePrinter.serverLog(
                        "Has client exit to the server: " + client.getId() + " | " + client.getNickname());
                ClientOfflineHandler.handle(client);
            });
        }
        super.channelInactive(ctx);
    }

    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
        // A reset connection is an ordinary way to leave; anything else deserves a line.
        if (!(cause instanceof IOException)) {
            SimplePrinter.serverLog("WARN connection closed after " + cause);
        }
        ctx.close();
    }

    @Override
    public void userEventTriggered(ChannelHandlerContext ctx, Object evt) throws Exception {
        if (evt instanceof IdleStateEvent event) {
            if (event.state() == IdleState.READER_IDLE) {
                ctx.close();
            } else if (event.state() == IdleState.WRITER_IDLE && ctx.channel().attr(CLIENT).get() != null) {
                ctx.writeAndFlush(new PingWebSocketFrame());
            }
        } else if (evt instanceof WebSocketServerProtocolHandler.HandshakeComplete) {
            registerClient(ctx.channel());
        } else {
            super.userEventTriggered(ctx, evt);
        }
    }

    private void registerClient(Channel channel) {
        ClientSide client = new ClientSide(ServerContains.getClientId(), channel);
        client.setNickname(String.valueOf(client.getId()));
        channel.attr(CLIENT).set(client);
        ServerContains.CLIENT_SIDE_MAP.put(client.getId(), client);
        SimplePrinter.serverLog("Has client connect to the server: " + client.getId());

        ChannelUtils.push(channel, Response.newBuilder()
                .setClientConnect(ClientConnectResponse.newBuilder().setClientId(client.getId()))
                .build());
        ChannelUtils.push(channel, Response.newBuilder()
                .setNicknameSet(NicknameSetResponse.newBuilder().setInvalidLength(0))
                .build());
    }
}
