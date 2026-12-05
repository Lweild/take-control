package com.jesse.jessemod.soulbound;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

import java.util.UUID;

/**
 * Stored on a Service Weapon stack (the {@code jessemod:binding} component): who it is bound to,
 * their name for the tooltip, and which of their weapons it is. Only the stack whose
 * {@code generation} matches the owner's {@link WeaponBond#generation()} is the real one; older
 * copies dissolve (see {@link Soulbound}).
 */
public record Binding(UUID owner, String ownerName, int generation) {
	public static final Codec<Binding> CODEC = RecordCodecBuilder.create(i -> i.group(
			UUIDUtil.CODEC.fieldOf("owner").forGetter(Binding::owner),
			Codec.STRING.fieldOf("owner_name").forGetter(Binding::ownerName),
			Codec.INT.fieldOf("generation").forGetter(Binding::generation)
	).apply(i, Binding::new));

	public static final StreamCodec<ByteBuf, Binding> STREAM_CODEC = StreamCodec.composite(
			UUIDUtil.STREAM_CODEC, Binding::owner,
			ByteBufCodecs.STRING_UTF8, Binding::ownerName,
			ByteBufCodecs.VAR_INT, Binding::generation,
			Binding::new);
}
