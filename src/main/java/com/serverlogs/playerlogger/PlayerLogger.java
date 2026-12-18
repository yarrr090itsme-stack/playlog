package com.serverlogs.playerlogger;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.ContainerEntity;
import net.minecraft.world.entity.vehicle.boat.AbstractChestBoat;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerExplosion;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.EnderChestBlock;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class PlayerLogger implements ModInitializer {
    public static final Logger LOGGER = LoggerFactory.getLogger("PlayLog");

    private static Config config;
    private static LogStore store;

    /** Prevents logging the same opening twice (UUID -> "pos@tick"). */
    private static final Map<UUID, String> lastOpen = new HashMap<>();
    /** Contents of the container the player is breaking (snapshot taken before it breaks). */
    private static final Map<UUID, String> breakingContents = new HashMap<>();

    public static LogStore store() {
        return store;
    }

    public static Config config() {
        return config;
    }

    @Override
    public void onInitialize() {
        Path configDir = FabricLoader.getInstance().getConfigDir();
        // move settings over from the old mod name (Player Logger)
        migrate(configDir, "player-logger.properties", "playlog.properties");
        migrate(configDir, "player-logger-access.txt", "playlog-access.txt");
        migrate(configDir, "player-logger-lang", "playlog-lang");
        config = Config.load(configDir.resolve("playlog.properties"));
        langDir = configDir.resolve("playlog-lang");
        Access.load(configDir.resolve("playlog-access.txt"));
        Msg.setLanguage(config.language);
        Names.load(config.language, langDir);

        ServerLifecycleEvents.SERVER_STARTING.register(server -> {
            store = new LogStore(server.getServerDirectory().toAbsolutePath().normalize().resolve("player-logs"),
                    config.retentionHours);
            store.cleanup(config.fullClear);
            LOGGER.info("PlayLog: writing logs to {} (cleared every {} h, mode {})", store.root(),
                    config.retentionHours, config.fullClear ? "full" : "rolling");
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            if (store != null) store.shutdown();
            store = null;
            lastOpen.clear();
            breakingContents.clear();
            ContainerTracker.clear();
        });

        ServerTickEvents.END_SERVER_TICK.register(PlayerLogger::onTick);
        UseBlockCallback.EVENT.register(PlayerLogger::onUseBlock);
        UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> onUseEntity(player, level, hand, entity));
        ServerLivingEntityEvents.AFTER_DEATH.register(PlayerLogger::onDeath);
        PlayerBlockBreakEvents.BEFORE.register(PlayerLogger::beforeBreak);
        PlayerBlockBreakEvents.AFTER.register(PlayerLogger::afterBreak);

        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            Access.onJoin(handler.player);
            log(LogStore.POSITIONS, handler.player.getScoreboardName() + Msg.t(" joined the server — ", " зашёл на сервер — ") + at(handler.player));
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            ContainerTracker.onDisconnect(handler.player);
            log(LogStore.POSITIONS, handler.player.getScoreboardName() + Msg.t(" left the server — ", " вышел с сервера — ") + at(handler.player));
        });

        CommandRegistrationCallback.EVENT.register((dispatcher, context, selection) -> LogCommands.register(dispatcher));
    }

    private static Path langDir;

    /** /plog language — switch language without restarting the server. */
    public static void setLanguage(String language) {
        config.language = language;
        config.save();
        Msg.setLanguage(language);
        Names.load(language, langDir);
    }

    private static void migrate(Path dir, String oldName, String newName) {
        Path from = dir.resolve(oldName), to = dir.resolve(newName);
        try {
            if (java.nio.file.Files.exists(from) && !java.nio.file.Files.exists(to)) java.nio.file.Files.move(from, to);
        } catch (java.io.IOException e) {
            LOGGER.warn("PlayLog: could not move {} to {}", from, to, e);
        }
    }

    static void logLine(String category, String message) {
        log(category, message);
    }

    private static void log(String category, String message) {
        if (store != null) store.log(category, message);
    }

    // ---------- positions ----------

    private static void onTick(MinecraftServer server) {
        ContainerTracker.tick(server);
        int tick = server.getTickCount();
        if (tick % Math.max(1, config.positionIntervalSeconds * 20) == 0) {
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                log(LogStore.POSITIONS, p.getScoreboardName() + " — " + at(p));
            }
        }
        if (tick % (20 * 60) == 0 && store != null) {
            store.cleanup(config.fullClear); // checked once a minute
        }
    }

    // ---------- chests and other containers ----------

    private static boolean isContainer(BlockState state, BlockEntity be) {
        return be instanceof BaseContainerBlockEntity || state.getBlock() instanceof EnderChestBlock;
    }

    /** "Chest" — 10 64 -5, Overworld   (both halves for a double chest) */
    private static String containerAt(Level level, BlockPos pos, BlockState state) {
        String coords = xyz(pos);
        if (state.getBlock() instanceof ChestBlock && state.hasProperty(ChestBlock.TYPE)
                && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE) {
            coords += Msg.t(" and ", " и ") + xyz(pos.relative(ChestBlock.getConnectedDirection(state)));
        }
        return quote(Names.block(state)) + " — " + coords + ", " + Names.dimension(level.dimension());
    }

    private static InteractionResult onUseBlock(Player player, Level level, InteractionHand hand,
                                                net.minecraft.world.phys.BlockHitResult hit) {
        if (level.isClientSide() || hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        // sneaking with an item in hand: the block does not open, the item is placed/used
        boolean holding = !player.getMainHandItem().isEmpty() || !player.getOffhandItem().isEmpty();
        if (player.isSecondaryUseActive() && holding) return InteractionResult.PASS;

        BlockPos pos = hit.getBlockPos();
        BlockState state = level.getBlockState(pos);
        if (!isContainer(state, level.getBlockEntity(pos))) return InteractionResult.PASS;

        String key = pos.asLong() + "@" + level.getServer().getTickCount();
        if (key.equals(lastOpen.put(player.getUUID(), key))) return InteractionResult.PASS;

        String where = containerAt(level, pos, state);
        ContainerTracker.clicked(player, where, level.getServer().getTickCount());
        log(LogStore.CHESTS, player.getScoreboardName() + Msg.t(" opened ", " открыл ") + where);
        return InteractionResult.PASS;
    }

    private static InteractionResult onUseEntity(Player player, Level level, InteractionHand hand, Entity entity) {
        if (level.isClientSide() || hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        if (!(entity instanceof ContainerEntity)) return InteractionResult.PASS;
        // a chest boat opens only when sneaking, otherwise the player gets in
        if (entity instanceof AbstractChestBoat && !player.isSecondaryUseActive()) return InteractionResult.PASS;
        String where = quote(Names.entityType(entity)) + " — " + at(entity);
        ContainerTracker.clicked(player, where, level.getServer().getTickCount());
        log(LogStore.CHESTS, player.getScoreboardName() + Msg.t(" opened ", " открыл ") + where);
        return InteractionResult.PASS;
    }

    // ---------- breaking containers ----------

    private static boolean beforeBreak(Level level, Player player, BlockPos pos, BlockState state, BlockEntity be) {
        if (!level.isClientSide() && isContainer(state, be)) {
            breakingContents.put(player.getUUID(), contents(state, be));
        }
        return true; // never block anything, only watch
    }

    private static void afterBreak(Level level, Player player, BlockPos pos, BlockState state, BlockEntity be) {
        if (level.isClientSide() || !isContainer(state, be)) return;
        String inside = breakingContents.remove(player.getUUID());
        if (inside == null) inside = contents(state, be);
        log(LogStore.CHESTS, player.getScoreboardName() + Msg.t(" broke ", " сломал ") + containerAt(level, pos, state) + ". " + inside);
    }

    private static String contents(BlockState state, BlockEntity be) {
        if (state.getBlock() instanceof EnderChestBlock) {
            return Msg.t("Ender chest items stay with their owner", "Вещи эндер-сундука остаются у владельца");
        }
        if (!(be instanceof Container c)) return "";
        List<ItemStack> items = new ArrayList<>();
        for (int i = 0; i < c.getContainerSize(); i++) {
            ItemStack s = c.getItem(i);
            if (!s.isEmpty()) items.add(s);
        }
        return items.isEmpty() ? Msg.t("It was empty", "Внутри было пусто")
                : Msg.t("Inside: ", "Внутри было: ") + ContainerTracker.itemsText(items);
    }

    // ---------- explosions (called from ExplosionMixin) ----------

    public static void onExplosion(ServerExplosion explosion, List<BlockPos> blocks) {
        if (store == null) return;
        Level level = explosion.level();
        Entity direct = explosion.getDirectSourceEntity();
        LivingEntity indirect = explosion.getIndirectSourceEntity();

        String what = direct instanceof PrimedTnt ? "TNT" : direct != null ? Names.entityType(direct)
                : Msg.t("Explosion", "Взрыв");
        String who;
        if (indirect instanceof Player p) who = p.getScoreboardName();
        else if (indirect != null && indirect != direct) who = Names.entity(indirect);
        else who = null;
        String cause = who != null ? who + " (" + what + ")"
                : direct instanceof PrimedTnt ? Msg.t("TNT (unknown who lit it)", "TNT (кто поджёг — неизвестно)") : what;

        int containers = 0;
        int broken = 0;
        for (BlockPos pos : blocks) {
            BlockState state = level.getBlockState(pos);
            if (!state.isAir()) broken++;
            BlockEntity be = level.getBlockEntity(pos);
            if (!isContainer(state, be)) continue;
            containers++;
            log(LogStore.CHESTS, containerAt(level, pos, state) + Msg.t(" — BLOWN UP. By: ", " — ВЗОРВАН. Взорвал: ") + cause + ". " + contents(state, be));
        }

        boolean playerCaused = indirect instanceof Player;
        boolean isTnt = direct instanceof PrimedTnt;
        if (!playerCaused && !isTnt && containers == 0) return; // creeper explosions that destroyed no containers are not logged

        BlockPos center = BlockPos.containing(explosion.center());
        String place = xyz(center) + ", " + Names.dimension(level.dimension());
        String head;
        if (who != null) head = who + Msg.t(" blew up ", " взорвал ") + what;
        else if (isTnt) head = what + Msg.t(" exploded (unknown who lit it, maybe redstone)",
                " взорвался (кто поджёг — неизвестно, возможно редстоун)");
        else head = what + Msg.t(" exploded", " взорвался");
        log(LogStore.EXPLOSIONS, head + " — " + place + Msg.t(". Blocks destroyed: ", ". Сломано блоков: ") + broken
                + (containers > 0 ? Msg.t(", containers: ", ", из них сундуков: ") + containers : ""));
    }

    // ---------- kills / deaths ----------

    private static void onDeath(LivingEntity victim, DamageSource source) {
        if (victim.level().isClientSide()) return;
        Entity killer = source.getEntity();
        boolean victimIsPlayer = victim instanceof ServerPlayer;
        boolean killerIsPlayer = killer instanceof ServerPlayer;
        if (!victimIsPlayer) {
            // mobs are logged only when a player killed them (hostile ones only if enabled)
            if (!killerIsPlayer || !config.logMobKills) return;
            if (victim instanceof Enemy && !config.logHostileMobKills) return;
        }

        StringBuilder sb = new StringBuilder();
        if (killer != null && killer != victim) {
            sb.append(Names.entity(killer)).append(Msg.t(" killed ", " убил ")).append(Names.entity(victim));
            ItemStack weapon = source.getWeaponItem();
            if (weapon == null && killer instanceof LivingEntity le) weapon = le.getMainHandItem();
            if (weapon != null && !weapon.isEmpty()) sb.append(" (").append(Names.item(weapon)).append(')');
            sb.append(" — ").append(at(victim));
            if (killerIsPlayer) sb.append(Msg.t(". Killer stood at ", ". Убийца стоял на ")).append(xyz(killer.blockPosition()));
        } else {
            String msg = "";
            try {
                msg = Names.text(source.getLocalizedDeathMessage(victim));
            } catch (Exception ignored) {
            }
            sb.append(Names.entity(victim)).append(Msg.t(" died", " погиб"));
            if (!msg.isEmpty()) sb.append(" (").append(msg).append(')');
            sb.append(" — ").append(at(victim));
        }
        log(LogStore.KILLS, sb.toString());
    }

    // ---------- formatting ----------

    /** "Chest" in English, «Сундук» in Russian */
    static String quote(String name) {
        return Msg.ru() ? "«" + name + "»" : "\"" + name + "\"";
    }

    /** 10 64 -5, Overworld */
    static String at(Entity e) {
        return xyz(e.blockPosition()) + ", " + Names.dimension(e.level().dimension());
    }

    static String xyz(BlockPos p) {
        return p.getX() + " " + p.getY() + " " + p.getZ();
    }
}
