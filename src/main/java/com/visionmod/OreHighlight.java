package com.visionmod;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.ShapeRenderer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.BitSet;

/** Incrementally index exposed ore. Scanning is budgeted independently from coverage. */
public final class OreHighlight {
    private static final VoxelShape OUTLINE = Shapes.box(-.012, -.012, -.012, 1.012, 1.012, 1.012);
    private static final Direction[] FACES = Direction.values();
    private static final int SECTION_SIZE = 16 * 16 * 16;
    private static final int RESCAN_TICKS = 40;
    // Local section reads are cheaper than looking up a world block and its neighbors.
    private static final int SECTION_READS_PER_CHECK = 64;
    private static final Map<Long, SectionScan> SECTIONS = new HashMap<>();
    private static final List<SectionScan> PENDING = new ArrayList<>();
    private static final BlockPos.MutableBlockPos POSITION = new BlockPos.MutableBlockPos();
    private static final BlockPos.MutableBlockPos NEIGHBOR = new BlockPos.MutableBlockPos();
    private static ClientLevel level;
    private static int tick;

    private OreHighlight() {}

    public static void init() {
        ClientTickEvents.END_CLIENT_TICK.register(OreHighlight::tick);
        WorldRenderEvents.AFTER_ENTITIES.register(context -> {
            VisionPerformance.observeFrame();
            if (!VisionModClient.isOreEnabled() || SECTIONS.isEmpty() ||
                context.consumers() == null || context.matrices() == null) return;
            Minecraft client = Minecraft.getInstance();
            if (client.level == null || client.level != level || client.player == null) return;

            BlockPos center = client.player.blockPosition();
            int radius = VisionPerformance.oreRadius;
            var view = client.gameRenderer.getMainCamera();
            Vec3 camera = view.position();
            Vec3 forward = Vec3.directionFromRotation(view.xRot(), view.yRot());
            VertexConsumer lines = context.consumers().getBuffer(RenderTypes.lines());
            for (SectionScan scan : SECTIONS.values()) {
                if (scan.exposedOres.isEmpty()) continue;
                // A section fits inside a sphere of radius 8*sqrt(3). Cull only wholly behind the eye.
                double ahead = (scan.x + 8 - camera.x) * forward.x + (scan.y + 8 - camera.y) * forward.y
                    + (scan.z + 8 - camera.z) * forward.z;
                if (ahead < -14 || !level.hasChunkAt(POSITION.set(scan.x, scan.y, scan.z))) continue;
                for (int bit = scan.exposedOres.nextSetBit(0); bit >= 0; bit = scan.exposedOres.nextSetBit(bit+1)) {
                    scan.position(bit, POSITION);
                    if (!inRange(center, POSITION, radius)) continue;
                    Block block = scan.section.getBlockState(bit & 15, bit >> 8, (bit >> 4) & 15).getBlock();
                    if (OreSelection.enabled(block)) {
                        ShapeRenderer.renderShape(context.matrices(), lines, OUTLINE,
                            POSITION.getX() - camera.x, POSITION.getY() - camera.y, POSITION.getZ() - camera.z,
                            OreColors.colorFor(block), 2.75F);
                    }
                }
            }
        });
    }

    private static void tick(Minecraft client) {
        if (client.level != level || client.player == null || !VisionModClient.isOreEnabled()) reset();
        if (client.level == null || client.player == null || !VisionModClient.isOreEnabled()) return;
        level = client.level;
        tick++;

        int radius = VisionPerformance.oreRadius;
        BlockPos center = client.player.blockPosition();
        collectSections(center, radius);
        PENDING.sort(Comparator.comparingInt((SectionScan scan) -> scan.refreshAt)
            .thenComparingInt(scan -> scan.distanceTo(center)));
        int budget = VisionPerformance.effectiveChecksPerTick() * SECTION_READS_PER_CHECK;
        int remainingSections = VisionPerformance.effectiveSectionBudget();
        for (SectionScan scan : PENDING) {
            if (budget <= 0 || remainingSections-- <= 0) break;
            budget -= scan.read(budget);
        }
    }

    private static void collectSections(BlockPos center, int radius) {
        PENDING.clear();
        int minSectionX = SectionPos.blockToSectionCoord(center.getX() - radius);
        int maxSectionX = SectionPos.blockToSectionCoord(center.getX() + radius);
        int minSectionZ = SectionPos.blockToSectionCoord(center.getZ() - radius);
        int maxSectionZ = SectionPos.blockToSectionCoord(center.getZ() + radius);
        int minSectionY = SectionPos.blockToSectionCoord(center.getY() - radius);
        int maxSectionY = SectionPos.blockToSectionCoord(center.getY() + radius);

        for (int x = minSectionX; x <= maxSectionX; x++) {
            for (int z = minSectionZ; z <= maxSectionZ; z++) {
                var chunk = level.getChunkSource().getChunk(x, z, ChunkStatus.FULL, false);
                if (chunk == null) continue;
                var chunkSections = chunk.getSections();
                for (int y = minSectionY; y <= maxSectionY; y++) {
                    int index = level.getSectionIndex(y * 16);
                    if (index < 0 || index >= chunkSections.length) continue;

                    long key = SectionPos.asLong(x, y, z);
                    LevelChunkSection section = chunkSections[index];
                    if (section.hasOnlyAir()) continue;
                    SectionScan scan = SECTIONS.get(key);
                    if (scan == null || scan.section != section) {
                        scan = new SectionScan(x * 16, y * 16, z * 16, section);
                        SECTIONS.put(key, scan);
                    }
                    scan.seenAt = tick;
                    if (scan.refreshAt <= tick) PENDING.add(scan);
                }
            }
        }
        SECTIONS.values().removeIf(scan -> scan.seenAt != tick);
    }

    /** New ore and newly uncovered neighbors can be drawn before the next background scan. */
    public static void blockChanged(ClientLevel changedLevel, BlockPos pos) {
        if (level != changedLevel || !VisionModClient.isOreEnabled()) return;
        refreshBlock(pos);
        for (Direction face : FACES) refreshBlock(POSITION.setWithOffset(pos, face));
    }

    private static void refreshBlock(BlockPos pos) {
        SectionScan scan = SECTIONS.get(SectionPos.asLong(pos));
        if (scan != null) {
            int bit = (pos.getX() & 15) | ((pos.getZ() & 15) << 4) | ((pos.getY() & 15) << 8);
            scan.refresh(bit, pos);
        }
    }

    static boolean outlined(BlockPos pos) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || level == null || !VisionModClient.isOreEnabled()
            || !inRange(client.player.blockPosition(), pos, VisionPerformance.oreRadius)) return false;
        SectionScan scan = SECTIONS.get(SectionPos.asLong(pos));
        int bit = (pos.getX() & 15) | ((pos.getZ() & 15) << 4) | ((pos.getY() & 15) << 8);
        return scan != null && scan.exposedOres.get(bit) && OreSelection.enabled(level.getBlockState(pos).getBlock());
    }

    private static boolean inRange(BlockPos center, BlockPos pos, int radius) {
        return Math.abs(pos.getX() - center.getX()) <= radius &&
            Math.abs(pos.getZ() - center.getZ()) <= radius &&
            Math.abs(pos.getY() - center.getY()) <= radius;
    }

    private static boolean exposed(ClientLevel level, BlockPos pos, BlockPos.MutableBlockPos neighbor) {
        for (Direction face : FACES) {
            if (!level.getBlockState(neighbor.setWithOffset(pos, face)).isSolidRender()) return true;
        }
        return false;
    }

    private static void reset() {
        level = null;
        tick = 0;
        SECTIONS.clear();
        PENDING.clear();
    }

    private static final class SectionScan {
        private final int x, y, z;
        private final LevelChunkSection section;
        private final BitSet exposedOres = new BitSet();
        private int cursor;
        private int refreshAt;
        private int seenAt;

        private SectionScan(int x, int y, int z, LevelChunkSection section) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.section = section;
        }

        private int distanceTo(BlockPos center) {
            int dx = center.getX() - Math.clamp(center.getX(), x, x + 15);
            int dy = center.getY() - Math.clamp(center.getY(), y, y + 15);
            int dz = center.getZ() - Math.clamp(center.getZ(), z, z + 15);
            return dx * dx + dy * dy + dz * dz;
        }

        private void position(int bit, BlockPos.MutableBlockPos pos) {
            pos.set(x + (bit & 15), y + (bit >> 8), z + ((bit >> 4) & 15));
        }

        private void refresh(int bit, BlockPos pos) {
            Block block = section.getBlockState(bit & 15, bit >> 8, (bit >> 4) & 15).getBlock();
            exposedOres.set(bit, OreSelection.index(block) >= 0 && exposed(level, pos, NEIGHBOR));
        }

        private int read(int budget) {
            if (cursor == 0 && !section.maybeHas(state -> OreSelection.index(state.getBlock()) >= 0)) {
                exposedOres.clear();
                refreshAt = tick + RESCAN_TICKS;
                return 1;
            }

            int reads = Math.min(budget, SECTION_SIZE - cursor);
            int end = cursor + reads;
            for (; cursor < end; cursor++) {
                position(cursor, POSITION);
                refresh(cursor, POSITION);
            }

            if (cursor == SECTION_SIZE) {
                cursor = 0;
                refreshAt = tick + RESCAN_TICKS;
            }
            return reads;
        }
    }
}
