package dev.twilightreckoning.boss.keeper;

import com.mojang.authlib.GameProfile;
import dev.twilightreckoning.TwilightReckoning;
import dev.twilightreckoning.boss.newboss.NewBossEvents;
import dev.twilightreckoning.boss.newboss.TRNewBosses;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Headless run of the Keeper fight. Only registered with TR_SELFTEST=keeper. Logs "KEEPERTEST" lines.
 * The victim is a still pig with 200 health that the Keeper is made to target; damage is checked by health against
 * what the goal's marked hits say they took. The pig also plays the watcher: it faces away, then faces the Keeper.
 * Ends with the keepsake on the altar and checks the maze went back to how it was built.
 */
public final class KeeperSelfTest {
    private static int tick;
    private static KeeperEntity boss;
    private static ServerPlayer player;
    private static Pig dummy;
    private static boolean done;
    private static double px;
    private static double py;
    private static double pz;
    private static double lastMarked;
    private static double realLoss;
    private static double strayLoss;
    private static int strayTicks;
    private static Vec3 frozenAt;
    private static double watchedMove;
    private static boolean blindSeen;
    private static boolean screamProbed;
    private static final Map<BlockPos, BlockState> built = new HashMap<>();

    private KeeperSelfTest() {}

    private static void log(String s) {
        TwilightReckoning.LOG.info("KEEPERTEST {}", s);
    }

    private static String stats() {
        return KeeperFightGoal.STATS.toString();
    }

    private static String damage() {
        return String.format("realLoss=%.1f markedLoss=%.1f strayLoss=%.1f strayTicks=%d", realLoss, KeeperFightGoal.STATS.markedLoss, strayLoss, strayTicks);
    }

    private static void put(ServerLevel level, BlockPos p, BlockState s) {
        level.setBlockAndUpdate(p, s);
        if (!s.isAir()) {
            built.put(p.immutable(), s);
        }
    }

    private static void probe(ServerLevel level, String what) {
        float before = boss.getHealth();
        boss.invulnerableTime = 0;
        boss.hurtServer(level, level.damageSources().playerAttack(player), 4.0f);
        log(what + ": before=" + before + " after=" + boss.getHealth());
    }

    private static void face(Entity e, Vec3 dir) {
        float yaw = (float) Math.toDegrees(Math.atan2(-dir.x, dir.z));
        float pitch = (float) -Math.toDegrees(Math.atan2(dir.y, Math.sqrt(dir.x * dir.x + dir.z * dir.z)));
        e.setYRot(yaw);
        e.setXRot(pitch);
        if (e instanceof Mob m) {
            m.setYHeadRot(yaw);
            m.setYBodyRot(yaw);
        }
    }

    private static void buildArena(ServerLevel level, BlockPos at, int fy) {
        Block hedge = BuiltInRegistries.BLOCK.getValue(Identifier.parse("twilightforest:hedge"));
        BlockState hedgeState = hedge == Blocks.AIR ? Blocks.OAK_LEAVES.defaultBlockState() : hedge.defaultBlockState();
        log("hedge block " + BuiltInRegistries.BLOCK.getKey(hedgeState.getBlock()));
        for (int dx = -14; dx <= 14; dx++) {
            for (int dz = -14; dz <= 14; dz++) {
                level.setBlockAndUpdate(new BlockPos(at.getX() + dx, fy - 1, at.getZ() + dz), Blocks.STONE.defaultBlockState());
                boolean ring = Math.max(Math.abs(dx), Math.abs(dz)) >= 12;
                for (int dy = 0; dy < 9; dy++) {
                    level.setBlockAndUpdate(new BlockPos(at.getX() + dx, fy + dy, at.getZ() + dz),
                            ring && dy < 5 ? Blocks.STONE_BRICKS.defaultBlockState() : Blocks.AIR.defaultBlockState());
                }
            }
        }
        built.clear();
        // Two hedge rows along x at z=-4 and z=+4, three high. The north row has a 2-wide gap to grow shut,
        // the south row is solid and one block thick so it can open. Jack-o'-lanterns sit on top.
        for (int dx = -10; dx <= 10; dx++) {
            for (int dy = 0; dy < 3; dy++) {
                if (dx != 3 && dx != 4) {
                    put(level, new BlockPos(at.getX() + dx, fy + dy, at.getZ() - 4), hedgeState);
                }
                put(level, new BlockPos(at.getX() + dx, fy + dy, at.getZ() + 4), hedgeState);
            }
        }
        for (int dx = -9; dx <= 9; dx += 6) {
            put(level, new BlockPos(at.getX() + dx, fy + 3, at.getZ() + 4), Blocks.JACK_O_LANTERN.defaultBlockState());
            put(level, new BlockPos(at.getX() + dx, fy + 3, at.getZ() - 4), Blocks.JACK_O_LANTERN.defaultBlockState());
        }
    }

    private static int mazeMismatches(ServerLevel level) {
        int bad = 0;
        for (Map.Entry<BlockPos, BlockState> e : built.entrySet()) {
            if (!level.getBlockState(e.getKey()).equals(e.getValue())) {
                bad++;
            }
        }
        return bad;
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
            server.setDifficulty(Difficulty.HARD, true);
            BlockPos at = level.getRespawnData().pos();
            level.getChunk(at);
            for (int dx = -3; dx <= 3; dx++) {
                for (int dz = -3; dz <= 3; dz++) {
                    level.setChunkForced((at.getX() >> 4) + dx, (at.getZ() >> 4) + dz, true);
                }
            }
            py = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at.getX(), at.getZ());
            px = at.getX() + 0.5;
            pz = at.getZ() + 0.5;
            AABB box = new AABB(px - 64, py - 32, pz - 64, px + 64, py + 64, pz + 64);
            for (Entity e : level.getEntitiesOfClass(Entity.class, box)) {
                if (!(e instanceof Player) && (e instanceof Mob || e instanceof Projectile || e instanceof ItemEntity)) {
                    e.discard();
                }
            }
            buildArena(level, at, (int) py);
            boss = TRNewBosses.KEEPER.create(level, EntitySpawnReason.COMMAND);
            boss.snapTo(px - 7, py, pz, 0, 0);
            boss.finalizeSpawn(level, level.getCurrentDifficultyAt(at), EntitySpawnReason.COMMAND, null);
            level.addFreshEntity(boss);
            player = FakePlayerFactory.get(level, new GameProfile(UUID.nameUUIDFromBytes(new byte[] {23}), "trkeeper"));
            dummy = (Pig) EntityType.PIG.create(level, EntitySpawnReason.COMMAND);
            dummy.setNoAi(true);
            dummy.setPersistenceRequired();
            dummy.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(200);
            dummy.snapTo(px + 6, py, pz, 0, 0);
            level.addFreshEntity(dummy);
            dummy.setHealth(dummy.getMaxHealth());
            KeeperFightGoal.TEST_WATCHERS.clear();
            KeeperFightGoal.TEST_WATCHERS.add(dummy);
            log("spawned keeper y=" + py + " health=" + boss.getHealth() + "/" + boss.getMaxHealth() + " size=" + boss.getBbWidth() + "x" + boss.getBbHeight() + " built=" + built.size());
        }
        if (boss == null) {
            return;
        }
        int t = tick - 60;
        if (boss.isAlive() && dummy != null) {
            float loss = dummy.getMaxHealth() - dummy.getHealth();
            double marked = KeeperFightGoal.STATS.markedLoss - lastMarked;
            lastMarked = KeeperFightGoal.STATS.markedLoss;
            if (t > 1 && loss > 0) {
                realLoss += loss;
                if (loss > marked + 0.01) {
                    strayLoss += loss - marked;
                    strayTicks++;
                    if (strayTicks <= 5) {
                        log("stray damage t=" + t + " loss=" + loss + " marked=" + marked + " last=" + dummy.getLastDamageSource());
                    }
                }
            }
            if (dummy.hasEffect(MobEffects.BLINDNESS) && !blindSeen) {
                blindSeen = true;
                log("pig blinded by the scream t=" + t);
            }
            dummy.setHealth(dummy.getMaxHealth());
            dummy.removeAllEffects();
            dummy.invulnerableTime = 0;
            dummy.hurtTime = 0;
            dummy.resetFallDistance();
            dummy.setDeltaMovement(Vec3.ZERO);
            // Stand still; close in for the scream so it is inside the ring.
            boolean screamSpot = t >= 1200 && t < 1290;
            Vec3 spot = screamSpot ? new Vec3(Math.max(px - 10, Math.min(px + 10, boss.getX() + 4)), py, pz) : new Vec3(px + 6, py, pz);
            dummy.snapTo(spot.x, py, spot.z, dummy.getYRot(), dummy.getXRot());
            boolean watch = t >= 600 && t < 1200;
            Vec3 toBoss = new Vec3(boss.getX() - dummy.getX(), boss.getY(0.6) - dummy.getEyeY(), boss.getZ() - dummy.getZ());
            face(dummy, watch ? toBoss : toBoss.scale(-1));
            try {
                java.lang.reflect.Field f = Mob.class.getDeclaredField("target");
                f.setAccessible(true);
                f.set(boss, dummy);
            } catch (ReflectiveOperationException e) {
                boss.setTarget(dummy);
            }
        }
        if (t == 100) {
            log("diag goals=" + boss.goalSelector.getAvailableGoals().stream().map(w -> w.getGoal().getClass().getSimpleName() + (w.isRunning() ? "*" : "")).toList() + " target=" + boss.getTarget());
        }
        if (t == 600) {
            log("unwatched stats=" + stats() + " " + damage() + " changed=" + boss.changedCount() + " still=" + boss.isStill());
        }
        if (t == 640) {
            frozenAt = boss.position();
        }
        if (t > 640 && t < 1200 && frozenAt != null) {
            watchedMove = Math.max(watchedMove, boss.position().distanceTo(frozenAt));
        }
        if (t == 1199) {
            log("watched stats=" + stats() + " " + damage() + " still=" + boss.isStill() + String.format(" maxMoveWhileWatched=%.2f", watchedMove));
            boss.setHealth(boss.getMaxHealth() * 0.45f);
        }
        if (t > 1200 && !screamProbed && boss.entityTags().contains("tr_untouchable")) {
            screamProbed = true;
            probe(level, "hit while screaming");
        }
        if (t == 1900) {
            log("phase2 stats=" + stats() + " " + damage() + " blindSeen=" + blindSeen);
            boss.setHealth(boss.getMaxHealth() * 0.25f);
        }
        if (t == 2100) {
            log("dark stats=" + stats() + " invisible=" + boss.hasEffect(MobEffects.INVISIBILITY) + " changed=" + boss.changedCount());
            probe(level, "player hit");
        }
        if (t == 2300) {
            ItemStack keepsake = new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse("twilightforest:charm_of_keeping_1")));
            player.setItemInHand(InteractionHand.MAIN_HAND, keepsake);
            BlockPos altar = BlockPos.containing(boss.home()).below();
            boolean far = NewBossEvents.useKeepsake(level, player, altar.offset(8, 0, 0), player.getMainHandItem());
            boolean used = NewBossEvents.useKeepsake(level, player, altar, player.getMainHandItem());
            int items = 0;
            StringBuilder what = new StringBuilder();
            for (ItemEntity e : level.getEntitiesOfClass(ItemEntity.class, new AABB(altar).inflate(4))) {
                items += e.getItem().getCount();
                what.append(BuiltInRegistries.ITEM.getKey(e.getItem().getItem())).append('x').append(e.getItem().getCount()).append(' ');
            }
            log("keepsake farFromAltar=" + far + " used=" + used + " keeperRemoved=" + boss.isRemoved() + " handLeft=" + player.getMainHandItem().getCount()
                    + " drops=" + items + " [" + what.toString().trim() + "] mazeMismatches=" + mazeMismatches(level));
        }
        if (t == 2320) {
            log("END stats=" + stats() + " " + damage() + " blindSeen=" + blindSeen + String.format(" maxMoveWhileWatched=%.2f", watchedMove));
            done = true;
            server.halt(false);
        }
    }
}
