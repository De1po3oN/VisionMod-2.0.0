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
import net.minecraft.core.component.DataComponents;
import net.minecraft.util.Unit;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Item;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundSetEquipmentPacket;
import net.minecraft.util.FormattedCharSequence;
import com.mojang.datafixers.util.Pair;
import io.netty.buffer.Unpooled;
import org.joml.Matrix4f;
import static com.visionmod.CombatModule.Setting.TAG_ARMOR;
import static com.visionmod.GuiTestInput.check;

/** Exercise the transformed game renderers, including the final item model matrices. */
final class VisionNamesAnimGameTest {
    private static final int ID = -201233;

    static void run(ClientGameTestContext c, TestSingleplayerContext world) throws Exception {
        boolean enabled = VisionModClient.enabled, hearts = VisionModClient.playerHearts;
        boolean hidden = VisionAppearance.hideEntityNames, motion = VisionAppearance.animations;
        boolean tags = CombatModule.NAMETAGS.enabled(), anim = CombatModule.ANIMATIONS.enabled();
        boolean totems = CombatModule.TOTEMS.enabled();
        int armorScale = TAG_ARMOR.value;
        boolean hiddenGui = c.computeOnClient(mc -> mc.options.hideGui);
        CameraType camera = c.computeOnClient(mc -> mc.options.getCameraType());
        int[] screen = c.computeOnClient(mc -> new int[]{mc.getWindow().getScreenWidth(),mc.getWindow().getScreenHeight(),mc.options.guiScale().get()});
        boolean target = VisionFeaturePack.enabled(2), range = VisionFeaturePack.enabled(3);
        c.getInput().resizeWindow(1280,720);
        c.runOnClient(mc -> mc.options.guiScale().set(2));
        world.getServer().runCommand("tp @p 0.5 -60 0.5 0 -4");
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
                avatar.getAttribute(Attributes.ARMOR).setBaseValue(19);
                mc.level.addEntity(avatar);
                try {
                    CombatModule.NAMETAGS.set(true);
                    TAG_ARMOR.value = 100;
                    VisionModClient.playerHearts = true;
                    List<String> labels = labels(mc, avatar);
                    check(labels.size() == 2 && labels.get(1).contains("17/20") && labels.get(1).contains("Броня 19")
                        && labels.get(1).contains("5 м"), "Missing or duplicate detailed label " + labels);
                    var state = new AvatarRenderState();
                    checkGear(mc,avatar,state);
                    var head = worn(Items.DIAMOND_HELMET, 27);
                    equip(mc,avatar,EquipmentSlot.HEAD,head);
                    checkGear(mc,avatar,state,"27");
                    equip(mc,avatar,EquipmentSlot.HEAD,worn(Items.DIAMOND_HELMET,26));
                    checkGear(mc,avatar,state,"26");
                    var unbreakable = new ItemStack(Items.DIAMOND_HELMET);
                    unbreakable.set(DataComponents.UNBREAKABLE, Unit.INSTANCE);
                    equip(mc,avatar,EquipmentSlot.HEAD,unbreakable);
                    checkGear(mc,avatar,state,"");
                    equip(mc,avatar,EquipmentSlot.HEAD,ItemStack.EMPTY);
                    checkGear(mc,avatar,state);
                    equip(mc,avatar,EquipmentSlot.HEAD,head);
                    equip(mc,avatar,EquipmentSlot.CHEST,worn(Items.NETHERITE_CHESTPLATE,417));
                    equip(mc,avatar,EquipmentSlot.LEGS,worn(Items.IRON_LEGGINGS,193));
                    equip(mc,avatar,EquipmentSlot.FEET,worn(Items.DIAMOND_BOOTS,302));
                    var normal = checkGear(mc,avatar,state,"27","417","193","302");
                    for (int percent : TAG_ARMOR.options) {
                        TAG_ARMOR.value = percent;
                        var resized = checkGear(mc,avatar,state,"27","417","193","302");
                        float scale = percent / 100f;
                        check(Math.abs(resized.iconSize / normal.iconSize - scale) < .001f
                            && Math.abs(resized.counterSize / normal.counterSize - scale) < .001f
                            && Math.abs(resized.span / normal.span - scale) < .001f
                            && Math.abs(resized.center - normal.center) < .001f,
                            "Wrong name tag gear scale or alignment at " + percent + "%: " + resized);
                    }
                    TAG_ARMOR.value = 100;
                    VisionModClient.playerHearts = false;
                    check(labels(mc, avatar).equals(labels), "NameTags requires Player Hearts");
                    VisionAppearance.hideEntityNames = true;
                    checkGear(mc,avatar,state);
                    check(labels(mc, avatar).isEmpty(), "Hide names leaked a label");
                    VisionAppearance.hideEntityNames = false;
                    avatar.setInvisible(true);
                    checkGear(mc,avatar,state);
                    check(labels(mc, avatar).stream().noneMatch(s -> s.contains("Броня")), "Invisible stats leaked");
                    avatar.setInvisible(false);
                    CombatModule.NAMETAGS.set(false);
                    checkGear(mc,avatar,state);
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
            c.runOnClient(mc -> {mc.gui.getChat().clearMessages(false);mc.getToastManager().clear();});
            VisualWorldGameTest.capture(c, "123-names");
            c.runOnClient(mc -> {
                if(!VisionFeaturePack.enabled(2))VisionFeaturePack.toggle(2);
                if(!VisionFeaturePack.enabled(3))VisionFeaturePack.toggle(3);
                var other=(RemotePlayer)mc.level.getEntity(ID);
                other.setPos(mc.player.getX(),mc.player.getY(),mc.player.getZ()+2.85);
                other.setOldPosAndRot();
                mc.player.setXRot(-3);
            });
            c.waitTicks(4);
            VisualWorldGameTest.capture(c,"144-near");
            c.runOnClient(mc -> TAG_ARMOR.value = 50);
            c.waitTicks(2);
            VisualWorldGameTest.capture(c,"149-armor-50");
            c.runOnClient(mc -> TAG_ARMOR.value = 150);
            c.waitTicks(2);
            VisualWorldGameTest.capture(c,"150-armor-150");
            c.runOnClient(mc -> {
                TAG_ARMOR.value = 100;
                var other=(RemotePlayer)mc.level.getEntity(ID);
                equip(mc,other,EquipmentSlot.CHEST,ItemStack.EMPTY);
                equip(mc,other,EquipmentSlot.HEAD,worn(Items.GOLDEN_HELMET,46));
                other.getAttribute(Attributes.ARMOR).setBaseValue(10);
            });
            c.waitTicks(3);
            VisualWorldGameTest.capture(c,"145-swap");
            if ("hud".equals(System.getenv("VISIONMOD_COMBAT_ONLY"))) {
                c.runOnClient(mc -> {
                    var other = (RemotePlayer) mc.level.getEntity(ID);
                    equip(mc, other, EquipmentSlot.HEAD, worn(Items.DIAMOND_HELMET, 27));
                    equip(mc, other, EquipmentSlot.CHEST, worn(Items.NETHERITE_CHESTPLATE, 417));
                    equip(mc, other, EquipmentSlot.MAINHAND, new ItemStack(Items.DIAMOND_SWORD));
                    other.getAttribute(Attributes.ARMOR).setBaseValue(19);
                });
                VisionHudPreviewGameTest.duel(c,world);
            }
            System.out.println("[VisionMod][NAMES_ANIM] PASS: tags, five armor scales, durability, unbreakable armor, removal, visibility, swing, equip, eat, drink, bow");
        } finally {
            c.runOnClient(mc -> {
                mc.level.removeEntity(ID, Entity.RemovalReason.DISCARDED);
                if(VisionFeaturePack.enabled(2)!=target)VisionFeaturePack.toggle(2);
                if(VisionFeaturePack.enabled(3)!=range)VisionFeaturePack.toggle(3);
                mc.options.guiScale().set(screen[2]);
                mc.options.hideGui = hiddenGui;
                mc.options.setCameraType(camera);
                VisionWarnings.clear();
                CombatModule.TOTEMS.set(totems);
                CombatModule.NAMETAGS.set(tags);
                TAG_ARMOR.value = armorScale;
                CombatModule.ANIMATIONS.set(anim);
                VisionAppearance.hideEntityNames = hidden;
                VisionAppearance.animations = motion;
                VisionModClient.playerHearts = hearts;
                VisionModClient.enabled = enabled;
            });
            c.getInput().resizeWindow(screen[0],screen[1]);
        }
    }

    static ItemStack worn(Item item, int remaining) {
        var stack = item.getDefaultInstance();
        stack.setDamageValue(stack.getMaxDamage()-remaining);
        return stack;
    }

    private static void equip(Minecraft mc, RemotePlayer avatar, EquipmentSlot slot, ItemStack stack) {
        // Use the ordinary packet codec and client listener to exercise equipment updates.
        var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), mc.level.registryAccess());
        try {
            var codec = ClientboundSetEquipmentPacket.STREAM_CODEC;
            codec.encode(buf,new ClientboundSetEquipmentPacket(avatar.getId(),List.of(Pair.of(slot,stack))));
            mc.getConnection().handleSetEquipment(codec.decode(buf));
        } finally { buf.release(); }
    }

    private record GearLayout(float iconSize, float counterSize, float span, float center) {}

    private static GearLayout checkGear(Minecraft mc, RemotePlayer avatar, AvatarRenderState state, String... expected)
            throws ReflectiveOperationException {
        var renderer = mc.getEntityRenderDispatcher().getRenderer(avatar);
        renderer.getClass().getMethod("extractRenderState",Avatar.class,AvatarRenderState.class,float.class)
            .invoke(renderer,avatar,state,1f);
        var submit = renderer.getClass().getDeclaredMethod("submitNameTag",AvatarRenderState.class,
            PoseStack.class,SubmitNodeCollector.class,CameraRenderState.class);
        submit.setAccessible(true);
        var matrix = new PoseStack();
        var icons = new ArrayList<Matrix4f>();
        var text = new ArrayList<Matrix4f>();
        var values = new ArrayList<String>();
        submit.invoke(renderer,state,matrix,collector(new ArrayList<>(),icons,values,text),new CameraRenderState());
        // An empty string stands for an icon without a durability counter.
        var counters = List.of(expected).stream().filter(n -> !n.isEmpty()).toList();
        check(values.equals(counters) && icons.size() == expected.length,
            "Armor icons " + icons.size() + " with durability " + values + ", expected " + List.of(expected));
        check(matrix.last().pose().equals(new Matrix4f()),"Unbalanced name tag transforms");
        if (text.isEmpty()) return null;
        float left = text.getFirst().m30(), right = text.getLast().m30();
        return new GearLayout(icons.getFirst().getScale(new org.joml.Vector3f()).x,
            text.getFirst().getScale(new org.joml.Vector3f()).x, right-left, (right+left)/2);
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
        return collector(labels,matrices,new ArrayList<>(),new ArrayList<>());
    }

    private static SubmitNodeCollector collector(List<String> labels, List<Matrix4f> matrices,
                                                  List<String> values, List<Matrix4f> text) {
        return (SubmitNodeCollector) Proxy.newProxyInstance(SubmitNodeCollector.class.getClassLoader(),
            new Class<?>[]{SubmitNodeCollector.class}, (proxy, method, args) -> {
                if (method.getName().equals("order")) return proxy;
                if (method.getName().equals("submitNameTag")) labels.add(((Component)args[3]).getString());
                if (method.getName().equals("submitText")) {
                    text.add(new Matrix4f(((PoseStack)args[0]).last().pose()));
                    var value = new StringBuilder();
                    ((FormattedCharSequence)args[3]).accept((idx,style,cp) -> {value.appendCodePoint(cp);return true;});
                    values.add(value.toString());
                }
                if (method.getName().equals("submitItem")) matrices.add(new Matrix4f(((PoseStack)args[0]).last().pose()));
                return null;
            });
    }
}
