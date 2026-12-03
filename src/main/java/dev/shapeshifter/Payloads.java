package dev.shapeshifter;

import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/** Client -> server packets. */
public final class Payloads {
	private Payloads() {
	}

	/** "Turn me into this" (picked in the morph menu). */
	public record MorphRequest(Identifier type, int variant) implements CustomPayload {
		public static final CustomPayload.Id<MorphRequest> ID =
				new CustomPayload.Id<>(Identifier.of(Shapeshifter.MOD_ID, "morph_request"));
		public static final PacketCodec<RegistryByteBuf, MorphRequest> CODEC = PacketCodec.tuple(
				Identifier.PACKET_CODEC, MorphRequest::type,
				PacketCodecs.VAR_INT, MorphRequest::variant,
				MorphRequest::new
		);

		@Override
		public CustomPayload.Id<? extends CustomPayload> getId() {
			return ID;
		}
	}

	/** "Turn me back into a human." */
	public record Unmorph() implements CustomPayload {
		public static final CustomPayload.Id<Unmorph> ID =
				new CustomPayload.Id<>(Identifier.of(Shapeshifter.MOD_ID, "unmorph"));
		public static final PacketCodec<RegistryByteBuf, Unmorph> CODEC = PacketCodec.unit(new Unmorph());

		@Override
		public CustomPayload.Id<? extends CustomPayload> getId() {
			return ID;
		}
	}

	/** "Use the active ability of my current form." */
	public record UseAbility() implements CustomPayload {
		public static final CustomPayload.Id<UseAbility> ID =
				new CustomPayload.Id<>(Identifier.of(Shapeshifter.MOD_ID, "use_ability"));
		public static final PacketCodec<RegistryByteBuf, UseAbility> CODEC = PacketCodec.unit(new UseAbility());

		@Override
		public CustomPayload.Id<? extends CustomPayload> getId() {
			return ID;
		}
	}
}
