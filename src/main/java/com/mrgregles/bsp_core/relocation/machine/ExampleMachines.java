package com.mrgregles.bsp_core.relocation.machine;

import com.mrgregles.bsp_core.registry.ModBlocks;
import com.mrgregles.bsp_core.relocation.region.Region;
import com.mrgregles.bsp_core.relocation.region.Shape;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * The builds the Assembly Guide shows for the Base Teleporter, which has no fixed structure of its own: a small machine that works
 * and earns both layout bonuses, the pylons and beacon round a base, and a core with Display Panels. Positions are from the core's
 * lower half, with the core facing north. The GameTests build each of them and ask the real rules, so none can go stale.
 */
public final class ExampleMachines {
    public record Part(BlockPos rel, BlockState state) {}

    /** Parts placed together. {@code key} ends the step's lang keys; {@code optional} steps are not needed for a jump. */
    public record Step(String key, List<Part> parts, boolean optional) {}

    public enum Demo { TOWER, REGION, PANELS }

    /** The region {@link Demo#REGION} is built for. */
    public static final Region REGION = new Region(Shape.BOX, 7, 5, 7, 0, 2, 0);

    private ExampleMachines() {}

    /** The demo a block of the Base Teleporter opens, or null for any other block. */
    @Nullable
    public static Demo of(Block block) {
        if (block == ModBlocks.TELEPORT_PYLON.get() || block == ModBlocks.LANDING_BEACON.get()) {
            return Demo.REGION;
        }
        if (block == ModBlocks.DISPLAY_PANEL.get()) {
            return Demo.PANELS;
        }
        return ModBlocks.RELOCATION_BLOCKS.stream().anyMatch(b -> b.get() == block) ? Demo.TOWER : null;
    }

    public static List<Step> steps(Demo demo) {
        return switch (demo) {
            case TOWER -> tower();
            case REGION -> region();
            case PANELS -> panels();
        };
    }

    private static Step step(String key, BlockState state, int[]... at) {
        return new Step(key, parts(state, at), false);
    }

    private static List<Part> parts(BlockState state, int[]... at) {
        List<Part> out = new ArrayList<>();
        for (int[] p : at) {
            out.add(new Part(new BlockPos(p[0], p[1], p[2]), state));
        }
        return out;
    }

    private static int[] at(int x, int y, int z) {
        return new int[]{x, y, z};
    }

    private static Step core(String key) {
        BlockState s = ModBlocks.RELOCATION_CORE.get().defaultBlockState().setValue(RelocationCoreBlock.FACING, Direction.NORTH);
        return new Step(key, List.of(new Part(BlockPos.ZERO, s.setValue(RelocationCoreBlock.HALF, DoubleBlockHalf.LOWER)),
                new Part(BlockPos.ZERO.above(), s.setValue(RelocationCoreBlock.HALF, DoubleBlockHalf.UPPER))), false);
    }

    private static List<Step> tower() {
        List<Step> out = new ArrayList<>();
        out.add(core("core"));
        out.add(step("anchors", ModBlocks.STABILITY_ANCHOR.get().defaultBlockState(), at(1, 0, 0), at(-1, 0, 0), at(0, 0, 1), at(0, 0, -1)));
        out.add(step("coils", ModBlocks.WARP_COIL.get().defaultBlockState(), at(1, 1, 0), at(-1, 1, 0)));
        out.add(step("conduit", ModBlocks.RELOCATION_CONDUIT.get().defaultBlockState(), at(0, 2, 0)));
        out.add(step("cells", ModBlocks.RELOCATION_ENERGY_CELL.get().defaultBlockState(), at(1, 2, 0), at(-1, 2, 0)));
        out.add(step("reservoirs", ModBlocks.RELOCATION_PLASMA_RESERVOIR.get().defaultBlockState(), at(0, 2, 1), at(0, 2, -1)));
        out.add(step("bay", ModBlocks.UPGRADE_BAY.get().defaultBlockState().setValue(UpgradeBayBlock.FACING, Direction.NORTH), at(0, 3, 0)));
        BlockState port = ModBlocks.RELOCATION_INPUT_PORT.get().defaultBlockState();
        List<Part> ports = new ArrayList<>(parts(port.setValue(InputPortBlock.TYPE, InputPortBlock.Type.ENERGY), at(0, 1, 1)));
        ports.addAll(parts(port.setValue(InputPortBlock.TYPE, InputPortBlock.Type.PLASMA), at(1, 1, 1)));
        out.add(new Step("ports", ports, false));
        out.add(new Step("trigger", parts(ModBlocks.RELOCATION_TRIGGER.get().defaultBlockState(), at(0, -1, 0)), true));
        BlockState armour = ModBlocks.RELOCATION_ARMOUR.get().defaultBlockState().setValue(RelocationArmourBlock.SHAPE, RelocationArmourBlock.Shape.INNER)
                .setValue(RelocationArmourBlock.LOW, true);
        List<Part> skirt = new ArrayList<>();
        // an inner corner faces the first of its two parts, the other being clockwise from it
        skirt.addAll(parts(armour.setValue(RelocationArmourBlock.FACING, Direction.WEST), at(1, 0, 1)));
        skirt.addAll(parts(armour.setValue(RelocationArmourBlock.FACING, Direction.NORTH), at(-1, 0, 1)));
        skirt.addAll(parts(armour.setValue(RelocationArmourBlock.FACING, Direction.EAST), at(-1, 0, -1)));
        skirt.addAll(parts(armour.setValue(RelocationArmourBlock.FACING, Direction.SOUTH), at(1, 0, -1)));
        out.add(new Step("armour", skirt, true));
        out.add(new Step("frames", parts(ModBlocks.RELOCATION_FRAME.get().defaultBlockState(), at(1, 1, -1), at(-1, 1, -1), at(-1, 1, 1)), true));
        return out;
    }

    private static List<Step> region() {
        List<Step> out = new ArrayList<>();
        out.add(core("core_region"));
        out.add(step("base", Blocks.OAK_PLANKS.defaultBlockState(), at(2, 0, 1), at(1, 0, 2), at(2, 0, 2), at(2, 1, 2), at(-2, 0, 1), at(-1, 0, 2), at(-2, 0, 2), at(-2, 1, 2)));
        out.add(step("pylons", ModBlocks.TELEPORT_PYLON.get().defaultBlockState(), at(3, 0, 3), at(-3, 0, 3), at(3, 0, -3), at(-3, 0, -3)));
        out.add(step("beacon", ModBlocks.LANDING_BEACON.get().defaultBlockState(), at(0, 0, -5)));
        return out;
    }

    private static List<Step> panels() {
        BlockState panel = ModBlocks.DISPLAY_PANEL.get().defaultBlockState();
        return List.of(core("core_panels"), step("panels_beside", panel, at(1, 0, 0), at(-1, 0, 0), at(1, 1, 0), at(-1, 1, 0)),
                step("panels_above", panel, at(0, 2, 0), at(1, 2, 0), at(-1, 2, 0)));
    }

    /**
     * Whether the machine at {@code core} still lacks a part every jump needs: a cell, a reservoir, an anchor, or an Input Port for
     * energy and one for plasma. A core that has not finished looking for its parts counts as unfinished.
     */
    public static boolean unfinished(net.minecraft.server.level.ServerLevel level, BlockPos core) {
        CoreStructure s = CoreStructures.last(level, core);
        return s == null || s.parts(level, PartKind.CELL).isEmpty() || s.parts(level, PartKind.RESERVOIR).isEmpty() || s.parts(level, PartKind.ANCHOR).isEmpty()
                || s.ports(level, InputPortBlock.Type.ENERGY) == 0 || s.ports(level, InputPortBlock.Type.PLASMA) == 0;
    }
}
