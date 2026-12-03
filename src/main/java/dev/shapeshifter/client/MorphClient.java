package dev.shapeshifter.client;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import dev.shapeshifter.MorphData;
import dev.shapeshifter.Morphs;
import dev.shapeshifter.Shapeshifter;
import dev.shapeshifter.Variants;
import dev.shapeshifter.mixin.EntityAccessor;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;

/**
 * Client side of morphing. Every morphed player gets a hidden "display" mob that is never added to the
 * world; the renderer mixin swaps it in for the player. This class also drives the transformation
 * animation: old form shrinks and spins away, a burst of particles (server side) covers the swap, and
 * the new form pops in with an elastic overshoot.
 */
public final class MorphClient {
	private record Key(UUID player, MorphData form) {
	}

	/** Fraction of the animation spent on the old form shrinking away. */
	private static final float OUT_PART = 0.4F;
	private static final float DURATION = Shapeshifter.ANIM_TICKS;

	private static final EquipmentSlot[] VISIBLE_SLOTS = {
			EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND, EquipmentSlot.HEAD,
			EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
	};

	/** from == null: the player was human before. to == null: the player became human again. */
	private record Anim(MorphData from, MorphData to, int start) {
	}

	private static final Map<UUID, MorphData> SEEN = new HashMap<>();
	private static final Map<UUID, Anim> ANIMS = new HashMap<>();
	private static final Map<Key, LivingEntity> DISPLAYS = new LinkedHashMap<>(16, 0.75F, true) {
		@Override
		protected boolean removeEldestEntry(Map.Entry<Key, LivingEntity> eldest) {
			return size() > 64;
		}
	};
	private static int clientTicks;

	private MorphClient() {
	}

	public static void reset() {
		SEEN.clear();
		ANIMS.clear();
		DISPLAYS.clear();
	}

	// ------------------------------------------------------------------- per tick

	public static void tick(MinecraftClient client) {
		ClientWorld world = client.world;
		if (world == null) {
			reset();
			return;
		}
		clientTicks++;

		for (AbstractClientPlayerEntity player : world.getPlayers()) {
			UUID id = player.getUuid();
			MorphData now = Morphs.get(player);
			if (now != null && !Morphs.exists(now)) {
				now = null;
			}

			boolean firstSighting = !SEEN.containsKey(id);
			MorphData before = SEEN.get(id);
			if (firstSighting || !Objects.equals(before, now)) {
				SEEN.put(id, now);
				player.calculateDimensions();
				if (!firstSighting) {
					ANIMS.put(id, new Anim(before, now, clientTicks));
				}
			}

			if (now != null) {
				tickDisplay(player, displayEntity(player, now, world));
			}
		}
	}

	private static void tickDisplay(AbstractClientPlayerEntity player, LivingEntity display) {
		if (display == null) {
			return;
		}
		display.limbAnimator.updateLimbs(player.limbAnimator.getSpeed(), 1.0F, 1.0F);
		for (EquipmentSlot slot : VISIBLE_SLOTS) {
			ItemStack worn = player.getEquippedStack(slot);
			if (!ItemStack.areEqual(display.getEquippedStack(slot), worn)) {
				display.equipStack(slot, worn.copy());
			}
		}
	}

	// ------------------------------------------------------------------ rendering

	/**
	 * Called by the renderer mixin for every player that is about to be drawn.
	 * Returns the mob to draw instead, or null to draw the normal player.
	 */
	public static Entity displayFor(AbstractClientPlayerEntity player, float tickProgress) {
		MorphData current = Morphs.get(player);
		if (current != null && !Morphs.exists(current)) {
			current = null;
		}

		MorphData form = current;
		float scale = 1.0F;
		float spin = 0.0F;

		Anim anim = ANIMS.get(player.getUuid());
		if (anim != null) {
			float t = (clientTicks - anim.start() + tickProgress) / DURATION;
			if (t >= 1.0F) {
				ANIMS.remove(player.getUuid());
			} else if (anim.from() != null && t < OUT_PART) {
				// Phase 1: the old form shrinks away while spinning faster and faster.
				float k = t / OUT_PART;
				form = anim.from();
				scale = 1.0F - k * k * k;
				spin = k * k * 360.0F;
			} else if (anim.to() != null) {
				// Phase 2: the new form grows in with an elastic overshoot while the spin unwinds.
				float k = anim.from() != null ? (t - OUT_PART) / (1.0F - OUT_PART) : t;
				form = anim.to();
				scale = easeOutBack(k);
				spin = (1.0F - k) * (1.0F - k) * -360.0F;
			} else {
				// Turning back into a human: nothing to draw once the old form has shrunk.
				form = null;
			}
		}

		if (form == null) {
			return null;
		}
		ClientWorld world = MinecraftClient.getInstance().world;
		if (world == null) {
			return null;
		}
		LivingEntity display = displayEntity(player, form, world);
		if (display == null) {
			return null;
		}
		sync(display, player, form, Math.max(scale, 0.01F), spin);
		return display;
	}

	private static float easeOutBack(float x) {
		float c1 = 2.2F;
		float c3 = c1 + 1.0F;
		float p = x - 1.0F;
		return 1.0F + c3 * p * p * p + c1 * p * p;
	}

	/** Copies everything the renderer reads from the real player onto the display mob. */
	private static void sync(LivingEntity d, AbstractClientPlayerEntity p, MorphData form, float scale, float spin) {
		d.setPosition(p.getX(), p.getY(), p.getZ());
		d.lastX = p.lastX;
		d.lastY = p.lastY;
		d.lastZ = p.lastZ;
		d.lastRenderX = p.lastRenderX;
		d.lastRenderY = p.lastRenderY;
		d.lastRenderZ = p.lastRenderZ;

		d.setYaw(p.getYaw());
		d.setPitch(p.getPitch());
		d.lastYaw = p.lastYaw;
		d.lastPitch = p.lastPitch;
		d.bodyYaw = p.bodyYaw + spin;
		d.lastBodyYaw = p.lastBodyYaw + spin;
		d.headYaw = p.headYaw + spin;
		d.lastHeadYaw = p.lastHeadYaw + spin;

		d.age = p.age;
		d.hurtTime = p.hurtTime;
		d.maxHurtTime = p.maxHurtTime;
		d.deathTime = p.deathTime;
		d.handSwinging = p.handSwinging;
		d.handSwingTicks = p.handSwingTicks;
		d.handSwingProgress = p.handSwingProgress;
		d.lastHandSwingProgress = p.lastHandSwingProgress;

		d.setSneaking(p.isSneaking());
		d.setSprinting(p.isSprinting());
		d.setOnGround(p.isOnGround());
		d.setInvisible(p.isInvisible());
		((EntityAccessor) d).shapeshifter$setTouchingWater(p.isTouchingWater());

		boolean self = p == MinecraftClient.getInstance().player;
		d.setCustomName(p.getDisplayName());
		d.setCustomNameVisible(!self);

		EntityAttributeInstance attr = d.getAttributeInstance(EntityAttributes.SCALE);
		if (attr != null) {
			attr.setBaseValue(Morphs.renderFactor(form) * scale);
		}
	}

	private static LivingEntity displayEntity(AbstractClientPlayerEntity player, MorphData form, ClientWorld world) {
		Key key = new Key(player.getUuid(), form);
		LivingEntity cached = DISPLAYS.get(key);
		if (cached != null) {
			return cached;
		}
		EntityType<?> type = Registries.ENTITY_TYPE.get(form.type());
		Entity created = type.create(world, SpawnReason.LOAD);
		if (!(created instanceof LivingEntity living)) {
			Shapeshifter.LOGGER.warn("Cannot display {} as a morph", form.type());
			return null;
		}
		Variants.apply(living, form.variant());
		DISPLAYS.put(key, living);
		return living;
	}
}
