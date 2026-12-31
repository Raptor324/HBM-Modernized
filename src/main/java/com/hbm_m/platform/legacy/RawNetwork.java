package com.hbm_m.platform.legacy;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;

import dev.architectury.networking.NetworkManager;

import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/**
 * [26.x] The raw Architectury network API from 1.21.1 ({@code registerReceiver(side, id, (buf, ctx) -> …)},
 * {@code registerS2CPayloadType(id)}, {@code sendToPlayer(player, id, buf)}, {@code sendToServer(id, buf)}) no longer
 * exists; Architectury now only works with {@link CustomPacketPayload}. This bridge wraps each packet's bytes
 * in a {@link RawPayload} with a distinct type per identifier so {@code ModPacketHandler} and the
 * packet classes retain their {@code encode}/{@code decode} logic (rule {@code mc26_raw_network}).
 */
public final class RawNetwork {

	private static final Map<ResourceLocation, CustomPacketPayload.Type<RawPayload>> TYPES = new ConcurrentHashMap<>();

	private RawNetwork() {
	}

	/** Payload containing the unmodified packet bytes. */
	public record RawPayload(CustomPacketPayload.Type<RawPayload> type, byte[] data) implements CustomPacketPayload {
	}

	private static CustomPacketPayload.Type<RawPayload> type(ResourceLocation id) {
		return TYPES.computeIfAbsent(id, CustomPacketPayload.Type::new);
	}

	private static StreamCodec<RegistryFriendlyByteBuf, RawPayload> codec(CustomPacketPayload.Type<RawPayload> type) {
		return StreamCodec.of((buf, payload) -> buf.writeBytes(payload.data()), buf -> {
			byte[] data = new byte[buf.readableBytes()];
			buf.readBytes(data);
			return new RawPayload(type, data);
		});
	}

	public static void registerS2CPayloadType(ResourceLocation id) {
		CustomPacketPayload.Type<RawPayload> type = type(id);
		NetworkManager.registerS2CPayloadType(type, codec(type));
	}

	public static void registerReceiver(NetworkManager.Side side, ResourceLocation id,
			BiConsumer<RegistryFriendlyByteBuf, NetworkManager.PacketContext> receiver) {
		CustomPacketPayload.Type<RawPayload> type = type(id);
		NetworkManager.registerReceiver(side, type, codec(type), (payload, context) -> receiver.accept(
				new RegistryFriendlyByteBuf(Unpooled.wrappedBuffer(payload.data()), context.registryAccess()), context));
	}

	public static void sendToPlayer(ServerPlayer player, ResourceLocation id, FriendlyByteBuf buf) {
		NetworkManager.sendToPlayer(player, new RawPayload(type(id), bytes(buf)));
	}

	public static void sendToServer(ResourceLocation id, FriendlyByteBuf buf) {
		NetworkManager.sendToServer(new RawPayload(type(id), bytes(buf)));
	}

	/** For GameTests: is a payload type registered for the identifier (registerS2CPayloadType or receiver)? */
	public static boolean hasType(ResourceLocation id) {
		return TYPES.containsKey(id);
	}

	/** For GameTests: the vanilla packet that {@link #sendToPlayer} would send. */
	public static net.minecraft.network.protocol.Packet<?> toPacket(NetworkManager.Side side, ResourceLocation id, FriendlyByteBuf buf,
			net.minecraft.core.RegistryAccess access) {
		return NetworkManager.toPacket(side, new RawPayload(type(id), bytes(buf)), access);
	}

	private static byte[] bytes(FriendlyByteBuf buf) {
		byte[] data = new byte[buf.readableBytes()];
		buf.getBytes(buf.readerIndex(), data);
		return data;
	}
}
