package com.mrgregles.bsp_core.gametest;

import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.bank.BankAccount;
import com.mrgregles.bsp_core.bank.BankLedger;
import com.mrgregles.bsp_core.network.VaultAccessViewPacket;
import com.mrgregles.bsp_core.registry.ModBlocks;
import com.mrgregles.bsp_core.team.Teams;
import com.mrgregles.bsp_core.vault.CoinVaultBlockEntity;
import com.mrgregles.bsp_core.vault.CoinVaultMenu;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;

/**
 * GameTests for who may open a Coin Vault: players added by name while they are offline, and the owner's team by its switch, which
 * follows the team as it is and ends when the owner leaves it. Every test makes its own players, teams and accounts.
 */
@GameTestHolder(BSPCore.MODID)
@PrefixGameTestTemplate(false)
public class VaultAccessGameTests {
    private static final String EMPTY = "empty", BATCH = "vault_access";
    private static final BlockPos AT = new BlockPos(3, 1, 3);

    private static ServerPlayer survivor(GameTestHelper h) {
        return MockPlayers.serverPlayer(h, GameType.SURVIVAL);
    }

    private static CoinVaultBlockEntity vault(GameTestHelper h, BlockPos pos, ServerPlayer owner) {
        h.setBlock(pos, ModBlocks.COIN_VAULT.get());
        CoinVaultBlockEntity v = (CoinVaultBlockEntity) h.getBlockEntity(pos);
        v.setOwner(owner);
        return v;
    }

    private static CoinVaultMenu open(CoinVaultBlockEntity v, ServerPlayer p) {
        CoinVaultMenu m = new CoinVaultMenu(71, p.getInventory(), v, v.group(), !v.mayOpen(p));
        p.containerMenu = m;
        return m;
    }

    private static String fresh(String prefix) {
        return prefix + Long.toString(System.nanoTime() % 1_000_000_000L, 36);
    }

    /** Someone who has joined before and is offline now. */
    private static UUID away(GameTestHelper h, String name, long seen) {
        UUID id = UUID.randomUUID();
        BankAccount a = BankLedger.get(h.getLevel().getServer()).account(id);
        a.name = name;
        a.seenMs = seen;
        return id;
    }

    private static void team(GameTestHelper h, ServerPlayer leader, ServerPlayer... mates) {
        h.assertTrue(Teams.create(leader, fresh("Va "), ChatFormatting.AQUA).ok(), "a team is made");
        join(h, leader, mates);
    }

    private static void join(GameTestHelper h, ServerPlayer leader, ServerPlayer... mates) {
        for (ServerPlayer m : mates) {
            h.assertTrue(Teams.invite(leader, m).ok() && Teams.accept(m).ok(), "a mate joins");
        }
    }

    private static void disband(ServerPlayer... leaders) {
        for (ServerPlayer p : leaders) {
            if (Teams.teamOf(p.server, p.getUUID()) != null) {
                Teams.disband(p);
            }
        }
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void a_player_who_is_offline_is_added_by_name(GameTestHelper h) {
        ServerPlayer owner = survivor(h), other = survivor(h);
        String name = fresh("Away"), typed = " " + name.toUpperCase(java.util.Locale.ROOT) + " ";
        away(h, name, 1_000); // had the name before and gave it up
        UUID id = away(h, name, 9_000);
        CoinVaultBlockEntity v = vault(h, AT, owner);
        CoinVaultMenu m = open(v, owner);
        m.addByName(owner, fresh("Nobody"));
        h.assertTrue(v.accessList().isEmpty(), "a name nobody has joined with adds nobody");
        m.addByName(owner, typed);
        h.assertTrue(v.accessList().size() == 1 && v.accessList().get(0).equals(new CoinVaultBlockEntity.Access(id, name)),
                "the one seen last under that name is on the list, as they write it: " + v.accessList());
        m.addByName(owner, name);
        h.assertTrue(v.accessList().size() == 1, "not twice");
        String next = fresh("Next");
        away(h, next, 1_000);
        v.addAccess(other.getUUID(), other.getGameProfile().getName());
        open(v, other).addByName(other, next);
        v.removeAccess(1);
        h.assertTrue(v.accessList().size() == 1, "only the owner adds");
        owner.containerMenu = owner.inventoryMenu;
        m.addByName(owner, next);
        h.assertTrue(v.accessList().size() == 1, "not after the vault was closed");
        open(v, owner).addByName(owner, next);
        h.assertTrue(v.accessList().size() == 2, "and with it open that name is added");
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void the_team_switch_follows_the_team(GameTestHelper h) {
        ServerPlayer owner = survivor(h), mate = survivor(h), late = survivor(h), stranger = survivor(h);
        try {
            CoinVaultBlockEntity v = vault(h, AT, owner), joined = vault(h, AT.east(), owner);
            CoinVaultMenu m = open(v, owner);
            m.clickMenuButton(owner, CoinVaultMenu.BTN_TEAM);
            h.assertTrue(v.teamLetIn() == null, "no team, no switch");
            team(h, owner, mate);
            h.assertFalse(v.mayOpen(mate), "off until the owner turns it on");
            open(v, mate).clickMenuButton(mate, CoinVaultMenu.BTN_TEAM);
            h.assertFalse(v.mayOpen(mate), "a mate can't turn it on");
            m.clickMenuButton(owner, CoinVaultMenu.BTN_TEAM);
            h.assertTrue(v.mayOpen(mate) && joined.mayOpen(mate), "on: the mate opens the whole joined vault");
            h.assertFalse(v.mayManage(mate), "but does not manage it");
            h.assertTrue(v.accessList().isEmpty() && v.keyholders().equals(java.util.Set.of(mate.getUUID())), "no place of the eight is used, and the alarm reaches the mate");
            h.assertFalse(v.mayOpen(stranger), "a stranger stays out");
            join(h, owner, late);
            h.assertTrue(v.mayOpen(late), "someone who joins later is in at once");
            CoinVaultMenu open = open(v, mate);
            mate.moveTo(v.getBlockPos().getCenter());
            h.assertTrue(!open.locked() && open.stillValid(mate), "the mate has it open");
            open.clickMenuButton(mate, CoinVaultMenu.BTN_TEAM);
            h.assertTrue(v.teamLetIn() != null, "a mate who has it open can't turn the switch off");
            h.assertTrue(Teams.kick(owner, mate.getUUID()).ok(), "the mate is kicked");
            h.assertFalse(v.mayOpen(mate) || open.stillValid(mate), "and is out at once, also of the open screen");
            CoinVaultBlockEntity third = vault(h, AT.above(), owner);
            h.assertTrue(third.mayOpen(late), "a block added to the vault takes the switch");
            CompoundTag saved = v.saveWithoutMetadata();
            h.assertFalse(v.getUpdateTag().hasUUID("Team"), "other players' clients are not told");
            v.load(saved);
            h.assertTrue(v.mayOpen(late), "it is saved");
            m = open(v, owner);
            m.clickMenuButton(owner, CoinVaultMenu.BTN_TEAM);
            h.assertFalse(v.mayOpen(late) || joined.mayOpen(late) || third.mayOpen(late), "off again, on every block");
        } finally {
            disband(owner);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 100)
    public void the_team_switch_ends_when_the_owner_leaves(GameTestHelper h) {
        ServerPlayer owner = survivor(h), first = survivor(h), second = survivor(h);
        CoinVaultBlockEntity v = vault(h, AT, owner);
        team(h, first, owner);
        h.assertTrue(v.letTeamIn(true) && v.mayOpen(first), "the owner lets the team in");
        // a moment later, so the second joining has another time than the first
        h.runAfterDelay(3, () -> {
            try {
                h.assertTrue(Teams.leave(owner).ok(), "the owner leaves");
                h.assertFalse(v.mayOpen(first), "the old team is out");
                join(h, first, owner);
                h.assertFalse(v.mayOpen(first), "and stays out when the owner comes back, until the switch is turned on again");
                h.assertTrue(Teams.leave(owner).ok(), "the owner leaves again");
                team(h, second, owner);
                h.assertFalse(v.mayOpen(second), "a new team never gets in by itself");
            } finally {
                disband(first, second);
            }
            h.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public void the_access_tab_is_told_the_team_and_who_is_online(GameTestHelper h) {
        ServerPlayer owner = survivor(h), mate = survivor(h);
        String name = fresh("Away");
        away(h, name, 5_000);
        try {
            CoinVaultBlockEntity v = vault(h, AT, owner);
            CoinVaultMenu m = open(v, owner);
            h.assertTrue(m.accessView(null, false).team().isEmpty(), "no team yet");
            team(h, owner, mate);
            m.addByName(owner, name);
            v.letTeamIn(true);
            VaultAccessViewPacket a = m.accessView(net.minecraft.network.chat.Component.literal("said"), true);
            boolean on = h.getLevel().getServer().getPlayerList().getPlayer(mate.getUUID()) != null;
            h.assertTrue(a.letIn() && a.team().equals(Teams.teamOf(owner.server, owner.getUUID()).name)
                    && a.mates().equals(List.of(new VaultAccessViewPacket.Mate(mate.getGameProfile().getName(), on))), "the team without the owner: " + a);
            h.assertTrue(a.online().isEmpty(), "the added player is offline");
            FriendlyByteBuf buf = new FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
            VaultAccessViewPacket.encode(a, buf);
            h.assertTrue(VaultAccessViewPacket.decode(buf).equals(a) && buf.readableBytes() == 0, "it crosses the network whole");
        } finally {
            disband(owner);
        }
        h.succeed();
    }
}
