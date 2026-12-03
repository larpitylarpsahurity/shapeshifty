package dev.shapeshifter;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.SlimeEntity;
import net.minecraft.entity.passive.AxolotlEntity;
import net.minecraft.entity.passive.LlamaEntity;
import net.minecraft.entity.passive.ParrotEntity;
import net.minecraft.entity.passive.PufferfishEntity;
import net.minecraft.entity.passive.RabbitEntity;
import net.minecraft.entity.passive.SheepEntity;
import net.minecraft.entity.passive.SnowGolemEntity;
import net.minecraft.util.DyeColor;
import net.minecraft.world.World;

/**
 * Per-mob "styles" (coat colours, sizes...) plus the universal baby toggle.
 * <p>
 * Adding a style for another mob is one line in the static block below.
 */
public final class Variants {
	public record Style(String key, Consumer<LivingEntity> apply) {
	}

	private static final Map<EntityType<?>, List<Style>> STYLES = new HashMap<>();
	private static final Map<EntityType<?>, Boolean> BABY_SUPPORT = new HashMap<>();

	static {
		// Sheep: all 16 wool colours.
		List<Style> wool = new ArrayList<>();
		for (DyeColor colour : DyeColor.values()) {
			wool.add(new Style(colour.name().toLowerCase(Locale.ROOT), e -> ((SheepEntity) e).setColor(colour)));
		}
		STYLES.put(EntityType.SHEEP, wool);

		// Enum based variants.
		enums(EntityType.RABBIT, RabbitEntity.class, RabbitEntity.Variant.values(), RabbitEntity::setVariant);
		enums(EntityType.AXOLOTL, AxolotlEntity.class, AxolotlEntity.Variant.values(), AxolotlEntity::setVariant);
		enums(EntityType.LLAMA, LlamaEntity.class, LlamaEntity.Variant.values(), LlamaEntity::setVariant);
		enums(EntityType.TRADER_LLAMA, LlamaEntity.class, LlamaEntity.Variant.values(), LlamaEntity::setVariant);
		enums(EntityType.PARROT, ParrotEntity.class, ParrotEntity.Variant.values(), ParrotEntity::setVariant);

		// Sizes.
		STYLES.put(EntityType.SLIME, sizes());
		STYLES.put(EntityType.MAGMA_CUBE, sizes());

		// Misc one-offs.
		STYLES.put(EntityType.PUFFERFISH, List.of(
				new Style("deflated", e -> ((PufferfishEntity) e).setPuffState(0)),
				new Style("half_puffed", e -> ((PufferfishEntity) e).setPuffState(1)),
				new Style("puffed", e -> ((PufferfishEntity) e).setPuffState(2))
		));
		STYLES.put(EntityType.SNOW_GOLEM, List.of(
				new Style("pumpkin", e -> ((SnowGolemEntity) e).setHasPumpkin(true)),
				new Style("bare_head", e -> ((SnowGolemEntity) e).setHasPumpkin(false))
		));
	}

	private Variants() {
	}

	private static <E extends LivingEntity, V extends Enum<V>> void enums(
			EntityType<?> type, Class<E> cls, V[] values, BiConsumer<E, V> setter) {
		List<Style> list = new ArrayList<>();
		for (V v : values) {
			list.add(new Style(v.name().toLowerCase(Locale.ROOT), e -> setter.accept(cls.cast(e), v)));
		}
		STYLES.put(type, list);
	}

	private static List<Style> sizes() {
		List<Style> list = new ArrayList<>();
		for (int size = 1; size <= 3; size++) {
			final int s = size;
			list.add(new Style(switch (s) {
				case 1 -> "tiny";
				case 2 -> "small";
				default -> "big";
			}, e -> ((SlimeEntity) e).setSize(s, true)));
		}
		return list;
	}

	public static int styleCount(EntityType<?> type) {
		List<Style> list = STYLES.get(type);
		return list == null ? 1 : list.size();
	}

	/** Translation-free name for a style, e.g. "white_splotched". Index 0 of a mob without styles is "default". */
	public static String styleKey(EntityType<?> type, int style) {
		List<Style> list = STYLES.get(type);
		return list == null || style >= list.size() ? "default" : list.get(style).key();
	}

	/** Entity size multiplier a style implies (slimes). */
	public static float sizeMultiplier(EntityType<?> type, int variant) {
		float m = 1.0F;
		if (type == EntityType.SLIME || type == EntityType.MAGMA_CUBE) {
			m *= (variant & 0xFF) + 1;
		}
		// The server only ever sets the baby flag for mobs that have a baby form.
		if ((variant & MorphData.BABY_FLAG) != 0) {
			m *= 0.5F;
		}
		return m;
	}

	/** Brings a freshly created display entity into the requested style. */
	public static void apply(LivingEntity entity, int variant) {
		List<Style> list = STYLES.get(entity.getType());
		int style = variant & 0xFF;
		if (list != null && style < list.size()) {
			list.get(style).apply().accept(entity);
		}
		if ((variant & MorphData.BABY_FLAG) != 0 && entity instanceof MobEntity mob) {
			mob.setBaby(true);
		}
	}

	/** True if the mob has a baby form (checked by actually trying it on a throw-away entity). */
	public static boolean supportsBaby(EntityType<?> type, World world) {
		Boolean cached = BABY_SUPPORT.get(type);
		if (cached != null) {
			return cached;
		}
		boolean result = false;
		Entity probe = type.create(world, SpawnReason.LOAD);
		if (probe instanceof MobEntity mob) {
			mob.setBaby(true);
			result = mob.isBaby();
		}
		if (probe != null) {
			probe.discard();
		}
		BABY_SUPPORT.put(type, result);
		return result;
	}
}
