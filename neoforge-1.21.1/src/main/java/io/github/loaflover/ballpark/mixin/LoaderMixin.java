package io.github.loaflover.ballpark.mixin;

import dev.ryanhcode.sable.physics.config.block_properties.PhysicsBlockPropertiesDefinitionLoader;
import io.github.loaflover.ballpark.Ballpark;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Sable has just given every block the weights people chose; fill in the rest. */
@Mixin(value = PhysicsBlockPropertiesDefinitionLoader.class, remap = false)
public abstract class LoaderMixin {
    @Inject(method = "applyAll", at = @At("TAIL"))
    private void ballpark$fillGaps(CallbackInfo ci) {
        Ballpark.fillGaps((PhysicsBlockPropertiesDefinitionLoader) (Object) this);
    }
}
