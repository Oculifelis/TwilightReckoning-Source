package dev.twilightreckoning.compat;

import com.mojang.authlib.GameProfile;
import dev.twilightreckoning.TwilightReckoning;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Headless check of the boss bags (Twilight Forest bosses and this mod's own). Only registered with TR_SELFTEST=lootbag. Logs "BAGTEST" lines.
 * Fundamentum is required, so every boss must have a bag entry and both killed bosses must leave one.
 */
public final class LootBagSelfTest {
    private static final String[] BOSSES = {"lich", "naga", "minoshroom", "hydra", "knight_phantom", "ur_ghast", "alpha_yeti", "snow_queen",
            "twilightreckoning:dread", "twilightreckoning:keeper", "twilightreckoning:thorn", "twilightreckoning:bog_brute"};
    private static final Identifier BAG = Identifier.fromNamespaceAndPath("fundamentum", "boss_bag");

    private static int tick;
    private static boolean done;
    private static LivingEntity boss;
    /** One of this mod's own bosses, killed beside the Minoshroom to check its bag drops too. */
    private static LivingEntity ownBoss;
    private static ServerPlayer player;
    private static BlockPos at;
    private static int deadAt = -1;
    private static boolean fail;

    private LootBagSelfTest() {}

    private static void log(String s) {
        TwilightReckoning.LOG.info("BAGTEST {}", s);
    }

    @SubscribeEvent
    public static void onTick(ServerTickEvent.Post event) {
        if (done) {
            return;
        }
        MinecraftServer server = event.getServer();
        ServerLevel level = server.getLevel(Level.OVERWORLD);
        if (level == null) {
            return;
        }
        tick++;
        if (tick == 60) {
            setUp(server, level);
            return;
        }
        if (boss == null) {
            return;
        }
        int t = tick - 60;
        if (t == 10) {
            // Again once the forced chunks' entities have loaded.
            int cleared = 0;
            for (ItemEntity old : level.getEntitiesOfClass(ItemEntity.class, new AABB(at).inflate(20))) {
                old.discard();
                cleared++;
            }
            log("cleared " + cleared + " more old item entities");
        }
        if (t == 20) {
            for (LivingEntity b : List.of(boss, ownBoss)) {
                b.setHealth(1.0f);
                b.invulnerableTime = 0;
                b.hurtServer(level, level.damageSources().playerAttack(player), 50.0f);
                log("hit to kill " + b.getType() + ": alive=" + b.isAlive() + " health=" + b.getHealth());
            }
        }
        if (t == 30) {
            for (LivingEntity b : List.of(boss, ownBoss)) {
                if (!b.isDeadOrDying()) {
                    log("still alive after the hit, calling die() on " + b.getType());
                    b.die(level.damageSources().playerAttack(player));
                }
            }
        }
        if (deadAt < 0 && boss.isDeadOrDying()) {
            deadAt = t;
        }
        if (t == 400) {
            report(level);
            done = true;
            server.halt(false);
        }
    }

    private static void setUp(MinecraftServer server, ServerLevel level) {
        server.setDifficulty(Difficulty.HARD, true);
        BlockPos spawn = level.getRespawnData().pos();
        level.getChunk(spawn);
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                level.setChunkForced((spawn.getX() >> 4) + dx, (spawn.getZ() >> 4) + dz, true);
            }
        }
        int fy = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, spawn.getX(), spawn.getZ());
        at = new BlockPos(spawn.getX(), fy, spawn.getZ());
        for (int dx = -12; dx <= 12; dx++) {
            for (int dz = -12; dz <= 12; dz++) {
                level.setBlockAndUpdate(at.offset(dx, -1, dz), Blocks.STONE.defaultBlockState());
                for (int dy = 0; dy < 8; dy++) {
                    level.setBlockAndUpdate(at.offset(dx, dy, dz), Blocks.AIR.defaultBlockState());
                }
            }
        }
        // The test world is kept between runs: clear bags and items left by earlier runs so only this run's drops count.
        int cleared = 0;
        for (ItemEntity old : level.getEntitiesOfClass(ItemEntity.class, new AABB(at).inflate(20))) {
            old.discard();
            cleared++;
        }
        log("cleared " + cleared + " old item entities");
        player = FakePlayerFactory.get(level, new GameProfile(UUID.nameUUIDFromBytes(new byte[] {42}), "trbag"));
        player.getAbilities().invulnerable = false;
        player.snapTo(at.getX() + 4.5, at.getY(), at.getZ() + 0.5, 0, 0);

        for (String b : BOSSES) {
            Identifier id = b.contains(":") ? Identifier.parse(b) : Identifier.fromNamespaceAndPath("twilightforest", b);
            EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.getValue(id);
            boolean has = FundamentumBags.hasBag(type);
            List<ItemStack> got = new ArrayList<>();
            try {
                got = FundamentumBags.roll(level, player, type);
            } catch (RuntimeException e) {
                log("roll " + b + " threw " + e);
            }
            if (!has || got.isEmpty()) {
                fail = true;
            }
            log("roll " + b + " entry=" + has + " items=" + got.size() + " " + got);
        }

        EntityType<?> mino = BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.fromNamespaceAndPath("twilightforest", "minoshroom"));
        boss = (LivingEntity) mino.create(level, EntitySpawnReason.COMMAND);
        boss.snapTo(at.getX() - 3.5, at.getY(), at.getZ() + 0.5, 0, 0);
        level.addFreshEntity(boss);
        log("spawned minoshroom at " + at);
        EntityType<?> keeper = BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.fromNamespaceAndPath(TwilightReckoning.MOD_ID, "keeper"));
        ownBoss = (LivingEntity) keeper.create(level, EntitySpawnReason.COMMAND);
        ownBoss.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 8.5, 0, 0);
        level.addFreshEntity(ownBoss);
        log("spawned keeper at " + ownBoss.blockPosition());
    }

    private static void report(ServerLevel level) {
        AABB box = new AABB(at).inflate(16);
        int bags = 0;
        int other = 0;
        List<String> names = new ArrayList<>();
        for (ItemEntity e : level.getEntitiesOfClass(ItemEntity.class, box)) {
            Identifier id = BuiltInRegistries.ITEM.getKey(e.getItem().getItem());
            if (BAG.equals(id)) {
                bags += e.getItem().getCount();
                names.add("bag[" + e.getItem().getHoverName().getString() + "]");
            } else {
                other += e.getItem().getCount();
                names.add(id.toString() + "x" + e.getItem().getCount());
            }
        }
        // Twilight Forest puts boss loot into a container where the boss fell.
        int containers = 0;
        int containerItems = 0;
        for (BlockPos p : BlockPos.betweenClosed(at.offset(-12, -2, -12), at.offset(12, 8, 12))) {
            BlockEntity be = level.getBlockEntity(p);
            if (be instanceof Container c) {
                containers++;
                for (int i = 0; i < c.getContainerSize(); i++) {
                    containerItems += c.getItem(i).isEmpty() ? 0 : c.getItem(i).getCount();
                }
            }
        }
        // Bags are always given: one from the Minoshroom and one from the Keeper.
        boolean bagOk = bags == 2;
        boolean tfOk = containerItems > 0 || other > 0;
        log("dead=" + boss.isDeadOrDying() + " keeperDead=" + ownBoss.isDeadOrDying() + " deadAt=" + deadAt + " bags=" + bags + " looseItems=" + other
                + " containers=" + containers + " containerItems=" + containerItems + " seen=" + names);
        log("RESULT " + (bagOk && tfOk && !fail ? "PASS" : "FAIL") + " bagOk=" + bagOk + " tfLootOk=" + tfOk
                + " rollsOk=" + !fail);
    }
}
