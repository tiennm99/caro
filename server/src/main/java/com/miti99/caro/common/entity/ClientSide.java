package com.miti99.caro.common.entity;


import io.netty.channel.Channel;

public class ClientSide {

	private int id;

	/** Room the client is seated in or watching, 0 when it is in none. */
	private int roomId;

	private String nickname;

	private transient Channel channel;

	public ClientSide() {}

	public ClientSide(int id, Channel channel) {
		this.id = id;
		this.channel = channel;
	}

	public final String getNickname() {
		return nickname;
	}

	public final void setNickname(String nickname) {
		this.nickname = nickname;
	}

	public final Channel getChannel() {
		return channel;
	}

	public final void setChannel(Channel channel) {
		this.channel = channel;
	}

	public final int getRoomId() {
		return roomId;
	}

	public final void setRoomId(int roomId) {
		this.roomId = roomId;
	}

	public final int getId() {
		return id;
	}

	public final void setId(int id) {
		this.id = id;
	}

	@Override
	public int hashCode() {
		final int prime = 31;
		int result = 1;
		result = prime * result + id;
		return result;
	}

	@Override
	public boolean equals(Object obj) {
		if (this == obj)
			return true;
		if (obj == null)
			return false;
		if (getClass() != obj.getClass())
			return false;
		ClientSide other = (ClientSide) obj;
		return id == other.id;
	}

}
