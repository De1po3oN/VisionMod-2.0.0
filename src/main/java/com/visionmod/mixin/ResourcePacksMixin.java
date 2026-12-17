package com.visionmod.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.visionmod.VisionPacks;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.repository.PackRepository;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
abstract class ResourcePacksMixin {
    @WrapOperation(method={"<init>","reloadResourcePacks(ZLnet/minecraft/client/Minecraft$GameLoadCookie;)Ljava/util/concurrent/CompletableFuture;"},
        at=@At(value="INVOKE",target="Lnet/minecraft/server/packs/repository/PackRepository;openAllSelected()Ljava/util/List;"),require=2)
    private List<PackResources> visionmod$mix(PackRepository repo,Operation<List<PackResources>> original){
        return VisionPacks.open(repo,original.call(repo));
    }
    @Inject(method="rollbackResourcePacks",at=@At("HEAD"))
    private void visionmod$resetMix(CallbackInfo ci){VisionPacks.onLoadFailure();}
}
