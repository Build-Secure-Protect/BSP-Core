package com.mrgregles.bsp_core.relocation.screen;

import com.mrgregles.bsp_core.BSPConfig;
import com.mrgregles.bsp_core.relocation.landing.BeaconLedger;
import com.mrgregles.bsp_core.relocation.landing.LandingCheck;
import com.mrgregles.bsp_core.relocation.landing.LandingChecks;
import com.mrgregles.bsp_core.relocation.machine.CoreStructure;
import com.mrgregles.bsp_core.relocation.machine.CoreStructures;
import com.mrgregles.bsp_core.relocation.machine.PartKind;
import com.mrgregles.bsp_core.relocation.machine.RelocationCoreBlockEntity;
import com.mrgregles.bsp_core.relocation.machine.UpgradeBayBlockEntity;
import com.mrgregles.bsp_core.relocation.machine.UpgradeChipItem;
import com.mrgregles.bsp_core.relocation.region.Region;
import com.mrgregles.bsp_core.relocation.region.RegionCheck;
import com.mrgregles.bsp_core.relocation.region.RegionCount;
import com.mrgregles.bsp_core.relocation.region.RegionCounts;
import com.mrgregles.bsp_core.relocation.run.Costs;
import com.mrgregles.bsp_core.relocation.run.RelocationRun;
import com.mrgregles.bsp_core.relocation.run.RelocationRuns;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.List;
import java.util.Map;

/**
 * Everything the core's screen shows (RL-11), read on the server and sent as one compound tag: the region and its count and pylons,
 * the needs and bonuses, the team's beacons and the last landing check, the bays, the trigger settings and the charge. Built again each
 * time the screen asks (once a second while it is open).
 */
public final class CoreView {
    /** Pylons and blocked spots sent for the map and the outline, at most. */
    public static final int KEEP = 512;

    private CoreView() {}

    public static CompoundTag build(ServerLevel level, BlockPos core) {
        CompoundTag t = new CompoundTag();
        if (!(level.getBlockEntity(core) instanceof RelocationCoreBlockEntity be)) {
            return t;
        }
        Region r = be.region();
        t.put("Region", r.save());
        t.putString("Facing", be.facing().getName());
        t.putInt("MaxSide", BSPConfig.getOr(BSPConfig.RELOCATION_MAX_SIDE, 256));
        t.putInt("MaxBlocks", BSPConfig.getOr(BSPConfig.RELOCATION_MAX_BLOCKS, 200_000));
        // ---- count and pylons
        RegionCount c = RegionCounts.get(level, core);
        long counted = c == null ? 0 : c.count();
        t.putLong("Counted", counted);
        t.putBoolean("Counting", c == null || !c.complete());
        t.putBoolean("Waiting", c != null && c.waiting());
        if (c != null) {
            t.putInt("Standing", c.pylonsStanding());
            t.putInt("Needed", c.pylonsNeeded());
            t.putInt("CanLose", c.canLose());
            t.putIntArray("Empty", c.emptyQuarters().stream().mapToInt(Integer::intValue).toArray());
            List<BlockPos> py = c.pylons();
            t.putLongArray("Pylons", py.stream().limit(KEEP).mapToLong(BlockPos::asLong).toArray());
        }
        ListTag problems = new ListTag();
        for (RegionCheck.Problem p : RegionCheck.check(level, core)) {
            problems.add(kv(p.kind().name(), p.value()));
        }
        t.put("RegionProblems", problems);
        // ---- needs and bonuses
        GlobalPos target = be.target;
        boolean other = target != null && !target.dimension().equals(level.dimension());
        t.putBoolean("OtherWorld", other);
        CoreStructure s = CoreStructures.last(level, core);
        t.putBoolean("Walking", CoreStructures.get(level, core) == null);
        t.putLong("FENeed", Costs.energy(counted, other));
        t.putLong("MBNeed", Costs.plasma(counted, other));
        t.putInt("AnchorsNeed", Costs.anchors(counted));
        if (s != null) {
            t.putLong("FE", s.energy(level));
            t.putLong("FERoom", s.energyCapacity(level));
            t.putLong("MB", s.plasma(level));
            t.putLong("MBRoom", s.plasmaCapacity(level));
            t.putDouble("Anchors", s.anchors(level));
            t.putInt("Coils", s.coils(level));
            t.putInt("PortsFE", s.ports(level, com.mrgregles.bsp_core.relocation.machine.InputPortBlock.Type.ENERGY));
            t.putInt("PortsMB", s.ports(level, com.mrgregles.bsp_core.relocation.machine.InputPortBlock.Type.PLASMA));
            t.putBoolean("Mirrored", s.mirrored(level));
            t.putBoolean("AllSides", s.anchorsAllSides(level));
            int far = 0;
            for (Map.Entry<BlockPos, CoreStructure.Node> e : s.nodes().entrySet()) {
                if (e.getValue().kind() != PartKind.CORE && e.getValue().kind() != PartKind.CONDUIT && e.getValue().kind() != PartKind.PORT && s.weight(e.getKey()) < 1) {
                    far++;
                }
            }
            t.putInt("Far", far);
            t.putDouble("Seconds", Costs.chargeSeconds(counted, s.coils(level), s.mirrored(level)));
            t.putInt("Triggers", s.parts(level, PartKind.TRIGGER).size());
            // ---- bays
            ListTag bays = new ListTag();
            for (BlockPos p : s.parts(level, PartKind.BAY)) {
                if (level.getBlockEntity(p) instanceof UpgradeBayBlockEntity bay) {
                    CompoundTag b = new CompoundTag();
                    for (UpgradeChipItem.Family f : UpgradeChipItem.Family.values()) {
                        ItemStack chip = bay.slot(f);
                        b.putString(f.name(), chip.isEmpty() ? "" : String.valueOf(ForgeRegistries.ITEMS.getKey(chip.getItem())));
                    }
                    bays.add(b);
                }
            }
            t.put("Bays", bays);
            t.putInt("RangeUps", s.bays(level, UpgradeChipItem.Family.RANGE));
            t.putBoolean("Overwrite", s.bays(level, UpgradeChipItem.Family.OVERWRITE) > 0);
            t.putBoolean("Allegiance", s.bays(level, UpgradeChipItem.Family.ALLEGIANCE) > 0);
            t.putInt("Shock", s.highestTier(level, UpgradeChipItem.Family.SHOCK));
        }
        t.putInt("Range", LandingCheck.range(level, s));
        // ---- beacons and the landing
        ListTag beacons = new ListTag();
        int index = -1, i = 0;
        for (BeaconLedger.Beacon b : LandingChecks.beacons(level, core)) {
            CompoundTag x = new CompoundTag();
            x.putString("Name", b.name());
            x.putString("World", b.where().dimension().location().toString());
            x.putLong("Pos", b.where().pos().asLong());
            x.putInt("Dist", (int) Math.ceil(LandingCheck.distance(GlobalPos.of(level.dimension(), core), b.where())));
            beacons.add(x);
            if (b.where().equals(target)) {
                index = i;
            }
            i++;
        }
        t.put("Beacons", beacons);
        t.putInt("Target", index);
        LandingCheck lc = LandingChecks.get(level, core);
        if (lc != null && lc.beacon.equals(target)) {
            CompoundTag l = new CompoundTag();
            l.putBoolean("Done", lc.done());
            ListTag lp = new ListTag();
            lc.problems().forEach((k, v) -> lp.add(kv(k.name(), v)));
            l.put("Problems", lp);
            l.putLongArray("Blocked", lc.blocked().stream().limit(KEEP).mapToLong(BlockPos::asLong).toArray());
            l.putString("World", lc.beacon.dimension().location().toString());
            l.putBoolean("OutsideOwnClaim", lc.done() && Boolean.FALSE.equals(lc.insideOwnClaim()));
            l.putLong("Beacon", lc.beacon.pos().asLong());
            t.put("Landing", l);
        }
        // ---- triggers and the charge
        t.putBoolean("LevelMode", be.levelMode);
        t.putBoolean("All", be.allTriggers);
        t.putBoolean("Loss", be.cancelOnLoss);
        t.putInt("Level", be.triggerLevel);
        t.putInt("Held", com.mrgregles.bsp_core.relocation.run.RelocationOwners.held(level.getServer(), be));
        long now = level.getGameTime();
        t.putInt("Cooldown", (int) Math.max(0, (com.mrgregles.bsp_core.relocation.run.RelocationOwners.cooldownUntil(level.getServer(), be) - now + 19) / 20));
        RelocationRun run = RelocationRuns.of(level, core);
        t.putString("State", run.state().name());
        t.putInt("TicksLeft", run.ticksLeft());
        t.putDouble("Progress", run.progress());
        if (run.last() != null) {
            t.put("Last", kv(run.last().why().name(), run.last().value()));
            if (!run.last().detail().isEmpty()) {
                t.putString("Detail", run.last().detail());
            }
        }
        if (run.back() != null) {
            CompoundTag b = new CompoundTag();
            b.putLong("FE", run.back().fe());
            b.putLong("OfFE", run.back().ofFE());
            b.putLong("MB", run.back().mb());
            b.putLong("OfMB", run.back().ofMB());
            t.put("Back", b);
        }
        if (!be.moveErrors().isEmpty() && java.nio.file.Files.isDirectory(com.mrgregles.bsp_core.relocation.Backups.dir(level.getServer(), be.moveBackup()))) {
            t.putString("MoveErrors", be.moveErrors()); // while an admin can still do something about it
            t.putString("MoveBackup", be.moveBackup());
        }
        return t;
    }

    private static CompoundTag kv(String k, long v) {
        CompoundTag t = new CompoundTag();
        t.putString("K", k);
        t.putLong("V", v);
        return t;
    }
}
