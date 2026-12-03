package dev.shapeshifter;

import java.util.List;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.util.Identifier;

/** Data stored on players. Both are saved with the player; syncing is handled by Fabric API. */
public final class ModAttachments {
	/** The form the player currently has. Synced to everybody so other clients can render it. */
	public static final AttachmentType<MorphData> MORPH = AttachmentRegistry.create(
			Identifier.of(Shapeshifter.MOD_ID, "morph"),
			b -> b.persistent(MorphData.CODEC)
					.syncWith(MorphData.PACKET_CODEC, AttachmentSyncPredicate.all())
	);

	/** Mob types the player has unlocked. Only the owner needs to know (menu), survives death. */
	public static final AttachmentType<List<Identifier>> UNLOCKED = AttachmentRegistry.create(
			Identifier.of(Shapeshifter.MOD_ID, "unlocked"),
			b -> b.persistent(Identifier.CODEC.listOf())
					.copyOnDeath()
					.syncWith(Identifier.PACKET_CODEC.collect(PacketCodecs.toList()), AttachmentSyncPredicate.targetOnly())
	);

	private ModAttachments() {
	}

	/** Forces the class to load so the attachments are registered. */
	public static void init() {
	}
}
