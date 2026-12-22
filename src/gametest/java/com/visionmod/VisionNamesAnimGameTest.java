package com.visionmod;

import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.vertex.PoseStack;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.joml.Matrix4f;
import static com.visionmod.GuiTestInput.check;

/** Exercise the transformed game renderers, including the final item model matrices. */
final class VisionNamesAnimGameTest {
    private static final int ID = -201233;

    static void run(ClientGameTestContext c, TestSingleplayerContext world) throws Exception {
        boolean enabled = VisionModClient.enabled, hearts = VisionModClient.playerHearts;
        boolean hidden = VisionAppearance.hideEntityNames, motion = VisionAppearance.animations;
        boolean tags = CombatModule.NAMETAGS.enabled(), anim = CombatModule.ANIMATIONS.enabled();
        boolean totems = CombatModule.TOTEMS.enabled();
        boolean hiddenGui = c.computeOnClient(mc -> mc.options.hideGui);
        CameraType camera = c.computeOnClient(mc -> mc.options.getCameraType());
        world.getServer().runCommand("tp @p 0.5 -60 0.5 0 0");
        c.waitTicks(6);
        try {
            c.runOnClient(mc -> {
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                mc.options.hideGui = false;
                mc.gui.getChat().clearMessages(false);
                VisionAppearance.hideEntityNames = false;
                VisionAppearance.animations = VisionModClient.enabled = true;
                var avatar = new RemotePlayer(mc.level, new GameProfile(UUID.randomUUID(), "VisionPvP"));
                avatar.setId(ID);
                avatar.setPos(mc.player.getX(), mc.player.getY(), mc.player.getZ() + 5);
                avatar.setYRot(180);
                avatar.setYHeadRot(180);
                avatar.setHealth(17);
                avatar.getAttribute(Attributes.ARMOR).setBaseValue(12);
                mc.level.addEntity(avatar);
                try {
                    CombatModule.NAMETAGS.set(true);
                    VisionModClient.playerHearts = true;
                    List<String> labels = labels(mc, avatar);
                    check(labels.size() == 2 && labels.get(1).contains("17/20") && labels.get(1).contains("Броня 12")
                        && labels.get(1).contains("5 м"), "Missing or duplicate detailed label " + labels);
                    VisionModClient.playerHearts = false;
                    check(labels(mc, avatar).equals(labels), "NameTags requires Player Hearts");
                    VisionAppearance.hideEntityNames = true;
                    check(labels(mc, avatar).isEmpty(), "Hide names leaked a label");
                    VisionAppearance.hideEntityNames = false;
                    avatar.setInvisible(true);
                    check(labels(mc, avatar).stream().noneMatch(s -> s.contains("Броня")), "Invisible stats leaked");
                    avatar.setInvisible(false);
                    CombatModule.NAMETAGS.set(false);
                    check(labels(mc, avatar).size() == 1, "Extra label while disabled");
                    CombatModule.NAMETAGS.set(true);
                    CombatModule.TOTEMS.set(true);
                    VisionWarnings.popped(mc, avatar);
                    check(labels(mc, avatar).get(1).contains("Тотемы 1"), "Missing pop in detailed label");
                    CombatModule.TOTEMS.set(false);
                    check(labels(mc, avatar).equals(labels), "Disabled pop count still visible");
                    CombatModule.TOTEMS.set(true);
                    checkPose(mc, new ItemStack(Items.DIAMOND_SWORD), .23f, 0, false);
                    checkPose(mc, new ItemStack(Items.STONE), 0, .28f, false);
                    checkPose(mc, new ItemStack(Items.APPLE), 0, 0, true);
                    checkPose(mc, new ItemStack(Items.POTION), 0, 0, true);
                    checkPose(mc, new ItemStack(Items.BOW), 0, 0, true);
                } catch (ReflectiveOperationException e) {
                    throw new AssertionError(e);
                }
            });
            c.waitTicks(4);
            VisualWorldGameTest.capture(c, "123-names");
            System.out.println("[VisionMod][NAMES_ANIM] PASS: tags, visibility, swing, equip, eat, drink, bow");
        } finally {
            c.runOnClient(mc -> {
                mc.level.removeEntity(ID, Entity.RemovalReason.DISCARDED);
                mc.options.hideGui = hiddenGui;
                mc.options.setCameraType(camera);
                VisionWarnings.clear();
                CombatModule.TOTEMS.set(totems);
                CombatModule.NAMETAGS.set(tags);
                CombatModule.ANIMATIONS.set(anim);
                VisionAppearance.hideEntityNames = hidden;
                VisionAppearance.animations = motion;
                VisionModClient.playerHearts = hearts;
                VisionModClient.enabled = enabled;
            });
        }
    }

    private static List<String> labels(Minecraft mc, RemotePlayer avatar) throws ReflectiveOperationException {
        var renderer = mc.getEntityRenderDispatcher().getRenderer(avatar);
        var state = new AvatarRenderState();
        renderer.getClass().getMethod("extractRenderState", Avatar.class, AvatarRenderState.class, float.class)
            .invoke(renderer, avatar, state, 1f);
        var labels = new ArrayList<String>();
        var submit = renderer.getClass().getDeclaredMethod("submitNameTag", AvatarRenderState.class,
            PoseStack.class, SubmitNodeCollector.class, CameraRenderState.class);
        submit.setAccessible(true);
        submit.invoke(renderer, state, new PoseStack(), collector(labels, new ArrayList<>()), new CameraRenderState());
        return labels;
    }

    private static void checkPose(Minecraft mc, ItemStack stack, float swing, float equip, boolean using)
            throws ReflectiveOperationException {
        var subject = new RemotePlayer(mc.level, mc.player.getGameProfile()) {
            @Override public boolean isUsingItem() { return using; }
            @Override public InteractionHand getUsedItemHand() { return InteractionHand.MAIN_HAND; }
            @Override public ItemStack getUseItem() { return using ? stack : ItemStack.EMPTY; }
            @Override public int getUseItemRemainingTicks() { return using ? stack.getUseDuration(this) - 10 : 0; }
            @Override public int getTicksUsingItem() { return using ? 10 : 0; }
        };
        var render = ItemInHandRenderer.class.getDeclaredMethod("renderArmWithItem", AbstractClientPlayer.class,
            float.class, float.class, InteractionHand.class, float.class, ItemStack.class, float.class,
            PoseStack.class, SubmitNodeCollector.class, int.class);
        render.setAccessible(true);
        var results = new ArrayList<Matrix4f>();
        for (int pass = 0; pass < 3; pass++) {
            CombatModule.ANIMATIONS.set(pass != 0);
            VisionAppearance.animations = pass != 1;
            var matrices = new ArrayList<Matrix4f>();
            var pose = new PoseStack();
            render.invoke(mc.gameRenderer.itemInHandRenderer, subject, .5f, 0f, InteractionHand.MAIN_HAND, swing,
                stack, equip, pose, collector(new ArrayList<>(), matrices), 0);
            check(!matrices.isEmpty() && pose.last().pose().equals(new Matrix4f()), "Missing or unbalanced item " + stack);
            results.add(matrices.getFirst());
        }
        check((swing > 0 && VisionMotionEffects.selected(0) || results.get(0).equals(results.get(1)))
                && !results.get(0).equals(results.get(2)),
            "Incorrect animation toggle for " + stack);
    }

    private static SubmitNodeCollector collector(List<String> labels, List<Matrix4f> matrices) {
        return (SubmitNodeCollector) Proxy.newProxyInstance(SubmitNodeCollector.class.getClassLoader(),
            new Class<?>[]{SubmitNodeCollector.class}, (proxy, method, args) -> {
                if (method.getName().equals("order")) return proxy;
                if (method.getName().equals("submitNameTag")) labels.add(((Component)args[3]).getString());
                if (method.getName().equals("submitItem")) matrices.add(new Matrix4f(((PoseStack)args[0]).last().pose()));
                return null;
            });
    }
}
