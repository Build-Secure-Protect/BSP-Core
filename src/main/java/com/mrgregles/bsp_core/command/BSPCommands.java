package com.mrgregles.bsp_core.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.tree.CommandNode;
import com.mojang.brigadier.context.CommandContext;
import com.mrgregles.bsp_core.BSPCore;
import com.mrgregles.bsp_core.data.PlayerPersistent;
import com.mrgregles.bsp_core.data.TotemLedger;
import com.mrgregles.bsp_core.event.FirstJoinHandler;
import com.mrgregles.bsp_core.totem.TotemInventories;
import com.mrgregles.bsp_core.totem.TotemOwner;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Operator commands:
 * <pre>
 * /bsp totem give &lt;player&gt;     give a fresh totem owned by that player (ignores the first-join record)
 * /bsp totem demo [player] [count]  give Demo Totems (yourself without a player; admins only)
 * /bsp totem reset &lt;player&gt;    forget that the player was granted, so first join grants again
 * /bsp totem locate &lt;player&gt;   list where that player's placed totems stand
 * /bsp totem owner              show the owner of the totem in your main hand
 * /bsp player reset &lt;name&gt; [confirm]  make the player a brand-new player on every server and in every BSP mod
 * /bsp admin                    open the admin panel (admins and moderators; no Admin Rack needed)
 * /bsp score top                the top ten of the leaderboard
 * /bsp storage status           where records are kept
 * /bsp storage test             try the MySQL connection from the config
 * /bsp storage migrate [force]  copy this server's local records into the MySQL database
 * </pre>
 */
@Mod.EventBusSubscriber(modid = BSPCore.MODID)
public final class BSPCommands {
    private BSPCommands() {}

    @SubscribeEvent
    public static void onRegister(RegisterCommandsEvent event) {
        register(event.getDispatcher());
    }

    static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(TeamCommands.playerTree());
        dispatcher.register(TeamCommands.chatTree());
        dispatcher.register(TeamCommands.allyTree());
        dispatcher.register(TeamCommands.allyChatTree());
        dispatcher.register(KitCommands.playerTree());
        LiteralArgumentBuilder<CommandSourceStack> staffOnly = Commands.literal("bsp")
                .then(Commands.literal("admin").executes(ctx -> {
                    com.mrgregles.bsp_core.admin.AdminService.open(ctx.getSource().getPlayerOrException());
                    return 1;
                }).then(Commands.literal("kits").executes(ctx -> {
                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                    com.mrgregles.bsp_core.admin.AdminService.open(p);
                    if (com.mrgregles.bsp_core.admin.Admins.isModerator(p)) {
                        com.mrgregles.bsp_core.kit.KitAdmin.send(p, true, "");
                    }
                    return 1;
                })))
                .then(Commands.literal("totem").requires(src -> src.hasPermission(2))
                        .then(Commands.literal("give")
                                .then(Commands.argument("player", EntityArgument.player())
                                        .executes(BSPCommands::give)))
                        .then(Commands.literal("demo")
                                .executes(ctx -> giveDemo(ctx.getSource(), ctx.getSource().getPlayerOrException(), 1))
                                .then(Commands.argument("player", EntityArgument.player())
                                        .executes(ctx -> giveDemo(ctx.getSource(), EntityArgument.getPlayer(ctx, "player"), 1))
                                        .then(Commands.argument("count", com.mojang.brigadier.arguments.IntegerArgumentType.integer(1, com.mrgregles.bsp_core.demo.DemoTotems.MAX_COUNT))
                                                .executes(ctx -> giveDemo(ctx.getSource(), EntityArgument.getPlayer(ctx, "player"),
                                                        com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(ctx, "count"))))))
                        .then(Commands.literal("reset")
                                .then(Commands.argument("player", EntityArgument.player())
                                        .executes(BSPCommands::reset)))
                        .then(Commands.literal("locate")
                                .then(Commands.argument("player", EntityArgument.player())
                                        .executes(BSPCommands::locate)))
                        // the ledger against the world: entries with no totem block are forgotten (chunks loaded to check)
                        .then(Commands.literal("check").executes(ctx -> {
                            var r = com.mrgregles.bsp_core.totem.LedgerCheck.check(ctx.getSource().getServer(), true);
                            ctx.getSource().sendSuccess(() -> Component.literal("Totem ledger checked: " + r.checked() + " placed totems looked at, " + r.forgotten()
                                    + " with no totem block there forgotten" + (r.skipped() > 0 ? ", " + r.skipped() + " in worlds this server does not have" : "") + "."), true);
                            return r.forgotten();
                        }))
                        .then(Commands.literal("wipe")
                                .then(Commands.argument("player", EntityArgument.player())
                                        .executes(BSPCommands::wipe)))
                        // leaves nothing and gives nothing back, online or offline (test bots)
                        .then(Commands.literal("forget")
                                .then(Commands.argument("player", net.minecraft.commands.arguments.GameProfileArgument.gameProfile())
                                        .executes(BSPCommands::forget)))
                        .then(Commands.literal("owner")
                                .executes(BSPCommands::owner))
                        // testing: set a power's level or the tier on the totem you hold (either hand) or, with none held, the placed one you look at
                        .then(Commands.literal("buff")
                                .then(Commands.argument("power", com.mojang.brigadier.arguments.StringArgumentType.word())
                                        .suggests((ctx, b) -> { for (var buff : com.mrgregles.bsp_core.totem.TotemUpgrades.TOTEM_BUFFS) b.suggest(buff.key); return b.buildFuture(); })
                                        .then(Commands.argument("level", com.mojang.brigadier.arguments.IntegerArgumentType.integer(0, 9))
                                                .executes(ctx -> setBuff(ctx.getSource(), com.mojang.brigadier.arguments.StringArgumentType.getString(ctx, "power"), com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(ctx, "level"))))))
                        .then(Commands.literal("tier")
                                .then(Commands.argument("tier", com.mojang.brigadier.arguments.IntegerArgumentType.integer(1, 5))
                                        .executes(ctx -> setTier(ctx.getSource(), com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(ctx, "tier")))))
                        .then(Commands.literal("recloak").executes(ctx -> recloak(ctx.getSource()))))
                // testing: an operator may choose to be treated like any outsider by Cloaking
                .then(TotemForgeCommands.tree())
                .then(Commands.literal("recall")
                        .then(Commands.argument("server", com.mojang.brigadier.arguments.StringArgumentType.word())
                                .executes(ctx -> {
                                    com.mrgregles.bsp_core.totem.RecallService.acceptRemote(ctx.getSource().getPlayerOrException(), com.mojang.brigadier.arguments.StringArgumentType.getString(ctx, "server"));
                                    return 1;
                                })))
                // staff: what a totem wears, and taking it off (the held totem, or with none held the placed one looked at)
                .then(Commands.literal("looks").requires(src -> src.hasPermission(2) || src.getEntity() instanceof ServerPlayer p && com.mrgregles.bsp_core.admin.Admins.isModerator(p))
                        .then(Commands.literal("show").executes(ctx -> looks(ctx.getSource(), false))
                                .then(Commands.argument("player", net.minecraft.commands.arguments.GameProfileArgument.gameProfile())
                                        .executes(ctx -> looksOf(ctx.getSource(), net.minecraft.commands.arguments.GameProfileArgument.getGameProfiles(ctx, "player"), false))))
                        .then(Commands.literal("clear").executes(ctx -> looks(ctx.getSource(), true))
                                .then(Commands.argument("player", net.minecraft.commands.arguments.GameProfileArgument.gameProfile())
                                        .executes(ctx -> looksOf(ctx.getSource(), net.minecraft.commands.arguments.GameProfileArgument.getGameProfiles(ctx, "player"), true)))))
                .then(Commands.literal("cloak").requires(src -> src.hasPermission(2))
                        .then(Commands.literal("see")
                                .executes(ctx -> cloakSee(ctx.getSource(), null))
                                .then(Commands.literal("on").executes(ctx -> cloakSee(ctx.getSource(), true)))
                                .then(Commands.literal("off").executes(ctx -> cloakSee(ctx.getSource(), false)))))
                .then(Commands.literal("score")
                        .then(Commands.literal("top").executes(ctx -> {
                            CommandSourceStack src = ctx.getSource();
                            com.mrgregles.bsp_core.score.ScoreService.refresh(src.getServer());
                            var board = com.mrgregles.bsp_core.score.ScoreService.board();
                            if (board.isEmpty()) {
                                src.sendSuccess(() -> Component.literal("No totems are owned yet."), false);
                            }
                            for (int i = 0; i < Math.min(10, board.size()); i++) {
                                var e = board.get(i);
                                String line = (i + 1) + ". " + e.name() + ": " + e.points() + " points, " + e.totems() + " totems, best tier "
                                        + com.mrgregles.bsp_core.totem.TotemUpgrades.roman(e.bestTier());
                                src.sendSuccess(() -> Component.literal(line), false);
                            }
                            return board.size();
                        }))
                        // what a player's score is made of: the totems here, every server's row on the network, the score set by hand
                        .then(Commands.literal("why")
                                .then(Commands.argument("player", net.minecraft.commands.arguments.GameProfileArgument.gameProfile())
                                        .executes(ctx -> {
                                            CommandSourceStack src = ctx.getSource();
                                            int n = 0;
                                            for (com.mojang.authlib.GameProfile profile : net.minecraft.commands.arguments.GameProfileArgument.getGameProfiles(ctx, "player")) {
                                                for (String line : com.mrgregles.bsp_core.score.ScoreService.explain(src.getServer(), profile.getId())) {
                                                    src.sendSuccess(() -> Component.literal(line), false);
                                                }
                                                n++;
                                            }
                                            return n;
                                        })))
                        // scores set by hand, on top of the totems' points (cleared when a season ends); offline players too
                        .then(Commands.literal("set").requires(src -> src.hasPermission(2))
                                .then(Commands.argument("player", net.minecraft.commands.arguments.GameProfileArgument.gameProfile())
                                        .then(Commands.argument("points", com.mojang.brigadier.arguments.IntegerArgumentType.integer(0))
                                                .executes(ctx -> score(ctx, "set")))))
                        .then(Commands.literal("add").requires(src -> src.hasPermission(2))
                                .then(Commands.argument("player", net.minecraft.commands.arguments.GameProfileArgument.gameProfile())
                                        .then(Commands.argument("points", com.mojang.brigadier.arguments.IntegerArgumentType.integer())
                                                .executes(ctx -> score(ctx, "add")))))
                        .then(Commands.literal("clear").requires(src -> src.hasPermission(2))
                                .then(Commands.argument("player", net.minecraft.commands.arguments.GameProfileArgument.gameProfile())
                                        .executes(ctx -> score(ctx, "clear")))))
                .then(com.mrgregles.bsp_core.bank.BankCommands.admin())
                .then(com.mrgregles.bsp_core.market.MarketCommands.admin())
                .then(com.mrgregles.bsp_core.lottery.LotteryCommands.admin())
                .then(com.mrgregles.bsp_core.shop.ShopCommands.tree())
                .then(TeamCommands.tree())
                .then(KitCommands.tree())
                .then(PlayerCommands.tree())
                .then(SeasonCommands.tree())
                .then(CreditCommands.tree())
                .then(com.mrgregles.bsp_core.link.LinkCommands.tree())
                .then(com.mrgregles.bsp_core.relocation.RelocationCommands.tree())
                .then(Commands.literal("storage").requires(src -> src.hasPermission(2))
                        .then(Commands.literal("status").executes(ctx -> {
                            ctx.getSource().sendSuccess(() -> Component.literal(com.mrgregles.bsp_core.storage.NetworkStorage.status()), false);
                            return 1;
                        }))
                        .then(Commands.literal("test").executes(ctx -> {
                            CommandSourceStack src = ctx.getSource();
                            src.sendSuccess(() -> Component.literal("Trying the database connection..."), false);
                            com.mrgregles.bsp_core.storage.NetworkStorage.test(src.getServer(), line -> src.sendSuccess(() -> Component.literal(line), true));
                            return 1;
                        }))
                        .then(Commands.literal("migrate")
                                .executes(ctx -> migrate(ctx.getSource(), false))
                                .then(Commands.literal("force").executes(ctx -> migrate(ctx.getSource(), true)))));
        // the root is open so any player reaches /bsp discord; every other branch keeps the staff rule the root used to hold
        LiteralArgumentBuilder<CommandSourceStack> bsp = Commands.literal("bsp").then(discord());
        for (CommandNode<CommandSourceStack> branch : staffOnly.getArguments()) {
            ArgumentBuilder<CommandSourceStack, ?> copy = branch.createBuilder();
            java.util.function.Predicate<CommandSourceStack> own = branch.getRequirement();
            copy.requires(src -> staff(src) && own.test(src));
            branch.getChildren().forEach(copy::then);
            bsp.then(copy);
        }
        dispatcher.register(bsp);
    }

    /** Operators and BSP moderators: everything under /bsp except discord. */
    public static boolean staff(CommandSourceStack src) {
        return src.hasPermission(2) || src.getEntity() instanceof ServerPlayer p && com.mrgregles.bsp_core.admin.Admins.isModerator(p);
    }

    /** {@code /bsp discord link | unlink | status}: any player, for Herald's Discord messages. */
    private static LiteralArgumentBuilder<CommandSourceStack> discord() {
        return Commands.literal("discord")
                .then(Commands.literal("link").executes(ctx -> discord(ctx.getSource(), com.mrgregles.bsp_core.discord.DiscordLinks.Action.LINK)))
                .then(Commands.literal("unlink").executes(ctx -> discord(ctx.getSource(), com.mrgregles.bsp_core.discord.DiscordLinks.Action.UNLINK)))
                .then(Commands.literal("status").executes(ctx -> discord(ctx.getSource(), com.mrgregles.bsp_core.discord.DiscordLinks.Action.STATUS)));
    }

    private static int discord(CommandSourceStack src, com.mrgregles.bsp_core.discord.DiscordLinks.Action action) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        com.mrgregles.bsp_core.discord.DiscordLinks.act(src.getPlayerOrException(), action, true);
        return 1;
    }

    /** {@code /bsp looks show|clear}: the look on the totem held in either hand or, with none held, on the placed one looked at. */
    private static int looks(CommandSourceStack src, boolean clear) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer player = src.getPlayerOrException();
        for (net.minecraft.world.InteractionHand hand : net.minecraft.world.InteractionHand.values()) {
            ItemStack held = player.getItemInHand(hand);
            if (TotemInventories.isTotem(held)) {
                var owner = TotemOwner.fromStack(held);
                var look = com.mrgregles.bsp_core.looks.TotemLook.readFor(held.getTag(), owner.map(TotemOwner::uuid).orElse(null));
                return lookReply(src, look, owner.map(TotemOwner::name).orElse("nobody"), "held totem", clear, () -> held.getOrCreateTag().remove(com.mrgregles.bsp_core.looks.TotemLook.TAG));
            }
        }
        var totem = lookedAt(player);
        if (totem == null) {
            src.sendFailure(Component.literal("Hold a Shatter Totem or look at a placed one."));
            return 0;
        }
        return lookReply(src, totem.getLook(), totem.ownerName(), "totem at " + totem.getBlockPos().toShortString(), clear, () -> totem.setLook(null));
    }

    /** {@code /bsp looks show|clear <player>}: a player's dressing, hats and saved looks; or every look of theirs taken off. */
    private static int looksOf(CommandSourceStack src, java.util.Collection<com.mojang.authlib.GameProfile> profiles, boolean clear) {
        var owners = com.mrgregles.bsp_core.looks.LookOwners.get(src.getServer());
        int n = 0;
        for (com.mojang.authlib.GameProfile gp : profiles) {
            String name = gp.getName();
            if (clear) {
                int off = owners.clearPlayer(src.getServer(), gp.getId());
                BSPCore.LOGGER.info("{} cleared every totem look of {} ({} taken off at once here)", src.getTextName(), name, off);
                src.sendSuccess(() -> Component.literal("Cleared " + name + "'s totem looks and saved looks: " + off
                        + " taken off here now, the rest as their totems load or are placed, on every server."), true);
                n++;
                continue;
            }
            var r = owners.record(gp.getId());
            if (r == null) {
                src.sendSuccess(() -> Component.literal(name + " has never had dressing or a hat."), false);
                continue;
            }
            String hats = r.owned.isEmpty() ? "none" : String.join(", ", r.owned);
            String bought = r.bought.isEmpty() ? "none" : String.join(", ", r.bought.keySet());
            String auto = r.plainHat().isEmpty() ? "none" : r.plainHat();
            src.sendSuccess(() -> Component.literal(name + ": dressing " + (r.dressing ? "yes" : "no") + "; hats " + hats + "; bought " + bought
                    + "; hat on undressed totems " + auto + "; " + r.saved.size() + " saved looks."), false);
            n++;
        }
        return n;
    }

    private static int lookReply(CommandSourceStack src, @javax.annotation.Nullable com.mrgregles.bsp_core.looks.TotemLook look, String owner, String what, boolean clear, Runnable takeOff) {
        if (look == null) {
            src.sendSuccess(() -> Component.literal(owner + "'s " + what + " is plain."), false);
            return 0;
        }
        if (!clear) {
            src.sendSuccess(() -> Component.literal(owner + "'s " + what + ": " + look), false);
            return 1;
        }
        takeOff.run();
        BSPCore.LOGGER.info("{} took the look off {}'s {} ({})", src.getTextName(), owner, what, look);
        src.sendSuccess(() -> Component.literal("Took the look off " + owner + "'s " + what + "."), true);
        return 1;
    }

    /** The placed totem the player is looking at, within 8 blocks, or null. */
    @javax.annotation.Nullable
    private static com.mrgregles.bsp_core.totem.ShatterTotemBlockEntity lookedAt(ServerPlayer player) {
        net.minecraft.world.phys.HitResult hit = player.pick(8, 0f, false);
        if (hit instanceof net.minecraft.world.phys.BlockHitResult bh && player.level().getBlockEntity(bh.getBlockPos()) instanceof com.mrgregles.bsp_core.totem.ShatterTotemBlockEntity totem) {
            return totem;
        }
        return null;
    }

    private static int setBuff(CommandSourceStack src, String key, int level) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer player = src.getPlayerOrException();
        com.mrgregles.bsp_core.totem.TotemUpgrades.Buff buff = null;
        for (var b : com.mrgregles.bsp_core.totem.TotemUpgrades.TOTEM_BUFFS) { // a Mob Chamber power is never on a totem
            if (b.key.equalsIgnoreCase(key)) {
                buff = b;
            }
        }
        if (buff == null) {
            src.sendFailure(Component.literal("No power called " + key));
            return 0;
        }
        int lvl = Math.min(level, buff.maxLevel());
        for (net.minecraft.world.InteractionHand hand : net.minecraft.world.InteractionHand.values()) {
            net.minecraft.world.item.ItemStack held = player.getItemInHand(hand);
            if (com.mrgregles.bsp_core.totem.TotemInventories.isTotem(held)) {
                com.mrgregles.bsp_core.totem.TotemUpgrades.setLevel(held, buff, lvl);
                final var fb = buff;
                src.sendSuccess(() -> Component.literal("Held totem: " + fb.key + " set to " + lvl), true);
                return 1;
            }
        }
        var totem = lookedAt(player);
        if (totem == null) {
            src.sendFailure(Component.literal("Hold a totem, or look at a placed one"));
            return 0;
        }
        totem.setUpgradeLevel(buff, lvl);
        final var fb = buff;
        src.sendSuccess(() -> Component.literal("Placed totem: " + fb.key + " set to " + lvl), true);
        return 1;
    }

    /** /bsp score set, add and clear: the answer comes back once the change is stored (on a network, from the database). */
    private static int score(com.mojang.brigadier.context.CommandContext<CommandSourceStack> ctx, String what) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        CommandSourceStack src = ctx.getSource();
        java.util.Collection<com.mojang.authlib.GameProfile> profiles = net.minecraft.commands.arguments.GameProfileArgument.getGameProfiles(ctx, "player");
        if (profiles.size() != 1) {
            src.sendFailure(Component.literal("Name one player"));
            return 0;
        }
        com.mojang.authlib.GameProfile profile = profiles.iterator().next();
        String by = src.getTextName();
        java.util.function.Consumer<com.mrgregles.bsp_core.score.ScoreAdjust.Result> then = r -> {
            if (!r.ok()) {
                src.sendFailure(Component.literal("Could not reach the network database; " + profile.getName() + "'s score is unchanged"));
            } else if (what.equals("clear")) {
                src.sendSuccess(() -> Component.literal(profile.getName() + "'s score is their totems' points again: " + r.score()), true);
            } else {
                src.sendSuccess(() -> Component.literal(profile.getName() + "'s score is now " + r.score() + " (" + (r.adjust() > 0 ? "+" : "") + r.adjust()
                        + " on top of their totems, cleared when the season ends)"), true);
            }
        };
        switch (what) {
            case "set" -> com.mrgregles.bsp_core.score.ScoreAdjust.set(src.getServer(), profile.getId(), com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(ctx, "points"), by, then);
            case "add" -> com.mrgregles.bsp_core.score.ScoreAdjust.add(src.getServer(), profile.getId(), com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(ctx, "points"), by, then);
            default -> com.mrgregles.bsp_core.score.ScoreAdjust.clear(src.getServer(), profile.getId(), by, then);
        }
        return 1;
    }

    private static int setTier(CommandSourceStack src, int tier) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer player = src.getPlayerOrException();
        for (net.minecraft.world.InteractionHand hand : net.minecraft.world.InteractionHand.values()) {
            net.minecraft.world.item.ItemStack held = player.getItemInHand(hand);
            if (com.mrgregles.bsp_core.totem.TotemInventories.isTotem(held)) {
                com.mrgregles.bsp_core.totem.TotemUpgrades.setTier(held, tier - 1);
                src.sendSuccess(() -> Component.literal("Held totem set to Tier " + com.mrgregles.bsp_core.totem.TotemUpgrades.roman(tier - 1)), true);
                return 1;
            }
        }
        var totem = lookedAt(player);
        if (totem == null) {
            src.sendFailure(Component.literal("Hold a totem, or look at a placed one"));
            return 0;
        }
        totem.setTier(tier - 1);
        src.sendSuccess(() -> Component.literal("Placed totem set to Tier " + com.mrgregles.bsp_core.totem.TotemUpgrades.roman(tier - 1)), true);
        return 1;
    }

    /** Takes the Cloaking snapshot again on the totem looked at, so a test base built after the cloak came on can be hidden. */
    /** {@code /bsp cloak see [on|off]}: whether this operator sees through cloaks (on, the default) or sees them like an outsider (off). */
    private static int cloakSee(CommandSourceStack src, @javax.annotation.Nullable Boolean see) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var player = src.getPlayerOrException();
        if (see != null) {
            com.mrgregles.bsp_core.totem.CloakBlind.set(player, !see);
        }
        boolean sees = !com.mrgregles.bsp_core.totem.CloakBlind.isBlind(player);
        src.sendSuccess(() -> Component.literal(sees ? "You see through cloaks, as an operator. /bsp cloak see off to see them like an outsider."
                : "You see cloaks like an outsider (takes effect within two seconds). /bsp cloak see on to see through them again."), false);
        return 1;
    }

    private static int recloak(CommandSourceStack src) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var totem = lookedAt(src.getPlayerOrException());
        if (totem == null) {
            src.sendFailure(Component.literal("Look at a placed totem"));
            return 0;
        }
        totem.recloak();
        src.sendSuccess(() -> Component.literal(totem.cloak() == null ? "That totem has no Cloaking" : "Cloak snapshot taken again"), true);
        return 1;
    }

    private static int migrate(CommandSourceStack src, boolean force) {
        src.sendSuccess(() -> Component.literal("Copying this server's local records to the database..."), true);
        com.mrgregles.bsp_core.storage.NetworkStorage.migrate(src.getServer(), force,
                lines -> lines.forEach(line -> src.sendSuccess(() -> Component.literal(line), true)));
        return 1;
    }

    private static int give(CommandContext<CommandSourceStack> ctx) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        com.mrgregles.bsp_core.totem.NoTotemServers.warnAdmin(ctx.getSource());
        ServerPlayer target = EntityArgument.getPlayer(ctx, "player");
        FirstJoinHandler.grant(target, TotemLedger.get(ctx.getSource().getServer()));
        ctx.getSource().sendSuccess(() -> Component.translatable("command.bsp_core.totem.give", target.getDisplayName()), true);
        return 1;
    }

    /** Demo Totems for an admin; a player who is not an admin gets none. */
    private static int giveDemo(CommandSourceStack source, ServerPlayer target, int count) {
        String why = com.mrgregles.bsp_core.demo.DemoTotems.give(target, count);
        if (why != null) {
            source.sendFailure(Component.translatable(why, target.getDisplayName()));
            return 0;
        }
        source.sendSuccess(() -> Component.translatable("command.bsp_core.demo.given", count, target.getDisplayName()), true);
        return count;
    }

    private static int reset(CommandContext<CommandSourceStack> ctx) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        com.mrgregles.bsp_core.totem.NoTotemServers.warnAdmin(ctx.getSource());
        ServerPlayer target = EntityArgument.getPlayer(ctx, "player");
        TotemLedger.get(ctx.getSource().getServer()).clearGranted(target.getUUID());
        com.mrgregles.bsp_core.storage.NetworkStorage.clearGrant(target.getUUID());
        PlayerPersistent.setTotemGranted(target, false);
        ctx.getSource().sendSuccess(() -> Component.translatable("command.bsp_core.totem.reset", target.getDisplayName()), true);
        return 1;
    }

    /** A clean slate for a player: carried and placed totems gone, every record forgotten, a fresh first-join totem given. */
    private static int wipe(CommandContext<CommandSourceStack> ctx) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        com.mrgregles.bsp_core.totem.NoTotemServers.warnAdmin(ctx.getSource());
        ServerPlayer target = EntityArgument.getPlayer(ctx, "player");
        var r = com.mrgregles.bsp_core.totem.TotemWipe.wipe(target);
        String line = target.getGameProfile().getName() + ": " + r.carried() + " carried and " + r.placed() + " placed totems gone, " + r.forgotten() + " ledger records and "
                + r.logoutRecords() + " logout placements forgotten" + (r.owedDropped() ? ", owed items dropped" : "") + (r.scoreCleared() ? com.mrgregles.bsp_core.storage.NetworkStorage.enabled() ? ", any score set by hand cleared on the network (a failure is logged)" : ", the score set by hand cleared" : "") + "; a fresh Tier I totem given, as on a first join.";
        ctx.getSource().sendSuccess(() -> Component.literal(line), true);
        return 1;
    }

    private static int forget(CommandContext<CommandSourceStack> ctx) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        int n = 0;
        for (com.mojang.authlib.GameProfile profile : net.minecraft.commands.arguments.GameProfileArgument.getGameProfiles(ctx, "player")) {
            var r = com.mrgregles.bsp_core.totem.TotemWipe.forget(ctx.getSource().getServer(), profile.getId());
            String line = profile.getName() + ": " + r.carried() + " carried and " + r.placed() + " placed totems gone, " + r.forgotten() + " ledger records and "
                    + r.logoutRecords() + " logout placements forgotten" + (r.owedDropped() ? ", owed items dropped" : "") + (r.scoreCleared() ? com.mrgregles.bsp_core.storage.NetworkStorage.enabled() ? ", any score set by hand cleared on the network (a failure is logged)" : ", the score set by hand cleared" : "") + "; nothing given back.";
            ctx.getSource().sendSuccess(() -> Component.literal(line), true);
            n++;
        }
        return n;
    }

    private static int locate(CommandContext<CommandSourceStack> ctx) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer target = EntityArgument.getPlayer(ctx, "player");
        var positions = TotemLedger.get(ctx.getSource().getServer()).placedFor(target.getUUID());
        if (positions.isEmpty()) {
            ctx.getSource().sendSuccess(() -> Component.translatable("command.bsp_core.totem.locate.none", target.getDisplayName()), false);
            return 0;
        }
        for (GlobalPos own : positions) {
            GlobalPos pos = com.mrgregles.bsp_core.compat.BspMobileBridge.world(ctx.getSource().getServer(), own); // aboard a construct: where that is
            ctx.getSource().sendSuccess(() -> Component.translatable("command.bsp_core.totem.locate.entry",
                    target.getDisplayName(), pos.pos().getX(), pos.pos().getY(), pos.pos().getZ(), pos.dimension().location().toString()), false);
        }
        return positions.size();
    }

    private static int owner(CommandContext<CommandSourceStack> ctx) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer self = ctx.getSource().getPlayerOrException();
        ItemStack held = self.getMainHandItem();
        if (!TotemInventories.isTotem(held)) {
            ctx.getSource().sendFailure(Component.translatable("command.bsp_core.totem.owner.not_holding"));
            return 0;
        }
        Component msg = TotemOwner.fromStack(held)
                .map(o -> Component.translatable("command.bsp_core.totem.owner.result", o.name(), o.uuid().toString()))
                .orElse(Component.translatable("tooltip.bsp_core.shatter_totem.unowned"));
        ctx.getSource().sendSuccess(() -> msg, false);
        return 1;
    }
}
