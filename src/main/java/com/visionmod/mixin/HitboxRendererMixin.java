package com.visionmod.mixin;

import com.visionmod.VisionFilter;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.debug.DebugRenderer;
import net.minecraft.client.renderer.debug.EntityHitboxDebugRenderer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(DebugRenderer.class)
abstract class HitboxRendererMixin {
    @Shadow @Final private List<DebugRenderer.SimpleDebugRenderer> renderers;

    @Inject(method="refreshRendererList",at=@At("TAIL"))
    private void visionmod$hitboxes(CallbackInfo ci){
        // F3+B already installs this renderer. Never draw twice or change the debug profile.
        if(renderers.stream().anyMatch(EntityHitboxDebugRenderer.class::isInstance))return;
        var mc=Minecraft.getInstance();
        var boxes=new EntityHitboxDebugRenderer(mc);
        renderers.add((x,y,z,values,frustum,partial)->{
            if(VisionFilter.HITBOXES.active() && !mc.showOnlyReducedInfo())
                boxes.emitGizmos(x,y,z,values,frustum,partial);
        });
    }
}
