package dev.shapeshifter.mixin;

import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Lets the client set "is in water" on the display mob so fish swim instead of flopping. */
@Mixin(Entity.class)
public interface EntityAccessor {
	@Accessor("touchingWater")
	void shapeshifter$setTouchingWater(boolean value);
}
