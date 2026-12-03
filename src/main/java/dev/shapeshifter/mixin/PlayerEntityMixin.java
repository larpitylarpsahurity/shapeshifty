package dev.shapeshifter.mixin;

import dev.shapeshifter.MorphData;
import dev.shapeshifter.Morphs;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityDimensions;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Gives a morphed player the hitbox and eye height of the mob. */
@Mixin(PlayerEntity.class)
public abstract class PlayerEntityMixin {
	@Inject(method = "getBaseDimensions", at = @At("HEAD"), cancellable = true)
	private void shapeshifter$dimensions(EntityPose pose, CallbackInfoReturnable<EntityDimensions> cir) {
		MorphData data = Morphs.get((Entity) (Object) this);
		if (data != null && Morphs.exists(data)) {
			cir.setReturnValue(Morphs.dimensions(data));
		}
	}

	@Inject(method = "getActiveEyeHeight", at = @At("HEAD"), cancellable = true)
	private void shapeshifter$eyeHeight(EntityPose pose, EntityDimensions dimensions, CallbackInfoReturnable<Float> cir) {
		MorphData data = Morphs.get((Entity) (Object) this);
		if (data != null && Morphs.exists(data)) {
			cir.setReturnValue(dimensions.eyeHeight());
		}
	}
}
