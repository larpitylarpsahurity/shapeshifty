package dev.shapeshifter.mixin;

import dev.shapeshifter.Abilities;
import dev.shapeshifter.MorphData;
import dev.shapeshifter.Morphs;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Spider forms climb any wall they are pushing against. */
@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {
	@Inject(method = "isClimbing", at = @At("HEAD"), cancellable = true)
	private void shapeshifter$spiderClimb(CallbackInfoReturnable<Boolean> cir) {
		LivingEntity self = (LivingEntity) (Object) this;
		if (self instanceof PlayerEntity player && player.horizontalCollision) {
			MorphData data = Morphs.get(player);
			if (data != null && Abilities.canClimb(data)) {
				cir.setReturnValue(true);
			}
		}
	}
}
