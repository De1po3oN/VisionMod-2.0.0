package com.visionmod.mixin;

import com.visionmod.OreHighlight;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientLevel.class)
public abstract class OreBlockUpdateMixin {
    @Inject(method = "sendBlockUpdated", at = @At("TAIL"), require = 1)
    private void visionmod$refreshOre(BlockPos pos, BlockState previous, BlockState current, int flags, CallbackInfo ci) {
        if (previous != current) OreHighlight.blockChanged((ClientLevel)(Object)this, pos);
    }
}
