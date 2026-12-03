package dev.shapeshifter.mixin.client;

import dev.shapeshifter.client.MorphClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.entity.EntityRenderManager;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * The whole "render the player as a mob" trick: right before a render state is built for an entity,
 * a morphed player is swapped for a client-side display mob that mirrors the player's movement.
 * From there vanilla renders it exactly like a real mob: model, animations, variants, layers.
 */
@Mixin(EntityRenderManager.class)
public abstract class EntityRenderManagerMixin {
	@ModifyVariable(method = "getAndUpdateRenderState", at = @At("HEAD"), argsOnly = true)
	private Entity shapeshifter$swapMorphedPlayer(Entity entity, float tickProgress) {
		if (entity instanceof AbstractClientPlayerEntity player) {
			Entity display = MorphClient.displayFor(player, tickProgress);
			if (display != null) {
				return display;
			}
		}
		return entity;
	}
}
