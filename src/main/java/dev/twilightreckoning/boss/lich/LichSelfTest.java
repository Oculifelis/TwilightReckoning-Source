package dev.twilightreckoning.boss.lich;

import com.mojang.authlib.GameProfile;
import dev.twilightreckoning.TwilightReckoning;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import twilightforest.entity.boss.Lich;
import twilightforest.init.TFEntities;

/**
 * Headless run of the whole Lich fight. Only registered with -Dtwilightreckoning.selftest. Logs "LICHTEST" lines. The
 * Lich fights a sturdy pig on a flat walled floor; the pig is healed every tick and replaced if it ever dies, so the
 * fight goal always has a target and every phase, the helpers, the soul storm and the Expert skull really run.
 */
public final class LichSelfTest {
    private static int tick;
    private static Lich lich;
    private static Pig bait;
    private static boolean done;
    private static ServerPlayer player;
    private static float healthBeforeHit;
    private static BlockPos centre;
    private static int floorY;
    private static int baitDeaths;
    private static int lichHits;
    private static int passes;
    private static int fails;

    private LichSelfTest() {}

    private static void log(String s) {
        TwilightReckoning.LOG.info("LICHTEST {}", s);
    }

    private static void check(String what, boolean ok, String detail) {
        if (ok) {
            passes++;
        } else {
            fails++;
        }
        log((ok ? "PASS " : "FAIL ") + what + " " + detail);
    }

    private static int stat(String k) {
        return LichFightGoal.STATS.getOrDefault(k, 0);
    }

    /** Logs what hurts the Lich itself, so stray damage from its own spells or the ground shows up. */
    @SubscribeEvent
    public static void onDamage(LivingIncomingDamageEvent event) {
        if (lich != null && event.getEntity() == lich && lichHits++ < 12) {
            log("lich hurt by " + event.getSource().getMsgId() + " amount=" + event.getAmount() + " canceled=" + event.isCanceled());
        }
    }

    private static void spawnBait(ServerLevel level) {
        bait = EntityType.PIG.create(level, EntitySpawnReason.COMMAND);
        bait.setNoAi(true);
        bait.setPersistenceRequired();
        bait.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
        bait.snapTo(centre.getX() + 8.5, floorY, centre.getZ() + 0.5, 0, 0);
        level.addFreshEntity(bait);
        bait.setHealth(bait.getMaxHealth());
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
        try {
            run(server, level);
        } catch (RuntimeException e) {
            fails++;
            log("FAIL exception " + e);
            TwilightReckoning.LOG.error("LICHTEST exception", e);
            finish(server);
        }
    }

    private static void run(MinecraftServer server, ServerLevel level) {
        if (tick == 60) {
            server.setDifficulty(Difficulty.HARD, true);
            centre = level.getRespawnData().pos();
            for (int dx = -3; dx <= 3; dx++) {
                for (int dz = -3; dz <= 3; dz++) {
                    level.setChunkForced((centre.getX() >> 4) + dx, (centre.getZ() >> 4) + dz, true);
                }
            }
            floorY = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, centre.getX(), centre.getZ());
            // Flat stone floor with a low wall and open air, the shape of the tower's top room, away from water and trees.
            for (int dx = -24; dx <= 24; dx++) {
                for (int dz = -24; dz <= 24; dz++) {
                    boolean wall = Math.max(Math.abs(dx), Math.abs(dz)) == 24;
                    for (int dy = 1; dy <= 3; dy++) {
                        level.setBlockAndUpdate(centre.offset(dx, floorY - centre.getY() - dy, dz), Blocks.STONE.defaultBlockState());
                    }
                    for (int dy = 0; dy < 20; dy++) {
                        level.setBlockAndUpdate(centre.offset(dx, floorY - centre.getY() + dy, dz),
                                wall && dy < 3 ? Blocks.STONE_BRICKS.defaultBlockState() : Blocks.AIR.defaultBlockState());
                    }
                }
            }
            for (Entity e : level.getEntitiesOfClass(Entity.class, new AABB(centre).inflate(48), e -> e instanceof Mob)) {
                e.discard();
            }
            lich = TFEntities.LICH.get().create(level, EntitySpawnReason.COMMAND);
            lich.snapTo(centre.getX() + 0.5, floorY, centre.getZ() + 0.5, 0, 0);
            lich.finalizeSpawn(level, level.getCurrentDifficultyAt(centre), EntitySpawnReason.COMMAND, null);
            level.addFreshEntity(lich);
            spawnBait(level);
            player = FakePlayerFactory.get(level, new GameProfile(UUID.nameUUIDFromBytes(new byte[] {7}), "trtest"));
            log("spawned lich at y=" + floorY + " shield=" + lich.getShieldStrength() + " max=" + lich.getMaxHealth());
        }
        if (lich == null) {
            return;
        }
        if (!lich.isDeadOrDying()) {
            if (!bait.isAlive()) {
                baitDeaths++;
                log("bait died (" + bait.getLastDamageSource() + "), replaced");
                spawnBait(level);
            }
            bait.setHealth(bait.getMaxHealth());
            if (lich.getTarget() != bait) {
                lich.setTarget(bait);
            }
        }
        int t = tick - 60;
        float max = lich.getMaxHealth();
        if (t > 0 && t % 100 == 0) {
            log("diag t=" + t + " target=" + (lich.getTarget() == null ? null : lich.getTarget().getType().toShortString()) + " hp=" + lich.getHealth()
                    + " shield=" + lich.getShieldStrength() + " running=" + lich.goalSelector.getAvailableGoals().stream()
                    .filter(w -> w.isRunning()).map(w -> w.getGoal().getClass().getSimpleName()).toList() + " tags=" + lich.entityTags());
        }
        if (t == 300) {
            check("p1_attacks", stat("volley") >= 1 && stat("flare") >= 1, "volley=" + stat("volley") + " bolt=" + stat("bolt") + " flare=" + stat("flare"));
            check("p1_shield_up", lich.getShieldStrength() > 0, "shield=" + lich.getShieldStrength());
            lich.setShieldStrength(0);
            lich.setHealth(max * 0.6f);
            player.snapTo(lich.getX() + 4, lich.getY(), lich.getZ(), 0, 0);
            float before = lich.getHealth();
            lich.invulnerableTime = 0;
            lich.hurtServer(level, level.damageSources().playerAttack(player), 4.0f);
            check("p1_player_hit_lands", lich.getHealth() < before, "before=" + before + " after=" + lich.getHealth());
        }
        if (t == 600) {
            Vec3 at = lich.position();
            lich.invulnerableTime = 0;
            float before = lich.getHealth();
            lich.hurtServer(level, level.damageSources().playerAttack(player), 4.0f);
            log("P2 player hit: before=" + before + " after=" + lich.getHealth() + " moved=" + at.distanceTo(lich.position())
                    + " undone=" + stat("tf_teleport_undone"));
        }
        if (t == 900) {
            check("p2_jumps_and_clones", stat("shift2") >= 1 && stat("jump") >= 2 && stat("clones") >= 1,
                    "shift2=" + stat("shift2") + " jump=" + stat("jump") + " clones=" + stat("clones") + " undone=" + stat("tf_teleport_undone"));
            lich.setHealth(max * 0.3f);
        }
        if (t == 1700) {
            check("p3_helpers_and_storm", stat("shift3") >= 1 && stat("helper") >= 1 && stat("storm") >= 1,
                    "shift3=" + stat("shift3") + " helper=" + stat("helper") + " storm=" + stat("storm") + " clonesLeft=" + lich.getAllClones().size());
            lich.setHealth(max * 0.2f);
        }
        if (t == 2000) {
            EndCrystal c = crystal(level);
            check("expert_skull", stat("skull") >= 1 && lich.entityTags().contains(LichRework.TAG_SKULL) && c != null,
                    "skull=" + stat("skull") + " tag=" + lich.entityTags().contains(LichRework.TAG_SKULL) + " crystal=" + (c != null));
            healthBeforeHit = lich.getHealth();
            lich.invulnerableTime = 0;
            lich.hurtServer(level, level.damageSources().generic(), 5.0f);
            check("skull_unhurt_while_phylactery_stands", lich.getHealth() == healthBeforeHit,
                    "before=" + healthBeforeHit + " after=" + lich.getHealth());
        }
        if (t == 2400) {
            EndCrystal c = crystal(level);
            if (c != null) {
                c.hurtServer(level, level.damageSources().generic(), 1.0f);
                log("phylactery struck");
            }
        }
        if (t == 2500) {
            check("phylactery_break_ends_lich", stat("phylactery_broken") >= 1 && (lich.isDeadOrDying() || !lich.isAlive()),
                    "broken=" + stat("phylactery_broken") + " lichAlive=" + lich.isAlive() + " dying=" + lich.isDeadOrDying());
            log("bait deaths=" + baitDeaths + " lich hits logged=" + lichHits);
            finish(server);
        }
    }

    private static EndCrystal crystal(ServerLevel level) {
        return level.getEntitiesOfClass(EndCrystal.class, lich.getBoundingBox().inflate(40),
                e -> e.entityTags().contains(LichRework.TAG_PHYLACTERY)).stream().findFirst().orElse(null);
    }

    private static void finish(MinecraftServer server) {
        done = true;
        log("END passes=" + passes + " fails=" + fails);
        server.halt(false);
    }
}
