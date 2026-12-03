package dev.shapeshifter;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerAbilities;
import net.minecraft.network.packet.s2c.play.EntityVelocityUpdateS2CPacket;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

/**
 * What each mob can do once you are one.
 * <ul>
 *   <li><b>Passive</b>: status effects, flight, wall climbing. Keyed by entity id path ("bat", "blaze"...).</li>
 *   <li><b>Active</b>: one button (default R) with a cooldown. Keyed the same way, falls back to "surge".</li>
 * </ul>
 */
public final class Abilities {
	private record Eff(RegistryEntry<StatusEffect> effect, int amplifier) {
	}

	private record Passive(List<Eff> effects, boolean flight) {
	}

	private static final int EFFECT_TICKS = 220;
	private static final int COOLDOWN_TICKS = 160;

	private static final Map<String, List<Eff>> EFFECTS = new HashMap<>();
	private static final Set<String> FLIGHT = new HashSet<>();
	private static final Set<String> CLIMBERS = Set.of("spider", "cave_spider");
	private static final Map<String, String> ACTIVE = new HashMap<>();

	private static final Map<UUID, Long> COOLDOWNS = new HashMap<>();
	private static final Set<UUID> FLIGHT_GRANTED = new HashSet<>();

	static {
		// --- passive effects ---
		give(StatusEffects.WATER_BREATHING, 0, "cod", "salmon", "tropical_fish", "pufferfish", "squid", "glow_squid",
				"axolotl", "guardian", "elder_guardian", "dolphin", "turtle", "drowned", "tadpole");
		give(StatusEffects.DOLPHINS_GRACE, 0, "cod", "salmon", "tropical_fish", "pufferfish", "squid", "glow_squid",
				"axolotl", "guardian", "elder_guardian", "dolphin");
		give(StatusEffects.FIRE_RESISTANCE, 0, "blaze", "magma_cube", "strider", "ghast", "wither_skeleton",
				"zombified_piglin", "wither");
		give(StatusEffects.NIGHT_VISION, 0, "bat", "cat", "ocelot", "enderman", "spider", "cave_spider",
				"glow_squid", "warden", "phantom", "wolf");
		give(StatusEffects.SLOW_FALLING, 0, "chicken", "parrot", "bat", "allay", "phantom", "vex", "bee");
		give(StatusEffects.JUMP_BOOST, 3, "goat");
		give(StatusEffects.JUMP_BOOST, 2, "rabbit", "frog");
		give(StatusEffects.JUMP_BOOST, 1, "horse", "donkey", "mule", "llama", "trader_llama", "magma_cube", "slime");
		give(StatusEffects.SPEED, 1, "fox", "ocelot", "horse", "rabbit");
		give(StatusEffects.SPEED, 0, "wolf", "cat", "camel", "donkey", "mule", "llama", "zombie_horse", "skeleton_horse");
		give(StatusEffects.STRENGTH, 2, "warden");
		give(StatusEffects.STRENGTH, 1, "iron_golem", "ravager");
		give(StatusEffects.STRENGTH, 0, "polar_bear", "hoglin", "zoglin", "vindicator", "piglin_brute", "wither_skeleton");
		give(StatusEffects.RESISTANCE, 2, "shulker");
		give(StatusEffects.RESISTANCE, 1, "iron_golem", "turtle", "armadillo", "warden");
		give(StatusEffects.RESISTANCE, 0, "ravager");

		// --- flight ---
		FLIGHT.addAll(List.of("bat", "allay", "bee", "parrot", "phantom", "vex", "ghast", "blaze", "happy_ghast"));

		// --- active abilities ---
		active("creeper", "creeper");
		active("enderman", "enderman");
		for (String s : List.of("blaze", "ghast", "magma_cube", "strider", "wither", "happy_ghast")) {
			active(s, "fire_burst");
		}
		for (String s : List.of("iron_golem", "warden", "ravager", "polar_bear", "hoglin", "zoglin", "piglin_brute",
				"vindicator", "panda")) {
			active(s, "slam");
		}
		for (String s : List.of("squid", "glow_squid")) {
			active(s, "ink");
		}
		for (String s : List.of("spider", "cave_spider", "bee", "silverfish", "endermite")) {
			active(s, "venom");
		}
		active("wither_skeleton", "withering");
		for (String s : List.of("goat", "horse", "donkey", "mule", "camel", "fox", "wolf", "ocelot", "cat", "rabbit",
				"frog", "llama", "trader_llama", "sheep", "pig", "cow")) {
			active(s, "dash");
		}
		for (String s : List.of("villager", "wandering_trader", "witch", "mooshroom", "allay", "axolotl", "turtle")) {
			active(s, "heal");
		}
	}

	private Abilities() {
	}

	private static void give(RegistryEntry<StatusEffect> effect, int amplifier, String... ids) {
		for (String id : ids) {
			EFFECTS.computeIfAbsent(id, k -> new java.util.ArrayList<>()).add(new Eff(effect, amplifier));
		}
	}

	private static void active(String id, String ability) {
		ACTIVE.put(id, ability);
	}

	public static String activeName(MorphData data) {
		return ACTIVE.getOrDefault(data.type().getPath(), "surge");
	}

	public static boolean canClimb(MorphData data) {
		return CLIMBERS.contains(data.type().getPath());
	}

	// ---------------------------------------------------------------- passives

	/** Called every 10 server ticks for every player. {@code data} may be null (not morphed). */
	public static void tickPassive(ServerPlayerEntity player, MorphData data) {
		boolean wantsFlight = false;
		if (data != null) {
			String id = data.type().getPath();
			wantsFlight = FLIGHT.contains(id);
			List<Eff> list = EFFECTS.get(id);
			if (list != null) {
				for (Eff e : list) {
					player.addStatusEffect(new StatusEffectInstance(e.effect(), EFFECT_TICKS, e.amplifier(), true, false, false));
				}
			}
		}
		syncFlight(player, wantsFlight);
	}

	/** Removes everything the old form granted. */
	public static void clear(ServerPlayerEntity player, MorphData old) {
		if (old == null) {
			return;
		}
		List<Eff> list = EFFECTS.get(old.type().getPath());
		if (list != null) {
			for (Eff e : list) {
				player.removeStatusEffect(e.effect());
			}
		}
		syncFlight(player, false);
	}

	public static void forget(ServerPlayerEntity player) {
		FLIGHT_GRANTED.remove(player.getUuid());
		COOLDOWNS.remove(player.getUuid());
	}

	private static void syncFlight(ServerPlayerEntity player, boolean want) {
		if (player.isCreative() || player.isSpectator()) {
			return;
		}
		PlayerAbilities abilities = player.getAbilities();
		if (want && !abilities.allowFlying) {
			abilities.allowFlying = true;
			FLIGHT_GRANTED.add(player.getUuid());
			player.sendAbilitiesUpdate();
		} else if (!want && FLIGHT_GRANTED.remove(player.getUuid())) {
			abilities.allowFlying = false;
			abilities.flying = false;
			player.sendAbilitiesUpdate();
		}
	}

	// ----------------------------------------------------------------- actives

	public static void use(ServerPlayerEntity player, MorphData data) {
		ServerWorld world = (ServerWorld) player.getEntityWorld();
		long now = world.getTime();
		Long ready = COOLDOWNS.get(player.getUuid());
		if (ready != null && ready > now) {
			player.sendMessage(Text.translatable("shapeshifter.recharging", (ready - now + 19) / 20), true);
			return;
		}
		COOLDOWNS.put(player.getUuid(), now + COOLDOWN_TICKS);

		switch (activeName(data)) {
			case "creeper" -> {
				world.createExplosion(player, player.getX(), player.getY() + 0.5, player.getZ(), 2.5F,
						World.ExplosionSourceType.MOB);
			}
			case "enderman" -> teleport(player, world);
			case "fire_burst" -> {
				world.spawnParticles(ParticleTypes.FLAME, player.getX(), player.getY() + 0.5, player.getZ(),
						60, 1.2, 0.4, 1.2, 0.05);
				world.playSound(null, player.getX(), player.getY(), player.getZ(),
						SoundEvents.ENTITY_BLAZE_SHOOT, SoundCategory.PLAYERS, 1.0F, 0.8F);
				for (LivingEntity e : nearby(player, world, 5.0)) {
					e.setOnFireFor(6);
				}
			}
			case "slam" -> {
				world.spawnParticles(ParticleTypes.EXPLOSION, player.getX(), player.getY() + 0.2, player.getZ(),
						3, 1.0, 0.1, 1.0, 0.0);
				world.playSound(null, player.getX(), player.getY(), player.getZ(),
						SoundEvents.ENTITY_IRON_GOLEM_ATTACK, SoundCategory.PLAYERS, 1.2F, 0.7F);
				for (LivingEntity e : nearby(player, world, 4.0)) {
					e.damage(world, world.getDamageSources().playerAttack(player), 8.0F);
					Vec3d away = e.getEntityPos().subtract(player.getEntityPos()).normalize();
					e.addVelocity(away.x * 0.9, 0.55, away.z * 0.9);
				}
			}
			case "ink" -> {
				world.spawnParticles(ParticleTypes.SQUID_INK, player.getX(), player.getY() + 0.6, player.getZ(),
						50, 0.8, 0.5, 0.8, 0.05);
				world.playSound(null, player.getX(), player.getY(), player.getZ(),
						SoundEvents.ENTITY_SQUID_SQUIRT, SoundCategory.PLAYERS, 1.0F, 1.0F);
				for (LivingEntity e : nearby(player, world, 6.0)) {
					e.addStatusEffect(new StatusEffectInstance(StatusEffects.BLINDNESS, 100));
				}
				player.addStatusEffect(new StatusEffectInstance(StatusEffects.SPEED, 60, 2));
			}
			case "venom" -> {
				world.spawnParticles(ParticleTypes.ITEM_SLIME, player.getX(), player.getY() + 0.5, player.getZ(),
						30, 0.8, 0.4, 0.8, 0.02);
				for (LivingEntity e : nearby(player, world, 4.0)) {
					e.addStatusEffect(new StatusEffectInstance(StatusEffects.POISON, 120));
				}
			}
			case "withering" -> {
				for (LivingEntity e : nearby(player, world, 4.0)) {
					e.addStatusEffect(new StatusEffectInstance(StatusEffects.WITHER, 100));
				}
			}
			case "dash" -> dash(player, 1.6, 0.25);
			case "heal" -> {
				world.spawnParticles(ParticleTypes.HEART, player.getX(), player.getY() + 1.0, player.getZ(),
						6, 0.4, 0.4, 0.4, 0.0);
				player.addStatusEffect(new StatusEffectInstance(StatusEffects.REGENERATION, 120, 1));
			}
			default -> {
				world.spawnParticles(ParticleTypes.CLOUD, player.getX(), player.getY() + 0.2, player.getZ(),
						15, 0.4, 0.1, 0.4, 0.02);
				player.addStatusEffect(new StatusEffectInstance(StatusEffects.SPEED, 80, 2));
				player.addStatusEffect(new StatusEffectInstance(StatusEffects.JUMP_BOOST, 80, 2));
			}
		}
	}

	private static List<LivingEntity> nearby(ServerPlayerEntity player, ServerWorld world, double radius) {
		Box box = player.getBoundingBox().expand(radius);
		return world.getEntitiesByClass(LivingEntity.class, box, e -> e != player && e.isAlive());
	}

	private static void teleport(ServerPlayerEntity player, ServerWorld world) {
		HitResult hit = player.raycast(32.0, 1.0F, false);
		Vec3d look = player.getRotationVec(1.0F);
		Vec3d target = hit.getPos().subtract(look.multiply(0.6));
		world.spawnParticles(ParticleTypes.PORTAL, player.getX(), player.getY() + 1.0, player.getZ(),
				40, 0.4, 0.8, 0.4, 0.3);
		player.requestTeleport(target.x, target.y, target.z);
		world.playSound(null, target.x, target.y, target.z,
				SoundEvents.ENTITY_ENDERMAN_TELEPORT, SoundCategory.PLAYERS, 1.0F, 1.0F);
		world.spawnParticles(ParticleTypes.PORTAL, target.x, target.y + 1.0, target.z, 40, 0.4, 0.8, 0.4, 0.3);
	}

	private static void dash(ServerPlayerEntity player, double strength, double up) {
		Vec3d look = player.getRotationVec(1.0F);
		Vec3d v = new Vec3d(look.x * strength, Math.max(look.y * strength, 0.0) + up, look.z * strength);
		player.setVelocity(v);
		player.networkHandler.sendPacket(new EntityVelocityUpdateS2CPacket(player));
	}
}
