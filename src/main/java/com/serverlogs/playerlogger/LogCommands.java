package com.serverlogs.playerlogger;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.function.Predicate;
import java.util.regex.Pattern;

/** All /plog commands. Texts are English by default, Russian with language=ru_ru. */
public final class LogCommands {
    private static final int MAX_LINES = 30;
    private static final DateTimeFormatter OUT = DateTimeFormatter.ofPattern("dd.MM HH:mm:ss");

    private LogCommands() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("plog")
                .requires(Access::isModer)
                .then(Commands.literal("pos")
                        .then(playerArg()
                                .executes(c -> pos(c, 10))
                                .then(Commands.argument("minutes", IntegerArgumentType.integer(1, 60 * 24 * 7))
                                        .executes(c -> pos(c, IntegerArgumentType.getInteger(c, "minutes"))))))
                .then(Commands.literal("at")
                        .then(playerArg()
                                .then(Commands.argument("time", StringArgumentType.greedyString())
                                        .executes(LogCommands::at))))
                .then(Commands.literal("chest")
                        .then(Commands.argument("pos", BlockPosArgument.blockPos())
                                .executes(LogCommands::chest)))
                .then(Commands.literal("taken")
                        .then(playerArg().executes(LogCommands::taken)))
                .then(Commands.literal("opened")
                        .then(playerArg().executes(LogCommands::opened)))
                .then(Commands.literal("inv")
                        .then(Commands.argument("target", EntityArgument.player())
                                .executes(c -> {
                                    InventoryView.showInventory(c.getSource(), EntityArgument.getPlayer(c, "target"));
                                    return 1;
                                })))
                .then(Commands.literal("ender")
                        .then(Commands.argument("target", EntityArgument.player())
                                .executes(c -> {
                                    InventoryView.showEnderChest(c.getSource(), EntityArgument.getPlayer(c, "target"));
                                    return 1;
                                })))
                .then(Commands.literal("status").executes(LogCommands::status))
                .then(Commands.literal("language")
                        .requires(Access::isAdmin)
                        .executes(LogCommands::languageShow)
                        .then(Commands.literal("en_us").executes(c -> language(c, "en_us")))
                        .then(Commands.literal("ru_ru").executes(c -> language(c, "ru_ru"))))
                .then(Commands.literal("clear")
                        .requires(Access::isAdmin)
                        .executes(c -> {
                            c.getSource().sendSuccess(() -> Component.literal(Msg.t(
                                    "This deletes ALL logs (chests, kills, positions). To confirm: /plog clear confirm",
                                    "Это удалит ВСЕ логи (сундуки, убийства, координаты). Для подтверждения: /plog clear confirm"))
                                    .withStyle(ChatFormatting.RED), false);
                            return 1;
                        })
                        .then(Commands.literal("confirm").executes(LogCommands::clear)))
                .then(Commands.literal("access")
                        .requires(Access::isAdmin)
                        .then(Commands.literal("list").executes(LogCommands::accessList))
                        .then(Commands.literal("add")
                                .then(playerArg()
                                        .then(Commands.literal("moder").executes(c -> accessAdd(c, Access.Role.MODER)))
                                        .then(Commands.literal("admin").executes(c -> accessAdd(c, Access.Role.ADMIN)))))
                        .then(Commands.literal("remove")
                                .then(playerArg()
                                        .suggests((c, b) -> SharedSuggestionProvider.suggest(
                                                Access.list().stream().map(Access.Entry::name).toList(), b))
                                        .executes(LogCommands::accessRemove))))
                .then(Commands.literal("tnt")
                        .executes(c -> explosions(c, null))
                        .then(playerArg().executes(c -> explosions(c, StringArgumentType.getString(c, "player")))))
                .then(Commands.literal("kills")
                        .executes(c -> kills(c, null))
                        .then(playerArg().executes(c -> kills(c, StringArgumentType.getString(c, "player"))))));
    }

    private static RequiredArgumentBuilder<CommandSourceStack, String> playerArg() {
        return Commands.argument("player", StringArgumentType.word())
                .suggests((c, b) -> SharedSuggestionProvider.suggest(c.getSource().getOnlinePlayerNames(), b));
    }

    // ----- log queries -----

    private static int pos(CommandContext<CommandSourceStack> c, int minutes) {
        String player = StringArgumentType.getString(c, "player");
        LocalDateTime from = LocalDateTime.now().minusMinutes(minutes);
        Predicate<String> who = startsWithName(player);
        return query(c, LogStore.POSITIONS, e -> !e.time().isBefore(from) && who.test(e.text()),
                Msg.t("Positions of " + player + " in the last " + minutes + " min",
                        "Позиции " + player + " за " + minutes + " мин"));
    }

    private static int at(CommandContext<CommandSourceStack> c) {
        String player = StringArgumentType.getString(c, "player");
        // "14:30" = today; "14:30 yesterday" / "14:30 вчера" / "14:30 1" = one day ago
        String[] parts = StringArgumentType.getString(c, "time").trim().split("\\s+");
        LocalDateTime center;
        try {
            int daysAgo = 0;
            if (parts.length > 1) {
                daysAgo = parts[1].equalsIgnoreCase("вчера") || parts[1].equalsIgnoreCase("yesterday")
                        ? 1 : Integer.parseInt(parts[1]);
            }
            String[] hm = parts[0].split("[:.]");
            center = LocalDate.now().minusDays(daysAgo).atTime(Integer.parseInt(hm[0]), Integer.parseInt(hm[1]));
        } catch (Exception ex) {
            c.getSource().sendFailure(Component.literal(Msg.t(
                    "Example: /plog at Steve 14:30  or  /plog at Steve 14:30 yesterday",
                    "Пример: /plog at Steve 14:30  или  /plog at Steve 14:30 вчера")));
            return 0;
        }
        LocalDateTime from = center.minusMinutes(2);
        LocalDateTime to = center.plusMinutes(2);
        Predicate<String> who = startsWithName(player);
        return query(c, LogStore.POSITIONS,
                e -> !e.time().isBefore(from) && !e.time().isAfter(to) && who.test(e.text()),
                Msg.t("Positions of " + player + " around " + center.format(OUT) + " (±2 min)",
                        "Позиции " + player + " около " + center.format(OUT) + " (±2 мин)"));
    }

    private static int chest(CommandContext<CommandSourceStack> c) {
        BlockPos p = BlockPosArgument.getBlockPos(c, "pos");
        Pattern coords = Pattern.compile("(^|\\s)" + Pattern.quote(PlayerLogger.xyz(p)) + "($|[\\s,.])");
        return query(c, LogStore.CHESTS, e -> coords.matcher(e.text()).find(),
                Msg.t("History of container ", "История контейнера ") + PlayerLogger.xyz(p));
    }

    private static int opened(CommandContext<CommandSourceStack> c) {
        String player = StringArgumentType.getString(c, "player");
        Predicate<String> who = startsWithName(player);
        return query(c, LogStore.CHESTS, e -> who.test(e.text()),
                Msg.t("Containers used by ", "Что открывал ") + player);
    }

    private static int taken(CommandContext<CommandSourceStack> c) {
        String player = StringArgumentType.getString(c, "player");
        Predicate<String> who = startsWithName(player);
        // both languages, in case the language was changed while logs existed
        return query(c, LogStore.CHESTS, e -> who.test(e.text())
                        && (e.text().contains(" took from ") || e.text().contains(" взял из ")),
                Msg.t("What " + player + " took from containers", "Что " + player + " взял из сундуков"));
    }

    private static int explosions(CommandContext<CommandSourceStack> c, String player) {
        Predicate<String> who = player == null ? s -> true : containsName(player);
        return query(c, LogStore.EXPLOSIONS, e -> who.test(e.text()),
                player == null ? Msg.t("Explosions", "Взрывы")
                        : Msg.t("Explosions caused by ", "Взрывы, которые устроил ") + player);
    }

    private static int kills(CommandContext<CommandSourceStack> c, String player) {
        Predicate<String> who = player == null ? s -> true : containsName(player);
        return query(c, LogStore.KILLS, e -> who.test(e.text()),
                player == null ? Msg.t("Kills and deaths", "Убийства и смерти")
                        : Msg.t("Kills and deaths involving ", "Убийства и смерти с участием ") + player);
    }

    // ----- access -----

    private static String roleName(Access.Role role) {
        return role == Access.Role.ADMIN ? Msg.t("admin", "админ") : Msg.t("moderator", "модер");
    }

    private static int accessAdd(CommandContext<CommandSourceStack> c, Access.Role role) {
        CommandSourceStack src = c.getSource();
        String name = StringArgumentType.getString(c, "player");
        ServerPlayer online = src.getServer().getPlayerList().getPlayerByName(name);
        if (online != null) name = online.getScoreboardName(); // correct letter case
        Access.set(name, online == null ? null : online.getUUID(), role);
        resendCommands(online);
        String roleName = roleName(role);
        String msg = Msg.t(name + " is now a PlayLog " + roleName, name + " теперь " + roleName + " логов")
                + (online == null ? Msg.t(" (player is offline — it will work when they join)",
                        " (игрок не в сети — права заработают, когда он зайдёт)") : "");
        src.sendSuccess(() -> Component.literal(msg).withStyle(ChatFormatting.GREEN), true);
        if (online != null && online != src.getEntity()) {
            online.sendSystemMessage(Component.literal(Msg.t(
                    "You are now a PlayLog " + roleName + ". Commands: /plog",
                    "Тебе выдали права: " + roleName + " логов. Команды: /plog")).withStyle(ChatFormatting.GREEN));
        }
        return 1;
    }

    private static int accessRemove(CommandContext<CommandSourceStack> c) {
        CommandSourceStack src = c.getSource();
        String name = StringArgumentType.getString(c, "player");
        ServerPlayer online = src.getServer().getPlayerList().getPlayerByName(name);
        if (!Access.remove(name, online == null ? null : online.getUUID())) {
            src.sendFailure(Component.literal(Msg.t(name + " is not a PlayLog moderator/admin",
                    name + " нет в списке модеров/админов логов")));
            return 0;
        }
        resendCommands(online);
        src.sendSuccess(() -> Component.literal(Msg.t("Removed PlayLog access from " + name,
                "У " + name + " забраны права на логи")).withStyle(ChatFormatting.YELLOW), true);
        return 1;
    }

    private static int accessList(CommandContext<CommandSourceStack> c) {
        CommandSourceStack src = c.getSource();
        List<Access.Entry> list = Access.list();
        src.sendSuccess(() -> Component.literal(Msg.t("=== /plog access (", "=== Доступ к /plog (") + list.size() + ") ===")
                .withStyle(ChatFormatting.GOLD), false);
        if (list.isEmpty()) {
            src.sendSuccess(() -> Component.literal(Msg.t("list is empty (server operators always have access)",
                            "список пуст (операторы сервера имеют доступ и так)"))
                    .withStyle(ChatFormatting.GRAY), false);
        }
        for (Access.Entry e : list) {
            String line = roleName(e.role()) + "  " + e.name();
            src.sendSuccess(() -> Component.literal(line), false);
        }
        return 1;
    }

    /** So the player gets/loses /plog suggestions right away, without rejoining. */
    private static void resendCommands(ServerPlayer p) {
        if (p != null) p.level().getServer().getCommands().sendCommands(p);
    }

    // ----- language -----

    private static int languageShow(CommandContext<CommandSourceStack> c) {
        String cur = PlayerLogger.config().language;
        c.getSource().sendSuccess(() -> Component.literal(Msg.t(
                "PlayLog language: " + cur + ". Change: /plog language en_us  or  /plog language ru_ru",
                "Язык PlayLog: " + cur + ". Сменить: /plog language en_us  или  /plog language ru_ru"))
                .withStyle(ChatFormatting.YELLOW), false);
        return 1;
    }

    private static int language(CommandContext<CommandSourceStack> c, String lang) {
        PlayerLogger.setLanguage(lang);
        c.getSource().sendSuccess(() -> Component.literal(Msg.t(
                "PlayLog language set to English. New log entries will be in English.",
                "Язык PlayLog: русский. Новые записи в логах будут на русском."))
                .withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    // ----- clear / status -----

    private static int clear(CommandContext<CommandSourceStack> c) {
        CommandSourceStack src = c.getSource();
        LogStore store = PlayerLogger.store();
        if (store == null) return 0;
        String who = src.getTextName();
        store.clearAll().whenComplete((days, err) -> src.getServer().execute(() -> {
            if (err != null) {
                src.sendFailure(Component.literal(Msg.t("Clear failed: ", "Ошибка очистки: ") + err.getMessage()));
            } else {
                src.sendSuccess(() -> Component.literal(Msg.t(
                                "All logs deleted (" + days + " days). By: " + who,
                                "Все логи удалены (" + days + " дн.). Очистил: " + who))
                        .withStyle(ChatFormatting.GREEN), true);
            }
        }));
        return 1;
    }

    private static int status(CommandContext<CommandSourceStack> c) {
        CommandSourceStack src = c.getSource();
        LogStore store = PlayerLogger.store();
        if (store == null) return 0;
        store.nextAutoClear().whenComplete((next, err) -> src.getServer().execute(() -> {
            int h = store.retentionHours();
            String nextText = next == null ? "?" : next.format(OUT);
            String text = Msg.t("Logs: ", "Логи: ") + store.root()
                    + Msg.t("\nCleared every " + h + " h", "\nОчистка каждые " + h + " ч")
                    + (PlayerLogger.config().fullClear
                        ? Msg.t(", next full clear: ", ", следующая полная очистка: ") + nextText
                        : Msg.t(", entries older than " + h + " h are deleted", ", удаляются записи старше " + h + " ч"))
                    + Msg.t("\nLanguage: ", "\nЯзык: ") + PlayerLogger.config().language;
            src.sendSuccess(() -> Component.literal(text).withStyle(ChatFormatting.YELLOW), false);
        }));
        return 1;
    }

    // ----- common -----

    private static int query(CommandContext<CommandSourceStack> c, String category,
                             Predicate<LogStore.Entry> filter, String title) {
        CommandSourceStack src = c.getSource();
        LogStore store = PlayerLogger.store();
        if (store == null) {
            src.sendFailure(Component.literal(Msg.t("Logs are not ready yet", "Логи ещё не готовы")));
            return 0;
        }
        MinecraftServer server = src.getServer();
        store.read(category, filter).whenComplete((list, err) -> server.execute(() -> {
            if (err != null) {
                src.sendFailure(Component.literal(Msg.t("Could not read logs: ", "Ошибка чтения логов: ") + err.getMessage()));
                return;
            }
            send(src, title, list);
        }));
        return 1;
    }

    private static void send(CommandSourceStack src, String title, List<LogStore.Entry> list) {
        if (list.isEmpty()) {
            src.sendSuccess(() -> Component.literal(title + Msg.t(": nothing found", ": ничего не найдено"))
                    .withStyle(ChatFormatting.GRAY), false);
            return;
        }
        int from = Math.max(0, list.size() - MAX_LINES);
        String header = "=== " + title + " (" + list.size() + Msg.t(" entries", " зап.")
                + (from > 0 ? Msg.t(", showing last ", ", показаны последние ") + MAX_LINES : "") + ") ===";
        src.sendSuccess(() -> Component.literal(header).withStyle(ChatFormatting.GOLD), false);
        for (int i = from; i < list.size(); i++) {
            LogStore.Entry e = list.get(i);
            Component line = Component.literal(e.time().format(OUT) + " ").withStyle(ChatFormatting.GRAY)
                    .append(Component.literal(e.text()).withStyle(ChatFormatting.WHITE));
            src.sendSuccess(() -> line, false);
        }
    }

    /** Line starts with the player's name followed by a space (case-insensitive). */
    private static Predicate<String> startsWithName(String name) {
        String n = name.toLowerCase() + " ";
        return s -> s.toLowerCase().startsWith(n);
    }

    /** Name appears in the line as a separate word. */
    private static Predicate<String> containsName(String name) {
        Pattern p = Pattern.compile("(^|[\\s(])" + Pattern.quote(name) + "($|[\\s|),.])", Pattern.CASE_INSENSITIVE);
        return s -> p.matcher(s).find();
    }
}
