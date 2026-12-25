package com.mrgregles.bsp_core.relocation;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mrgregles.bsp_core.BSPConfig;
import com.mrgregles.bsp_core.admin.Admins;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;
import java.io.IOException;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * {@code /bsp relocation ...}:
 * <ul>
 *   <li>{@code test <x1 y1 z1> <x2 y2 z2> <dx> <dy> <dz>} (admins): moves the box between the two corners by the offset, with the
 *   move engine alone (no core, pylons or costs). It refuses unbreakable blocks and blocks of other mods in the box, and a landing
 *   that is not clear (air, or what a placed block replaces, and no block entity). Both places must be loaded.</li>
 *   <li>{@code list} and {@code info <id>} (moderators): the backups of moves ({@link Backups}).</li>
 *   <li>{@code restore <id>} (admins): puts a moved base back ({@link Restorer}).</li>
 *   <li>{@code rollback <id>} (admins): what a full rollback would do; {@code confirm} runs it, {@code confirm replace} also when
 *   something was built at the old place since. {@code undo <id>}: the same for undoing a rollback.</li>
 *   <li>{@code lock <id>} and {@code unlock <id>} (admins): a locked backup is never deleted.</li>
 *   <li>{@code forget <id>} (admins): deletes a backup; for a move that did not finish it also lets both places go, and needs
 *   {@code confirm}.</li>
 * </ul>
 */
public final class RelocationCommands {
    private RelocationCommands() {}

    private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault());
    private static final SuggestionProvider<CommandSourceStack> IDS = (ctx, b) ->
            SharedSuggestionProvider.suggest(Backups.list(ctx.getSource().getServer()).stream().map(j -> j.id), b);

    private static boolean admin(CommandSourceStack src) {
        return src.hasPermission(2) || src.getEntity() instanceof ServerPlayer p && Admins.isAdmin(p);
    }

    /** The branch; /bsp lets staff (moderators and admins) in, and the branches that change the world ask for an admin. */
    public static LiteralArgumentBuilder<CommandSourceStack> tree() {
        return Commands.literal("relocation")
                .then(Commands.literal("list").executes(ctx -> list(ctx.getSource())))
                .then(Commands.literal("info").then(Commands.argument("id", StringArgumentType.word()).suggests(IDS)
                        .executes(ctx -> info(ctx.getSource(), StringArgumentType.getString(ctx, "id")))))
                .then(Commands.literal("restore").requires(RelocationCommands::admin)
                        .then(Commands.argument("id", StringArgumentType.word()).suggests(IDS)
                                .executes(ctx -> restore(ctx.getSource(), StringArgumentType.getString(ctx, "id")))))
                .then(rollback("rollback", false))
                .then(rollback("undo", true))
                .then(lock("lock", true))
                .then(lock("unlock", false))
                .then(Commands.literal("forget").requires(RelocationCommands::admin)
                        .then(Commands.argument("id", StringArgumentType.word()).suggests(IDS)
                                .executes(ctx -> forget(ctx.getSource(), StringArgumentType.getString(ctx, "id"), false))
                                .then(Commands.literal("confirm")
                                        .executes(ctx -> forget(ctx.getSource(), StringArgumentType.getString(ctx, "id"), true)))))
                .then(Commands.literal("test").requires(RelocationCommands::admin)
                        .then(Commands.argument("from", BlockPosArgument.blockPos())
                                .then(Commands.argument("to", BlockPosArgument.blockPos())
                                        .then(Commands.argument("dx", IntegerArgumentType.integer(-30_000_000, 30_000_000))
                                                .then(Commands.argument("dy", IntegerArgumentType.integer(-4096, 4096))
                                                        .then(Commands.argument("dz", IntegerArgumentType.integer(-30_000_000, 30_000_000))
                                                                .executes(RelocationCommands::test)))))));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> rollback(String name, boolean undo) {
        return Commands.literal(name).requires(RelocationCommands::admin)
                .then(Commands.argument("id", StringArgumentType.word()).suggests(IDS)
                        .executes(ctx -> preview(ctx.getSource(), StringArgumentType.getString(ctx, "id"), undo))
                        .then(Commands.literal("confirm")
                                .executes(ctx -> rollback(ctx.getSource(), StringArgumentType.getString(ctx, "id"), undo, false))
                                .then(Commands.literal("replace")
                                        .executes(ctx -> rollback(ctx.getSource(), StringArgumentType.getString(ctx, "id"), undo, true)))));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> lock(String name, boolean locked) {
        return Commands.literal(name).requires(RelocationCommands::admin)
                .then(Commands.argument("id", StringArgumentType.word()).suggests(IDS)
                        .executes(ctx -> answer(ctx.getSource(), BackupActions.lock(ctx.getSource().getServer(), StringArgumentType.getString(ctx, "id"),
                                locked, ctx.getSource().getTextName()))));
    }

    private static int answer(CommandSourceStack src, BackupActions.Result r) {
        if (!r.ok()) {
            src.sendFailure(Component.literal(r.message()));
            return 0;
        }
        src.sendSuccess(() -> Component.literal(r.message()), true);
        return 1;
    }

    private static int preview(CommandSourceStack src, String id, boolean undo) {
        RollbackPreview.start(src.getServer(), id, undo, p -> {
            if (!p.possible()) {
                p.lines().forEach(l -> src.sendFailure(Component.literal(l)));
                return;
            }
            p.lines().forEach(l -> src.sendSuccess(() -> Component.literal(l).withStyle(l.startsWith("NOT covered") ? ChatFormatting.RED : ChatFormatting.GRAY), false));
            String type = "/bsp relocation " + (undo ? "undo " : "rollback ") + id + " confirm" + (p.built > 0 ? " replace" : "");
            src.sendSuccess(() -> Component.literal("Nothing has changed yet. To run it, type " + type).withStyle(ChatFormatting.YELLOW), false);
        });
        return 1;
    }

    private static int rollback(CommandSourceStack src, String id, boolean undo, boolean replace) {
        return answer(src, BackupActions.rollback(src.getServer(), id, undo, src.getTextName(), replace, line -> src.sendSuccess(() -> Component.literal(line), true)));
    }

    /** The state in words: a full rollback and a plain restore both end RESTORED. */
    private static String state(CommandSourceStack src, RelocationJournal j) {
        String s = j.state == RelocationJournal.State.RESTORED && j.rollback != null ? "ROLLED BACK" : String.valueOf(j.state);
        return s + (Backups.lockedBy(src.getServer(), j.id) != null ? " (locked)" : "");
    }

    private static int test(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        CommandSourceStack src = ctx.getSource();
        ServerLevel level = src.getLevel();
        Box box = Box.of(level.dimension(), BlockPosArgument.getLoadedBlockPos(ctx, "from"), BlockPosArgument.getLoadedBlockPos(ctx, "to"));
        Vec3i offset = new Vec3i(IntegerArgumentType.getInteger(ctx, "dx"), IntegerArgumentType.getInteger(ctx, "dy"), IntegerArgumentType.getInteger(ctx, "dz"));
        String why = BlockMover.refusal(level, box, offset);
        if (why == null) {
            why = notLoaded(level, box, offset);
        }
        if (why == null) {
            why = blocked(level, box, offset);
        }
        if (why != null) {
            String line = why;
            src.sendFailure(Component.literal(line));
            return 0;
        }
        int budget = BSPConfig.getOr(BSPConfig.RELOCATION_BLOCKS_PER_TICK, 8192);
        src.sendSuccess(() -> Component.literal("Moving " + box + " by " + offset.toShortString() + " (" + box.volume() + " positions, "
                + budget + " a tick)."), true);
        BlockMover.start(level, box, offset, budget, src.getTextName(), m -> src.sendSuccess(() -> Component.literal(
                (m.phase() == BlockMover.Phase.DONE ? "Moved (" + m.id + "): "
                        : m.waitsForRestore() ? "The move " + m.id + " FAILED partway; both places are frozen. Run /bsp relocation restore " + m.id + ": "
                        : m.refusal() != null ? "The move did not start: " + m.refusal() + " "
                        : "The move FAILED with nothing changed (see the server log): ") + m.stats.summary()), true));
        return 1;
    }

    private static int list(CommandSourceStack src) {
        List<RelocationJournal> all = Backups.list(src.getServer());
        if (all.isEmpty()) {
            src.sendSuccess(() -> Component.literal("No base moves are backed up."), false);
            return 0;
        }
        src.sendSuccess(() -> Component.literal("Base move backups, newest first (" + all.size() + "):"), false);
        int shown = 0;
        for (RelocationJournal j : all) {
            if (shown++ == 20) {
                int more = all.size() - 20;
                src.sendSuccess(() -> Component.literal("...and " + more + " older."), false);
                break;
            }
            String line = j.id + "  " + state(src, j) + "  " + WHEN.format(Instant.ofEpochMilli(j.started)) + "  by " + j.who + "  " + j.from()
                    + " by " + j.offset().toShortString() + "  " + j.blocks + " blocks";
            src.sendSuccess(() -> Component.literal(line).withStyle(j.state.unfinished() ? ChatFormatting.RED : ChatFormatting.GRAY), false);
        }
        return all.size();
    }

    private static int info(CommandSourceStack src, String id) {
        RelocationJournal j = Backups.journal(src.getServer(), id);
        if (j == null) {
            src.sendFailure(Component.literal("No backup called " + id + "."));
            return 0;
        }
        List<String> lines = new ArrayList<>();
        lines.add("Base move " + j.id + ": " + state(src, j) + (j.state.unfinished() ? " (did not finish: both places are frozen)" : ""));
        lines.add("By " + j.who + " at " + WHEN.format(Instant.ofEpochMilli(j.started)) + ", last step at " + WHEN.format(Instant.ofEpochMilli(j.updated)));
        lines.add("From " + j.from() + " to " + j.to() + " (by " + j.offset().toShortString() + ")");
        lines.add(j.positions + " positions: " + j.blocks + " blocks, " + j.blockEntities + " with data, " + j.entities + " entities moved");
        if (!j.topBlocks.isEmpty()) {
            StringBuilder top = new StringBuilder("Most: ");
            j.topBlocks.forEach((k, v) -> top.append(top.length() > 6 ? ", " : "").append(v).append(' ').append(k));
            lines.add(top.toString());
        }
        StringBuilder steps = new StringBuilder("Steps:");
        for (RelocationJournal.Step s : j.steps) {
            steps.append(' ').append(s.state);
        }
        lines.add(steps.toString());
        if (j.error != null) {
            lines.add("Error: " + j.error);
        }
        String locked = Backups.lockedBy(src.getServer(), id);
        if (locked != null) {
            lines.add("Locked by " + locked + ": kept until it is unlocked");
        }
        if (j.rollback != null && j.rollback.undoWho != null && !j.rollback.undoing) {
            lines.add("A rollback was asked to be undone by " + j.rollback.undoWho + " at " + WHEN.format(Instant.ofEpochMilli(j.rollback.undoAt)));
        }
        if (j.restore != null) {
            RelocationJournal.Restore r = j.restore;
            lines.add((j.rollback != null ? "Rolled back in full by " : "Restored by ") + r.who + ": " + r.putBack + " put back, " + r.movedBack + " moved back, " + r.entities + " entities, "
                    + r.landingCleared + " landing positions given back, " + r.kept + " left as they were" + keptList(r));
        }
        for (String line : lines) {
            src.sendSuccess(() -> Component.literal(line), false);
        }
        return 1;
    }

    private static String keptList(RelocationJournal.Restore r) {
        return BackupActions.keptList(r);
    }

    private static int restore(CommandSourceStack src, String id) {
        BackupActions.Result r = BackupActions.restore(src.getServer(), id, src.getTextName(), line -> src.sendSuccess(() -> Component.literal(line), true));
        if (!r.ok()) {
            src.sendFailure(Component.literal(r.message()));
            return 0;
        }
        src.sendSuccess(() -> Component.literal(r.message()), true);
        return 1;
    }

    private static int forget(CommandSourceStack src, String id, boolean confirm) {
        BackupActions.Result r = BackupActions.forget(src.getServer(), id, confirm);
        if (!r.ok()) {
            src.sendFailure(Component.literal(r.message().replace("Confirm to do that.", "Type /bsp relocation forget " + id + " confirm to do that.")));
            return 0;
        }
        src.sendSuccess(() -> Component.literal(r.message()), true);
        return 1;
    }

    @Nullable
    static String notLoaded(ServerLevel level, Box box, Vec3i offset) {
        for (Box b : new Box[] {box, box.offset(offset)}) {
            for (int cx = b.minChunkX(); cx <= b.maxChunkX(); cx++) {
                for (int cz = b.minChunkZ(); cz <= b.maxChunkZ(); cz++) {
                    if (level.getChunkSource().getChunkNow(cx, cz) == null) {
                        return "Chunk " + cx + ", " + cz + " is not loaded: stand near both places first.";
                    }
                }
            }
        }
        return null;
    }

    /** What in the box may not move, or what blocks the landing, in one line; null when the move may start. */
    @Nullable
    static String blocked(ServerLevel level, Box box, Vec3i offset) {
        Map<String, Integer> stays = new TreeMap<>();
        Map<String, Integer> inTheWay = new TreeMap<>();
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        BlockPos.MutableBlockPos dst = new BlockPos.MutableBlockPos();
        for (int i = 0; i < box.volume(); i++) {
            box.pos(i, at);
            BlockState s = level.getBlockState(at);
            if (!s.isAir()) {
                String id = String.valueOf(ForgeRegistries.BLOCKS.getKey(s.getBlock()));
                boolean vanilla = id.startsWith("minecraft:");
                if (vanilla ? s.getDestroySpeed(level, at) < 0 : !id.startsWith("bsp_core:")) { // BSP-Core's own: BspCoreHandler decides
                    stays.merge(id, 1, Integer::sum);
                }
            }
            dst.setWithOffset(at, offset);
            BlockState d = level.getBlockState(dst);
            if (!d.isAir() && (!d.canBeReplaced() || d.hasBlockEntity())) {
                inTheWay.merge(String.valueOf(ForgeRegistries.BLOCKS.getKey(d.getBlock())), 1, Integer::sum);
            }
        }
        if (!stays.isEmpty()) {
            return "These can't move yet (unbreakable, or not a vanilla or BSP-Core block): " + list(stays);
        }
        if (!inTheWay.isEmpty()) {
            return "The landing is not clear: " + list(inTheWay);
        }
        return null;
    }

    private static String list(Map<String, Integer> counts) {
        StringBuilder b = new StringBuilder();
        int shown = 0;
        for (var e : counts.entrySet()) {
            if (shown++ == 6) {
                b.append(", and ").append(counts.size() - 6).append(" more kinds");
                break;
            }
            if (b.length() > 0) {
                b.append(", ");
            }
            b.append(e.getValue()).append(" ").append(e.getKey());
        }
        return b.toString();
    }
}
