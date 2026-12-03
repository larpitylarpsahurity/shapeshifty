package dev.shapeshifter;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.command.CommandSource;
import net.minecraft.command.argument.IdentifierArgumentType;
import net.minecraft.entity.EntityType;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.Registries;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class Shapeshifter implements ModInitializer {
	public static final String MOD_ID = "shapeshifter";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	/** Length of the transformation, in ticks. The client uses the same number for the model animation. */
	public static final int ANIM_TICKS = 24;
	private static final int MORPH_COOLDOWN = 30;

	private record Anim(ServerPlayerEntity player, long start) {
	}

	private static final List<Anim> ANIMS = new ArrayList<>();
	private static final Map<UUID, Long> LAST_MORPH = new HashMap<>();

	@Override
	public void onInitialize() {
		ModAttachments.init();

		PayloadTypeRegistry.playC2S().register(Payloads.MorphRequest.ID, Payloads.MorphRequest.CODEC);
		PayloadTypeRegistry.playC2S().register(Payloads.Unmorph.ID, Payloads.Unmorph.CODEC);
		PayloadTypeRegistry.playC2S().register(Payloads.UseAbility.ID, Payloads.UseAbility.CODEC);

		ServerPlayNetworking.registerGlobalReceiver(Payloads.MorphRequest.ID, (payload, ctx) ->
				tryMorph(ctx.player(), payload.type(), payload.variant()));
		ServerPlayNetworking.registerGlobalReceiver(Payloads.Unmorph.ID, (payload, ctx) ->
				setMorph(ctx.player(), null));
		ServerPlayNetworking.registerGlobalReceiver(Payloads.UseAbility.ID, (payload, ctx) -> {
			MorphData data = Morphs.get(ctx.player());
			if (data != null && Morphs.exists(data)) {
				Abilities.use(ctx.player(), data);
			}
		});

		// Kill a mob -> unlock its form.
		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
			if (source.getAttacker() instanceof ServerPlayerEntity killer && Morphs.isMorphable(entity.getType())) {
				unlock(killer, Registries.ENTITY_TYPE.getId(entity.getType()), true);
			}
		});

		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> handler.player.calculateDimensions());
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
			Abilities.forget(handler.player);
			LAST_MORPH.remove(handler.player.getUuid());
		});

		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (server.getTicks() % 10 == 0) {
				for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
					MorphData data = Morphs.get(p);
					Abilities.tickPassive(p, data != null && Morphs.exists(data) ? data : null);
				}
			}
			tickAnimations();
		});

		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
				dispatcher.register(CommandManager.literal("shapeshift")
						.then(CommandManager.literal("morph")
								.then(CommandManager.argument("mob", IdentifierArgumentType.identifier())
										.suggests((c, b) -> CommandSource.suggestIdentifiers(Morphs.morphableIds(), b))
										.executes(c -> morphCommand(c.getSource().getPlayerOrThrow(),
												IdentifierArgumentType.getIdentifier(c, "mob"), 0, false))
										.then(CommandManager.argument("style", IntegerArgumentType.integer(0, 255))
												.executes(c -> morphCommand(c.getSource().getPlayerOrThrow(),
														IdentifierArgumentType.getIdentifier(c, "mob"),
														IntegerArgumentType.getInteger(c, "style"), false))
												.then(CommandManager.argument("baby", BoolArgumentType.bool())
														.executes(c -> morphCommand(c.getSource().getPlayerOrThrow(),
																IdentifierArgumentType.getIdentifier(c, "mob"),
																IntegerArgumentType.getInteger(c, "style"),
																BoolArgumentType.getBool(c, "baby")))))))
						.then(CommandManager.literal("human").executes(c -> {
							setMorph(c.getSource().getPlayerOrThrow(), null);
							return 1;
						}))
						.then(CommandManager.literal("unlockall").executes(c -> {
							ServerPlayerEntity p = c.getSource().getPlayerOrThrow();
							if (!p.isCreative()) {
								p.sendMessage(Text.translatable("shapeshifter.creative_only"), false);
								return 0;
							}
							Morphs.morphableIds().forEach(id -> unlock(p, id, false));
							p.sendMessage(Text.translatable("shapeshifter.unlocked_all"), false);
							return 1;
						}))));
	}

	// ------------------------------------------------------------------ unlocking

	public static void unlock(ServerPlayerEntity player, Identifier id, boolean announce) {
		List<Identifier> current = player.getAttachedOrElse(ModAttachments.UNLOCKED, List.of());
		if (current.contains(id)) {
			return;
		}
		List<Identifier> next = new ArrayList<>(current);
		next.add(id);
		player.setAttached(ModAttachments.UNLOCKED, List.copyOf(next));
		if (announce) {
			player.sendMessage(Text.translatable("shapeshifter.unlocked", Morphs.name(id)), true);
		}
	}

	// -------------------------------------------------------------------- morphing

	private static int morphCommand(ServerPlayerEntity p, Identifier id, int style, boolean baby) {
		return tryMorph(p, id, style | (baby ? MorphData.BABY_FLAG : 0)) ? 1 : 0;
	}

	/** Validates a request (from the menu or a command) and applies it. */
	public static boolean tryMorph(ServerPlayerEntity player, Identifier id, int rawVariant) {
		if (!Registries.ENTITY_TYPE.containsId(id)) {
			return false;
		}
		EntityType<?> type = Registries.ENTITY_TYPE.get(id);
		if (!Morphs.isMorphable(type)) {
			return false;
		}
		boolean unlocked = player.getAttachedOrElse(ModAttachments.UNLOCKED, List.of()).contains(id);
		if (!unlocked && !player.isCreative()) {
			player.sendMessage(Text.translatable("shapeshifter.locked", Morphs.name(id)), true);
			return false;
		}

		ServerWorld world = (ServerWorld) player.getEntityWorld();
		long now = world.getTime();
		Long last = LAST_MORPH.get(player.getUuid());
		if (last != null && now - last < MORPH_COOLDOWN) {
			return false;
		}

		// Sanitise the variant: valid style index, baby only where a baby form exists.
		int style = rawVariant & 0xFF;
		if (style >= Variants.styleCount(type)) {
			style = 0;
		}
		boolean baby = (rawVariant & MorphData.BABY_FLAG) != 0 && Variants.supportsBaby(type, world);
		MorphData data = new MorphData(id, style | (baby ? MorphData.BABY_FLAG : 0));

		setMorph(player, data);
		LAST_MORPH.put(player.getUuid(), now);
		player.sendMessage(Text.translatable("shapeshifter.now",
				Morphs.name(id), Text.translatable("shapeshifter.ability." + Abilities.activeName(data))), true);
		return true;
	}

	/** Applies a morph (or null = back to human), with sound and the particle animation. */
	public static void setMorph(ServerPlayerEntity player, MorphData data) {
		MorphData old = Morphs.get(player);
		if (Objects.equals(old, data)) {
			return;
		}
		Abilities.clear(player, old);
		if (data == null) {
			player.removeAttached(ModAttachments.MORPH);
		} else {
			player.setAttached(ModAttachments.MORPH, data);
		}
		player.calculateDimensions();

		ServerWorld world = (ServerWorld) player.getEntityWorld();
		world.playSound(null, player.getX(), player.getY(), player.getZ(),
				SoundEvents.ENTITY_ILLUSIONER_MIRROR_MOVE, SoundCategory.PLAYERS, 1.0F, 1.2F);
		ANIMS.removeIf(a -> a.player() == player);
		ANIMS.add(new Anim(player, world.getTime()));
	}

	/** Spiral of sparks that closes in, then a burst of smoke at the moment the model swaps. */
	private static void tickAnimations() {
		Iterator<Anim> it = ANIMS.iterator();
		while (it.hasNext()) {
			Anim a = it.next();
			ServerPlayerEntity p = a.player();
			if (p.isRemoved()) {
				it.remove();
				continue;
			}
			ServerWorld world = (ServerWorld) p.getEntityWorld();
			int t = (int) (world.getTime() - a.start());
			if (t >= ANIM_TICKS) {
				it.remove();
				continue;
			}
			double height = Math.max(p.getHeight(), 0.6);
			double radius = Math.max(p.getWidth(), 0.5) * 1.2 * (1.0 - t / (double) ANIM_TICKS) + 0.2;
			for (int i = 0; i < 3; i++) {
				double angle = t * 0.7 + i * (Math.PI * 2.0 / 3.0);
				double y = p.getY() + height * (t / (double) ANIM_TICKS);
				world.spawnParticles(ParticleTypes.END_ROD,
						p.getX() + Math.cos(angle) * radius, y, p.getZ() + Math.sin(angle) * radius,
						1, 0.0, 0.0, 0.0, 0.0);
			}
			if (t == 9) {
				world.spawnParticles(ParticleTypes.POOF, p.getX(), p.getY() + height * 0.5, p.getZ(),
						40, p.getWidth() * 0.5, height * 0.4, p.getWidth() * 0.5, 0.05);
				world.spawnParticles(ParticleTypes.CLOUD, p.getX(), p.getY() + height * 0.5, p.getZ(),
						20, p.getWidth() * 0.4, height * 0.3, p.getWidth() * 0.4, 0.08);
				world.playSound(null, p.getX(), p.getY(), p.getZ(),
						SoundEvents.ENTITY_ENDERMAN_TELEPORT, SoundCategory.PLAYERS, 0.6F, 1.5F);
			}
		}
	}
}
