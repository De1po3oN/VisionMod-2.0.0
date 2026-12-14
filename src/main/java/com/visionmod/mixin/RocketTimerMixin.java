package com.visionmod.mixin;

import com.visionmod.VisionRocketTimer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FireworkRocketEntity.class)
public abstract class RocketTimerMixin {
    @Shadow private LivingEntity attachedToEntity;
    @Shadow private int life;
    @Shadow private int lifetime;

    @Inject(method="tick", at=@At("TAIL"))
    private void visionmod$rocketTime(CallbackInfo ci) {
        var rocket=(FireworkRocketEntity)(Object)this;
        if (attachedToEntity!=null || !rocket.isShotAtAngle())
            VisionRocketTimer.observe(rocket,attachedToEntity,life,lifetime);
    }
}
