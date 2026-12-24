package com.mrgregles.bsp_core.relocation.compat;

import com.mrgregles.bsp_core.relocation.Box;
import com.mrgregles.bsp_core.relocation.RelocationHandler;
import com.mrgregles.bsp_core.relocation.Shift;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.Set;

/**
 * Blocks that save a link to another block as an absolute position in their own data (RL-5l2). Nothing to call in the mod: the saved
 * position is pointed at the landing in the block's data as it is written there ({@link #rewrite}), when the linked block moved too;
 * a link to a block left behind stays as it is.
 * <ul>
 *   <li><b>PneumaticCraft</b> pressure chamber: the valve's chamber corner ({@code multiBlockX/Y/Z}) and its other valves
 *       ({@code Valves}); each wall's valve ({@code valvePos}, older {@code valveX/Y/Z}). Without it the moved chamber's walls pointed
 *       at the old valve and the chamber fell apart.</li>
 *   <li><b>Entangled</b> block: its bound block ({@code boundx/y/z}, with the world), in its {@code data} or at the top.</li>
 *   <li><b>Voltaic</b> multiblocks (Electrodynamics and the rest, RL-A5): each extra block of a machine names the machine
 *       ({@code propertydata.nodePos}).</li>
 *   <li><b>Botania</b>: the Luminizer's next relay ({@code bindX/Y/Z}); a generating or functional flower's spreader or pool
 *       ({@code binding}, older {@code collectorX/Y/Z} and {@code poolX/Y/Z}).</li>
 *   <li><b>Nuclear Science</b> teleporter (RL-A9k): where it leads ({@code propertydata.location}, with the world); one that leads
 *       nowhere names its own place.</li>
 *   <li><b>Ranged Pumps</b> pump (RL-A9k): where it is looking and what it found, all counted from the pump; one
 *   that had stopped begins again.</li>
 * </ul>
 * <p><b>Refused:</b> Electrodynamics' quarry rig (quarry, frames, seismic marker and relay, motor complex, coolant reservoir), which
 * works an area of the world, and the gas compressor's side blocks and add-on tank, which name their compressor by position in
 * Voltaic's own property format.
 */
public final class PositionLinksHandler implements RelocationHandler {
    private static final Set<String> ELECTRODYNAMICS_REFUSED = Set.of("quarry", "frame", "framecorner", "seismicmarker", "seismicrelay",
            "motorcomplex", "coolantresavoir", "compressorside", "compressoraddontank");

    private final boolean electrodynamics = ModList.get() != null && ModList.get().isLoaded("electrodynamics");

    @Override
    public String name() {
        return "Position links (PneumaticCraft, Entangled, Voltaic, Botania, Nuclear Science, Ranged Pumps)";
    }

    static boolean refused(BlockState s) {
        ResourceLocation id = ForgeRegistries.BLOCKS.getKey(s.getBlock());
        return id != null && id.getNamespace().equals("electrodynamics") && ELECTRODYNAMICS_REFUSED.contains(id.getPath());
    }

    @Override
    public String refusal(ServerLevel level, Box from, Box to) {
        if (!electrodynamics) {
            return null;
        }
        BlockPos at = com.mrgregles.bsp_core.relocation.RelocationHandlers.find(level, from, PositionLinksHandler::refused);
        return at == null ? null : "The Electrodynamics block at " + at.toShortString() + " works with others by position and is not moved yet.";
    }

    @Override
    public void rewrite(ServerLevel level, BlockState state, CompoundTag tag, Shift shift) {
        String id = tag.getString("id");
        if (id.startsWith("pneumaticcraft:pressure_chamber")) {
            shift.flatPos(tag, "multiBlockX", "multiBlockY", "multiBlockZ");
            shift.xyzPosList(tag, "Valves");
            if (tag.contains("valvePos", Tag.TAG_COMPOUND)) {
                shift.flatPos(tag.getCompound("valvePos"), "X", "Y", "Z");
            }
            shift.flatPos(tag, "valveX", "valveY", "valveZ");
        } else if (id.startsWith("entangled:")) {
            entangled(tag, shift);
            if (tag.contains("data", Tag.TAG_COMPOUND)) {
                entangled(tag.getCompound("data"), shift);
            }
        } else if (id.startsWith("nuclearscience:") && tag.getCompound("propertydata").getIntArray("location").length == 3) {
            leadsTo(tag, tag.getCompound("propertydata"), shift);
        } else if (id.startsWith("rangedpumps:")) {
            pump(tag, shift);
        } else if (tag.contains("propertydata", Tag.TAG_COMPOUND) && tag.getCompound("propertydata").contains("nodePos")) {
            nodePos(tag.getCompound("propertydata"), shift);
        } else if (id.startsWith("botania:")) {
            shift.flatPos(tag, "bindX", "bindY", "bindZ");
            if (tag.contains("binding", Tag.TAG_COMPOUND)) {
                shift.flatPos(tag.getCompound("binding"), "X", "Y", "Z");
            }
            shift.flatPos(tag, "collectorX", "collectorY", "collectorZ");
            shift.flatPos(tag, "poolX", "poolY", "poolZ");
        }
    }

    /** A Voltaic multiblock's extra block: the machine it belongs to, written as {@code [x, y, z]} (or {@code X}, {@code Y}, {@code Z}). */
    private static void nodePos(CompoundTag props, Shift shift) {
        if (props.contains("nodePos", Tag.TAG_INT_ARRAY) && props.getIntArray("nodePos").length == 3) {
            int[] p = props.getIntArray("nodePos");
            net.minecraft.core.BlockPos at = new net.minecraft.core.BlockPos(p[0], p[1], p[2]);
            if (shift.covers(at)) {
                net.minecraft.core.BlockPos to = shift.apply(at);
                props.putIntArray("nodePos", new int[]{to.getX(), to.getY(), to.getZ()});
            }
        } else if (props.contains("nodePos", Tag.TAG_COMPOUND)) {
            shift.flatPos(props.getCompound("nodePos"), "X", "Y", "Z");
        }
    }

    private static void leadsTo(CompoundTag tag, CompoundTag props, Shift shift) {
        int[] p = props.getIntArray("location");
        BlockPos at = new BlockPos(p[0], p[1], p[2]), self = new BlockPos(tag.getInt("x"), tag.getInt("y"), tag.getInt("z")), to = shift.apply(at);
        boolean here = shift.from().dimension().location().toString().equals(props.getString("dimension"));
        if (at.equals(self) || to.equals(self) || here && shift.covers(at)) { // its own place, or a block that went
            props.putIntArray("location", new int[]{to.getX(), to.getY(), to.getZ()});
            if (here) {
                props.putString("dimension", shift.toDimension().location().toString());
            }
        }
    }

    /** How far a pump looks before it stops ({@code RangedPumps.SERVER_CONFIG.getRange()}). */
    private static int pumpRange() {
        try {
            Object config = Class.forName("com.refinedmods.rangedpumps.RangedPumps").getField("SERVER_CONFIG").get(null);
            return (Integer) config.getClass().getMethod("getRange").invoke(config);
        } catch (ReflectiveOperationException | LinkageError e) {
            com.mrgregles.bsp_core.BSPCore.LOGGER.error("BSP-Core relocation: Ranged Pumps' range cannot be read; a pump that had stopped stays so", e);
            return Integer.MAX_VALUE;
        }
    }

    /** Every place the pump keeps is counted from the pump, in the region or not: the ground below it stays, and it looks below its new place. */
    private void pump(CompoundTag tag, Shift shift) {
        if (!shift.restore() && tag.getInt("Range") > pumpRange()) {
            // it had pumped its old place dry and stopped for good (owner, 2026-12-24): it begins again below its new one
            tag.remove("Range");
            tag.remove("CurrentPos");
            tag.remove("Surfaces");
            return;
        }
        if (tag.contains("CurrentPos", Tag.TAG_LONG)) {
            tag.putLong("CurrentPos", shift.apply(BlockPos.of(tag.getLong("CurrentPos"))).asLong());
        }
        net.minecraft.nbt.ListTag to = new net.minecraft.nbt.ListTag();
        for (Tag t : tag.getList("Surfaces", Tag.TAG_LONG)) {
            to.add(net.minecraft.nbt.LongTag.valueOf(shift.apply(BlockPos.of(((net.minecraft.nbt.LongTag) t).getAsLong())).asLong()));
        }
        if (tag.contains("Surfaces")) {
            tag.put("Surfaces", to);
        }
    }

    private static void entangled(CompoundTag t, Shift shift) {
        if (t.getBoolean("bound") && shift.from().dimension().location().toString().equals(t.getString("dimension"))) {
            shift.flatPos(t, "boundx", "boundy", "boundz");
        }
    }
}
