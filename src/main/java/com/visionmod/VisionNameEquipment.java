package com.visionmod;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** Resolved models and text for a single avatar render state. Never retains the player. */
public final class VisionNameEquipment {
    private static final EquipmentSlot[] SLOTS = {
        EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };

    private static final class Piece {
        final ItemStackRenderState model = new ItemStackRenderState();
        FormattedCharSequence text;
        int color, width, left = -1;
        void read(Minecraft mc, Player owner, ItemStack stack) {
            mc.getItemModelResolver().updateForLiving(model, stack, ItemDisplayContext.GUI, owner);
            int remaining = stack.isDamageableItem() ? Math.max(0, stack.getMaxDamage()-stack.getDamageValue()) : -1;
            if (left != remaining) {
                left = remaining;
                text = left < 0 ? null : Component.literal(Integer.toString(left)).getVisualOrderText();
                width = text == null ? 0 : mc.font.width(text);
            }
            color = VisionWarnings.lowDurability(stack, CombatModule.armorThreshold()) ? 0xFFFF9785 : 0xFFE4ECF6;
        }
    }

    private final Piece[] pieces = new Piece[SLOTS.length];
    private int count;

    public void read(Player player) {
        Minecraft mc = Minecraft.getInstance();
        count = 0;
        for (var slot : SLOTS) {
            ItemStack stack = player.getItemBySlot(slot);
            if (stack.isEmpty()) continue;
            if (pieces[count] == null) pieces[count] = new Piece();
            pieces[count++].read(mc, player, stack);
        }
    }

    public void submit(PoseStack pose, SubmitNodeCollector queue, CameraRenderState camera, Vec3 anchor, int offset) {
        if (count == 0) return;
        // Match NameTagFeatureRenderer's billboard transform. Keep the models and
        // values depth-tested in the world, immediately above the statistics line.
        pose.pushPose();
        pose.translate(anchor.x, anchor.y + .5, anchor.z);
        pose.mulPose(camera.orientation);
        pose.scale(.025f, -.025f, .025f);
        // Anchor the entire row just above the stats. Keep the name offset and
        // two-pixel gap independent of the size of the icons and their counters.
        pose.translate(0, offset - 2, 0);
        float size = CombatModule.Setting.TAG_ARMOR.value / 100f;
        pose.scale(size, size, size);
        pose.translate((1-count)*11f, 0, 0);
        for (int i=0; i<count; i++) {
            var piece = pieces[i];
            pose.pushPose();
            pose.translate(i*22, -18, 0);
            pose.scale(17, -17, 17);
            piece.model.submit(pose, queue, VisionGeometry.FULL_BRIGHT, VisionGeometry.NO_OVERLAY, 0);
            pose.popPose();
            if (piece.text != null) {
                float scale = Math.min(.9f, 20f/Math.max(1,piece.width));
                pose.pushPose();
                pose.translate(i*22, -8, 0);
                pose.scale(scale,scale,scale);
                queue.submitText(pose, -piece.width*.5f, 0, piece.text, true, Font.DisplayMode.NORMAL,
                    VisionGeometry.FULL_BRIGHT, piece.color, 0, 0);
                pose.popPose();
            }
        }
        pose.popPose();
    }
}
