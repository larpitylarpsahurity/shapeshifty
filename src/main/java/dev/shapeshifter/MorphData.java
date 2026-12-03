package dev.shapeshifter;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.util.Identifier;

/**
 * What a player is currently morphed into.
 * <p>
 * {@code variant} packs two things: the low 8 bits are the "style" index (sheep colour, rabbit
 * coat, slime size...) and bit 8 is the baby flag.
 */
public record MorphData(Identifier type, int variant) {
	public static final int BABY_FLAG = 1 << 8;

	public static final Codec<MorphData> CODEC = RecordCodecBuilder.create(i -> i.group(
			Identifier.CODEC.fieldOf("type").forGetter(MorphData::type),
			Codec.INT.optionalFieldOf("variant", 0).forGetter(MorphData::variant)
	).apply(i, MorphData::new));

	public static final PacketCodec<RegistryByteBuf, MorphData> PACKET_CODEC = PacketCodec.tuple(
			Identifier.PACKET_CODEC, MorphData::type,
			PacketCodecs.VAR_INT, MorphData::variant,
			MorphData::new
	);

	public int style() {
		return variant & 0xFF;
	}

	public boolean baby() {
		return (variant & BABY_FLAG) != 0;
	}
}
