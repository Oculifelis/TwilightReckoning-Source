package dev.twilightreckoning.boss.lich;

import dev.twilightreckoning.TwilightReckoning;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import twilightforest.entity.boss.Lich;
import twilightforest.init.TFEntities;

/** Headless run of the whole Lich fight. Only registered with -Dtwilightreckoning.selftest. Logs "LICHTEST" lines. */
public final class LichSelfTest {
    private static int tick;
    private static Lich lich;
    private static Pig bait;
    private static boolean done;
    private static net.minecraft.server.level.ServerPlayer player;
    private static float healthBeforeHit;

    private LichSelfTest() {}

    private static void log(String s) {
        TwilightReckoning.LOG.info("LICHTEST {}", s);
    }

    private static int stat(String k) {
        return LichFightGoal.STATS.getOrDefault(k, 0);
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
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    level.setChunkForced((at.getX() >> 4) + dx, (at.getZ() >> 4) + dz, true);
                }
            }
            int y = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at.getX(), at.getZ());
            lich = TFEntities.LICH.get().create(level, EntitySpawnReason.COMMAND);
            lich.snapTo(at.getX() + 0.5, y, at.getZ() + 0.5, 0, 0);
            lich.finalizeSpawn(level, level.getCurrentDifficultyAt(at), EntitySpawnReason.COMMAND, null);
            level.addFreshEntity(lich);
            bait = EntityType.PIG.create(level, EntitySpawnReason.COMMAND);
            bait.snapTo(at.getX() + 8.5, y, at.getZ() + 0.5, 0, 0);
            bait.setPersistenceRequired();
            level.addFreshEntity(bait);
            log("spawned lich at y=" + y + " shield=" + lich.getShieldStrength());
        }
        if (lich == null) {
            return;
        }
        if (bait.isAlive() && !lich.isDeadOrDying()) {
            bait.setHealth(bait.getMaxHealth());
            lich.setTarget(bait);
        }
        int t = tick - 60;
        float max = lich.getMaxHealth();
        if (t == 100) {
            log("diag target=" + lich.getTarget() + " tickCount=" + lich.tickCount + " noAi=" + lich.isNoAi()
                    + " goals=" + lich.goalSelector.getAvailableGoals().stream().map(w -> w.getGoal().getClass().getSimpleName() + (w.isRunning() ? "*" : "")).toList());
        }
        if (t == 300) {
            log("P1 volley=" + stat("volley") + " bolt=" + stat("bolt") + " flare=" + stat("flare") + " shield=" + lich.getShieldStrength());
            lich.setShieldStrength(0);
            lich.setHealth(max * 0.6f);
        }
        if (t == 300) {
            player = net.neoforged.neoforge.common.util.FakePlayerFactory.get(level, new com.mojang.authlib.GameProfile(java.util.UUID.nameUUIDFromBytes(new byte[] {7}), "trtest"));
            player.snapTo(lich.getX() + 4, lich.getY(), lich.getZ(), 0, 0);
            float before = lich.getHealth();
            lich.invulnerableTime = 0;
            lich.hurtServer(level, level.damageSources().playerAttack(player), 4.0f);
            log("P1 player hit: before=" + before + " after=" + lich.getHealth());
        }
        if (t == 600) {
            Vec3 at = lich.position();
            lich.invulnerableTime = 0;
            float before = lich.getHealth();
            lich.hurtServer(level, level.damageSources().playerAttack(player), 4.0f);
            log("P2 player hit: before=" + before + " after=" + lich.getHealth() + " moved=" + at.distanceTo(lich.position()) + " undone=" + stat("tf_teleport_undone"));
        }
        if (t == 900) {
            log("P2 undone=" + stat("tf_teleport_undone") + " shift2=" + stat("shift2") + " jump=" + stat("jump") + " clones=" + stat("clones") + " volley=" + stat("volley"));
            lich.setHealth(max * 0.3f);
        }
        if (t == 1700) {
            log("P3 shift3=" + stat("shift3") + " helper=" + stat("helper") + " storm=" + stat("storm") + " clonesLeft=" + lich.getAllClones().size());
            lich.setHealth(max * 0.2f);
        }
        if (t == 2000) {
            EndCrystal c = crystal(level);
            log("EXPERT skull=" + stat("skull") + " tag=" + lich.entityTags().contains(LichRework.TAG_SKULL) + " crystal=" + (c != null));
            healthBeforeHit = lich.getHealth();
            lich.hurtServer(level, level.damageSources().generic(), 5.0f);
            log("hit while phylactery stands: before=" + healthBeforeHit + " after=" + lich.getHealth());
        }
        if (t == 2400) {
            EndCrystal c = crystal(level);
            if (c != null) {
                c.hurtServer(level, level.damageSources().generic(), 1.0f);
                log("phylactery struck");
            }
        }
        if (t == 2500) {
            log("END broken=" + stat("phylactery_broken") + " lichAlive=" + lich.isAlive() + " dying=" + lich.isDeadOrDying());
            done = true;
            server.halt(false);
        }
    }

    private static EndCrystal crystal(ServerLevel level) {
        return level.getEntitiesOfClass(EndCrystal.class, lich.getBoundingBox().inflate(40),
                e -> e.entityTags().contains(LichRework.TAG_PHYLACTERY)).stream().findFirst().orElse(null);
    }
}
