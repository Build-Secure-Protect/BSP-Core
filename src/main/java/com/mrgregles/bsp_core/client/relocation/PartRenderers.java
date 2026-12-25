package com.mrgregles.bsp_core.client.relocation;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.mrgregles.bsp_core.client.AnimTime;
import com.mrgregles.bsp_core.client.Culling;
import com.mrgregles.bsp_core.client.Detail;
import com.mrgregles.bsp_core.client.PerTick;
import com.mrgregles.bsp_core.registry.ModBlocks;
import com.mrgregles.bsp_core.relocation.landing.LandingBeaconBlockEntity;
import com.mrgregles.bsp_core.relocation.machine.EnergyCellBlockEntity;
import com.mrgregles.bsp_core.relocation.machine.PartJoins;
import com.mrgregles.bsp_core.relocation.machine.PlasmaReservoirBlockEntity;
import com.mrgregles.bsp_core.relocation.machine.RelocationPartBlockEntity;
import com.mrgregles.bsp_core.relocation.machine.UpgradeBayBlock;
import com.mrgregles.bsp_core.relocation.machine.UpgradeBayBlockEntity;
import com.mrgregles.bsp_core.relocation.machine.UpgradeChipItem;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.HashMap;
import java.util.Map;

/**
 * The renderers for the Base Teleporter's moving and lit pieces (RL-13b2), each drawing {@link MovingParts} under its pose, timed by
 * the shared animation clock: the cell's turning energy core, the reservoir's plasma (its height follows the fill, and joined
 * reservoirs' plasma runs together), the anchor's gyro, the coil's pulse running up its rings, the pylon's floating cap and beam, the
 * landing pad's hologram and the chips standing in the bay. The core's engine is {@link com.mrgregles.bsp_core.client.RelocationCoreRenderer}'s.
 *
 * <p>Drawn like the other machines: not while hidden behind blocks, to 64 blocks, with lighter shapes beyond the detail distance, and in a
 * shader pack's shadows only what stands in the open (the pylon's cap).
 */
public final class PartRenderers {
    private PartRenderers() {}

    private static Mesh cellCore, pylonBeam, holoSmall, holoBig;
    private static Mesh.Pair cellRed, cellOrange, gyro, coilPulse, pylonCap;
    private static final Map<String, Mesh> CHIPS = new HashMap<>();
    private static final Map<Integer, Mesh> PLASMA_MESHES = new HashMap<>(), LEDS = new HashMap<>();
    /** A joined reservoir has one shape for every fill and every way it can be joined: past this many they are all let go and made again. */
    private static final int PLASMA_KEPT = 512;
    /** What touches a reservoir or a landing pad ({@link PartJoins}), looked up once a tick. */
    private static final PerTick<BlockEntity, Integer> JOINS = new PerTick<>();

    private static int joins(BlockEntity be) {
        return JOINS.get(be, be.getLevel(), b -> PartJoins.of(b.getLevel(), b.getBlockPos()));
    }

    /** What all of them share: when they are drawn at all. */
    private abstract static class Piece<T extends BlockEntity> implements BlockEntityRenderer<T> {
        @Override
        public boolean shouldRenderOffScreen(T be) {
            return Culling.leavesSection(be);
        }

        /** Whether it is drawn for a shader pack's shadows: not what turns and glows inside a frame, whose own shadow hides it. */
        boolean casts(T be) {
            return false;
        }

        /** Not while the pack's Entity Culling finds it hidden behind blocks. */
        @Override
        public boolean shouldRender(T be, Vec3 camera) {
            return !Culling.hidden(be) && (!Detail.shadowPass() || casts(be)) && BlockEntityRenderer.super.shouldRender(be, camera);
        }
    }

    static float seconds(float partial) {
        return AnimTime.ticks(partial) / 20f;
    }

    /** Moves the pose to pixel (x, y, z) of the block. */
    static void at(PoseStack pose, float x, float y, float z) {
        pose.translate(x / 16f, y / 16f, z / 16f);
    }

    static int quarters(Direction f) {
        return switch (f) {
            case EAST -> 1;
            case SOUTH -> 2;
            case WEST -> 3;
            default -> 0;
        };
    }

    public static class Cell extends Piece<EnergyCellBlockEntity> {
        public Cell(BlockEntityRendererProvider.Context ctx) {}

        @Override
        public void render(EnergyCellBlockEntity be, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
            if (cellCore == null) {
                cellCore = Mesh.of(MovingParts::cellCore);
                cellRed = Mesh.Pair.of((g, far) -> MovingParts.cellRing(g, true, far));
                cellOrange = Mesh.Pair.of((g, far) -> MovingParts.cellRing(g, false, far));
            }
            boolean full = Detail.full(be);
            float t = seconds(partial);
            pose.pushPose();
            at(pose, 8, 8, 8);
            pose.pushPose();
            pose.mulPose(Axis.YP.rotation(t));
            pose.mulPose(Axis.XP.rotation(t * .6f));
            cellCore.draw(pose, buffers, light);
            pose.popPose();
            pose.pushPose();
            pose.mulPose(Axis.ZP.rotation(t * 2)); // the red ring tumbles about north-south
            cellRed.at(full).draw(pose, buffers, light);
            pose.popPose();
            pose.pushPose();
            pose.mulPose(Axis.XP.rotation(t * 1.6f)); // the orange one about east-west, a quarter turn ahead
            pose.mulPose(Axis.XP.rotationDegrees(90));
            cellOrange.at(full).draw(pose, buffers, light);
            pose.popPose();
            pose.popPose();
        }
    }

    public static class Reservoir extends Piece<PlasmaReservoirBlockEntity> {
        public Reservoir(BlockEntityRendererProvider.Context ctx) {}

        @Override
        public void render(PlasmaReservoirBlockEntity be, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
            float full = be.fullness();
            if (full <= 0 || be.getLevel() == null) {
                return;
            }
            int j = joins(be);
            java.util.function.Predicate<Direction> same = d -> PartJoins.side(j, d) == PartJoins.SAME;
            java.util.function.Predicate<Direction> any = d -> PartJoins.side(j, d) != PartJoins.NONE;
            float x0 = same.test(Direction.WEST) ? 0 : 1.8f, x1 = same.test(Direction.EAST) ? 16 : 14.2f;
            float z0 = same.test(Direction.NORTH) ? 0 : 1.8f, z1 = same.test(Direction.SOUTH) ? 16 : 14.2f;
            float y0 = same.test(Direction.DOWN) ? 0 : 2.2f, y1 = same.test(Direction.UP) ? 16 : any.test(Direction.UP) ? 16 : 13.8f;
            int level = Math.max(1, Math.round(full * 64));
            // RL-16 U8: one mesh per shape and fill level (in 64ths), made once
            if (PLASMA_MESHES.size() >= PLASMA_KEPT) {
                PLASMA_MESHES.clear();
            }
            Mesh mesh = PLASMA_MESHES.computeIfAbsent((j << 7) | level, k -> {
                float top = y0 + (y1 - y0) * level / 64f;
                return Mesh.changing(g -> g.box(x0, y0, z0, x1, top, z1, MovingParts.PLASMA));
            });
            mesh.draw(pose, buffers, light, 1.4f);
        }
    }

    /** An input port that is set: the bands on its pipes pulse, one side after another. The rest of it is its block model. */
    public static class Port extends Piece<com.mrgregles.bsp_core.relocation.machine.InputPortBlockEntity> {
        private static final Map<Integer, Mesh.Pair> PULSES = new HashMap<>();

        public Port(BlockEntityRendererProvider.Context ctx) {}

        @Override
        public void render(com.mrgregles.bsp_core.relocation.machine.InputPortBlockEntity be, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
            var type = be.type();
            if (type == com.mrgregles.bsp_core.relocation.machine.InputPortBlock.Type.NONE || be.getLevel() == null) {
                return;
            }
            boolean full = Detail.full(be), energy = type == com.mrgregles.bsp_core.relocation.machine.InputPortBlock.Type.ENERGY;
            int j = joins(be), i = 0;
            float t = seconds(partial);
            for (Direction d : PartShapes.PORT_SIDES) {
                if (PartJoins.joined(j, d)) {
                    continue;
                }
                float k = .5f + .5f * (float) Math.sin(t * 4.5 - 3 * i++);
                PULSES.computeIfAbsent(d.ordinal() * 2 + (energy ? 1 : 0), x -> Mesh.Pair.of((g, far) -> MovingParts.portPulse(g, d, energy, far))).at(full).draw(pose, buffers, light, k * k * .9f);
            }
        }
    }

    public static class Bay extends Piece<UpgradeBayBlockEntity> {
        public Bay(BlockEntityRendererProvider.Context ctx) {}

        @Override
        public void render(UpgradeBayBlockEntity be, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
            if (!be.getBlockState().hasProperty(UpgradeBayBlock.FACING)) {
                return;
            }
            pose.pushPose();
            pose.translate(.5, 0, .5);
            pose.mulPose(Axis.YP.rotationDegrees(-90f * quarters(be.getBlockState().getValue(UpgradeBayBlock.FACING))));
            pose.translate(-.5, 0, -.5);
            for (ItemStack chip : be.chips()) {
                if (!(chip.getItem() instanceof UpgradeChipItem item)) {
                    continue;
                }
                float[] slot = PartShapes.BAY_SLOTS[item.family().ordinal()];
                String tex = ForgeRegistries.ITEMS.getKey(item).getNamespace() + ":item/" + ForgeRegistries.ITEMS.getKey(item).getPath();
                Mesh mesh = CHIPS.computeIfAbsent(tex, k -> Mesh.of(g -> MovingParts.chip(g, k)));
                pose.pushPose();
                at(pose, slot[0], PartShapes.baySlope(slot[1]) - 1.4f, slot[1]);
                mesh.draw(pose, buffers, light);
                pose.popPose();
                LEDS.computeIfAbsent(item.family().ordinal(), k -> {
                    float x = slot[0], z = slot[1] + 2, y = PartShapes.baySlope(z);
                    return Mesh.of(g -> g.box(x - .6f, y + .2f, z - .4f, x + .6f, y + .55f, z + .4f, PartShapes.TQ));
                }).draw(pose, buffers, light);
            }
            pose.popPose();
        }
    }

    public static class Beacon extends Piece<LandingBeaconBlockEntity> {
        public Beacon(BlockEntityRendererProvider.Context ctx) {}

        @Override
        public void render(LandingBeaconBlockEntity be, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
            if (be.getLevel() == null) {
                return;
            }
            int j = joins(be);
            java.util.function.Predicate<Direction> same = d -> PartJoins.side(j, d) == PartJoins.SAME;
            if (same.test(Direction.WEST) || same.test(Direction.NORTH)) {
                return; // a joined pad's hologram is drawn once, by its north-west pad
            }
            boolean big = same.test(Direction.EAST) && same.test(Direction.SOUTH);
            if (holoSmall == null) {
                holoSmall = Mesh.of(g -> MovingParts.hologram(g, 4));
                holoBig = Mesh.of(g -> MovingParts.hologram(g, 7));
            }
            float t = seconds(partial);
            pose.pushPose();
            at(pose, big ? 16 : 8, big ? 11 : 8, big ? 16 : 8);
            pose.mulPose(Axis.YP.rotation(t));
            (big ? holoBig : holoSmall).draw(pose, buffers, light, .3f);
            pose.popPose();
        }
    }

    /** Anchors, coils and pylons share one block entity type; the block says what to draw. */
    public static class Part extends Piece<RelocationPartBlockEntity> {
        public Part(BlockEntityRendererProvider.Context ctx) {}

        /** The pylon's cap floats in the open. */
        @Override
        boolean casts(RelocationPartBlockEntity be) {
            return be.getBlockState().is(ModBlocks.TELEPORT_PYLON.get());
        }

        @Override
        public void render(RelocationPartBlockEntity be, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
            BlockEntity self = be;
            var state = self.getBlockState();
            float t = seconds(partial);
            boolean full = Detail.full(be);
            if (state.is(ModBlocks.STABILITY_ANCHOR.get())) {
                if (gyro == null) {
                    gyro = Mesh.Pair.of(MovingParts::gyro);
                }
                pose.pushPose();
                at(pose, 8, 7.6f, 8);
                pose.mulPose(Axis.YP.rotation(t * 4));
                gyro.at(full).draw(pose, buffers, light);
                pose.popPose();
            } else if (state.is(ModBlocks.WARP_COIL.get())) {
                if (coilPulse == null) {
                    coilPulse = Mesh.Pair.of(MovingParts::coilPulse);
                }
                for (int i = 0; i < 5; i++) {
                    float k = .5f + .5f * (float) Math.sin(t * 3 - i * .8);
                    pose.pushPose();
                    at(pose, 8, 4 + i * 2.2f, 8);
                    coilPulse.at(full).draw(pose, buffers, light, k * k * .9f);
                    pose.popPose();
                }
            } else if (state.is(ModBlocks.TELEPORT_PYLON.get())) {
                if (be.getLevel() != null && be.getLevel().getBlockState(be.getBlockPos().above()).is(ModBlocks.TELEPORT_PYLON.get())) {
                    return; // only the top of a stack wears the cap
                }
                if (pylonCap == null) {
                    pylonCap = Mesh.Pair.of(MovingParts::pylonCap);
                    pylonBeam = Mesh.of(MovingParts::pylonBeam);
                }
                pose.pushPose();
                at(pose, 8, 19 + .7f * (float) Math.sin(t * 2), 8);
                pose.mulPose(Axis.YP.rotation(t));
                pylonCap.at(full).draw(pose, buffers, light);
                pose.popPose();
                pose.pushPose();
                at(pose, 8, 22, 8);
                pylonBeam.draw(pose, buffers, light, .4f + .5f * (float) Math.sin(t * 4));
                pose.popPose();
            }
        }
    }
}
