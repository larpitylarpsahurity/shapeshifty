package dev.shapeshifter;

import java.util.List;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityDimensions;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.attribute.DefaultAttributeRegistry;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

/** Small shared helpers used by both the server and the client. */
public final class Morphs {
	/** Biggest hitbox a morphed player may have, so ghasts and giants don't get stuck in doorways. */
	private static final float MAX_WIDTH = 1.4F;
	private static final float MAX_HEIGHT = 2.5F;

	private Morphs() {
	}

	/** Current morph of an entity, or null when it is in its normal form. */
	public static MorphData get(Entity entity) {
		return entity.getAttached(ModAttachments.MORPH);
	}

	public static boolean exists(MorphData data) {
		return Registries.ENTITY_TYPE.containsId(data.type());
	}

	/** Any living, summonable mob except players and the ender dragon. */
	public static boolean isMorphable(EntityType<?> type) {
		return type != EntityType.PLAYER
				&& type != EntityType.ENDER_DRAGON
				&& type != EntityType.ARMOR_STAND
				&& type.isSummonable()
				&& !Registries.ENTITY_TYPE.getId(type).getPath().equals("mannequin")
				&& DefaultAttributeRegistry.hasDefinitionFor(type);
	}

	public static List<Identifier> morphableIds() {
		return Registries.ENTITY_TYPE.getIds().stream()
				.filter(id -> isMorphable(Registries.ENTITY_TYPE.get(id)))
				.sorted()
				.toList();
	}

	public static Text name(Identifier id) {
		return Registries.ENTITY_TYPE.get(id).getName();
	}

	/** Hitbox before it is clamped to the maximum size. */
	private static EntityDimensions baseDimensions(MorphData data) {
		EntityType<?> type = Registries.ENTITY_TYPE.get(data.type());
		return type.getDimensions().scaled(Variants.sizeMultiplier(type, data.variant()));
	}

	/** Factor (<= 1) that shrinks big mobs to a playable size. Used for both hitbox and rendering. */
	public static float renderFactor(MorphData data) {
		EntityDimensions d = baseDimensions(data);
		return Math.min(1.0F, Math.min(MAX_WIDTH / d.width(), MAX_HEIGHT / d.height()));
	}

	public static EntityDimensions dimensions(MorphData data) {
		return baseDimensions(data).scaled(renderFactor(data));
	}
}
