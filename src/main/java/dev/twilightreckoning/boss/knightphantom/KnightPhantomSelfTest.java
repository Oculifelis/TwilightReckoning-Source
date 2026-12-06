package dev.twilightreckoning.boss.knightphantom;

import com.mojang.authlib.GameProfile;
import dev.twilightreckoning.TwilightReckoning;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import twilightforest.entity.boss.KnightPhantom;
import twilightforest.init.TFEntities;
import twilightforest.init.TFItems;

/** Headless run of the Knight Phantom squad fight. Only registered with TR_SELFTEST=knight_phantom. Logs "KNIGHTTEST" lines. */
public final class KnightPhantomSelfTest {
    private static int tick;
    private static final List<KnightPhantom> knights = new ArrayList<>();
    private static ServerPlayer player;
    private static boolean done;
    private static double px;
    private static double pz;
    private static double py;
    private static int marked;
    private static int stray;
    private static String straySources = "";
    private static int phalanxSeen;
    private static boolean inGap;
    private static boolean quakeJumpUsed;
    private static boolean quakeJumping;

    private KnightPhantomSelfTest() {}

    private static void log(String s) {
        TwilightReckoning.LOG.info("KNIGHTTEST {}", s);
    }

    private static String stats() {
        return new java.util.TreeMap<>(KnightPhantomFightGoal.STATS).toString();
    }

    private static int stat(String k) {
        return KnightPhantomFightGoal.STATS.getOrDefault(k, 0);
    }

    @SubscribeEvent
    public static void onPlayerDamage(LivingIncomingDamageEvent event) {
        if (player == null || event.getEntity() != player || done) {
            return;
        }
        if (KnightPhantomFightGoal.dealing) {
            marked++;
        } else {
            stray++;
            if (straySources.length() < 300) {
                straySources += event.getSource().getMsgId() + "/" + event.getSource().getEntity() + ";";
            }
        }
    }

    private static List<KnightPhantom> alive() {
        List<KnightPhantom> out = new ArrayList<>();
        for (KnightPhantom k : knights) {
            if (k.isAlive()) {
                out.add(k);
            }
        }
        return out;
    }

    private static String squad() {
        StringBuilder sb = new StringBuilder();
        for (KnightPhantom k : alive()) {
            sb.append('#').append(k.getNumber()).append(k.isSwordKnight() ? "S" : k.isAxeKnight() ? "A" : k.isPickKnight() ? "P" : "?")
                    .append(String.format("(%.1f)", k.getHealth())).append(' ');
        }
        return sb.toString().trim();
    }

    private static void hurtProbe(ServerLevel level, KnightPhantom k, String what) {
        float before = k.getHealth();
        k.invulnerableTime = 0;
        k.hurtServer(level, level.damageSources().playerAttack(player), 4.0f);
        log(what + ": before=" + before + " after=" + k.getHealth() + " shown=" + k.isChargingAtPlayer());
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
            for (int dx = -4; dx <= 4; dx++) {
                for (int dz = -4; dz <= 4; dz++) {
                    level.setChunkForced((at.getX() >> 4) + dx, (at.getZ() >> 4) + dz, true);
                }
            }
            py = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at.getX(), at.getZ());
            px = at.getX() + 0.5;
            pz = at.getZ() + 0.5;
            int fy = (int) py;
            for (int dx = -22; dx <= 22; dx++) {
                for (int dz = -22; dz <= 22; dz++) {
                    level.setBlockAndUpdate(new BlockPos(at.getX() + dx, fy - 1, at.getZ() + dz), Blocks.STONE.defaultBlockState());
                    for (int dy = 0; dy < 12; dy++) {
                        level.setBlockAndUpdate(new BlockPos(at.getX() + dx, fy + dy, at.getZ() + dz), Blocks.AIR.defaultBlockState());
                    }
                }
            }
            BlockPos home = new BlockPos(at.getX(), fy, at.getZ());
            // Six knights in a ring, numbered like TF's spawner does, the last one with a shield on Hard.
            for (int i = 0; i < 6; i++) {
                KnightPhantom k = TFEntities.KNIGHT_PHANTOM.get().create(level, EntitySpawnReason.COMMAND);
                double a = Math.toRadians(60.0 * i);
                k.snapTo(px + Math.cos(a) * 4, py, pz + Math.sin(a) * 4, 0, 0);
                k.finalizeSpawn(level, level.getCurrentDifficultyAt(home), EntitySpawnReason.COMMAND, null);
                if (i == 5) {
                    k.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(TFItems.KNIGHTMETAL_SHIELD.get()));
                }
                k.setRestrictionPoint(GlobalPos.of(level.dimension(), home));
                k.setNumber(i);
                level.addFreshEntity(k);
                knights.add(k);
            }
            player = FakePlayerFactory.get(level, new GameProfile(UUID.nameUUIDFromBytes(new byte[] {13}), "trknight"));
            log("spawned " + knights.size() + " knights y=" + py + " health=" + knights.get(0).getMaxHealth() + " squad=" + squad());
        }
        if (knights.isEmpty()) {
            return;
        }
        int t = tick - 60;
        // Knights left in the saved world by an earlier run would join the squad; remove them.
        if (t < 400) {
            for (KnightPhantom old : level.getEntitiesOfClass(KnightPhantom.class, new net.minecraft.world.phys.AABB(px - 96, py - 64, pz - 96, px + 96, py + 64, pz + 96))) {
                if (!knights.contains(old)) {
                    old.discard();
                    log("removed leftover knight #" + old.getNumber());
                }
            }
        }
        List<KnightPhantom> living = alive();
        if (player != null && !living.isEmpty()) {
            player.setHealth(player.getMaxHealth());
            player.getAbilities().invulnerable = false;
            player.setInvulnerable(false);
            // Step into the open slot of each phalanx and check the line passes without a hit.
            int ph = stat("start_phalanx");
            if (ph > phalanxSeen) {
                phalanxSeen = ph;
                inGap = true;
                log("phalanx " + ph + " gap=" + KnightPhantomFightGoal.lastGap + " hitsBefore=" + stat("phalanx_hit"));
            }
            if (inGap && stat("done") > 0 && living.stream().allMatch(k -> !k.isChargingAtPlayer())) {
                inGap = false;
                log("phalanx " + ph + " over: hits=" + stat("phalanx_hit") + " gapPasses=" + stat("phalanx_gap_pass"));
            }
            // Jump over the first quake.
            if (!quakeJumpUsed && stat("quake_drop") > 0) {
                quakeJumpUsed = true;
                quakeJumping = true;
            }
            if (quakeJumping && stat("quake_done") > 0) {
                quakeJumping = false;
            }
            Vec3 gap = KnightPhantomFightGoal.lastGap;
            if (inGap && gap != null) {
                player.snapTo(gap.x, gap.y, gap.z, 0, 0);
            } else {
                player.snapTo(px + 3, py + (quakeJumping ? 1.0 : 0), pz + 1, 0, 0);
            }
            try {
                java.lang.reflect.Field f = net.minecraft.world.entity.Mob.class.getDeclaredField("target");
                f.setAccessible(true);
                for (KnightPhantom k : living) {
                    f.set(k, player);
                }
            } catch (ReflectiveOperationException e) {
                living.forEach(k -> k.setTarget(player));
            }
        }
        if (t == 100) {
            KnightPhantom k = knights.get(0);
            log("diag goals=" + k.goalSelector.getAvailableGoals().stream().map(w -> w.getGoal().getClass().getSimpleName() + (w.isRunning() ? "*" : "")).toList()
                    + " target=" + k.getTarget() + " squad=" + squad());
        }
        if (t == 1600) {
            log("phase1 stats=" + stats() + " squad=" + squad() + " marked=" + marked + " stray=" + stray);
            living.forEach(k -> k.setHealth(k.getMaxHealth() * 0.55f));
        }
        if (t == 3400) {
            log("phase2 stats=" + stats() + " squad=" + squad() + " marked=" + marked + " stray=" + stray);
            List<KnightPhantom> sorted = new ArrayList<>(living);
            sorted.sort(Comparator.comparingInt(KnightPhantom::getNumber).reversed());
            for (int i = 0; i < 3 && i < sorted.size(); i++) {
                sorted.get(i).kill(level);
            }
            alive().forEach(k -> k.setHealth(k.getMaxHealth() * 0.4f));
        }
        if (t == 3410) {
            log("after losses squad=" + squad());
        }
        if (t == 5000) {
            log("phase3 stats=" + stats() + " squad=" + squad() + " marked=" + marked + " stray=" + stray);
            List<KnightPhantom> sorted = new ArrayList<>(living);
            sorted.sort(Comparator.comparingInt(KnightPhantom::getNumber));
            for (int i = 1; i < sorted.size(); i++) {
                sorted.get(i).kill(level);
            }
        }
        if (t > 5000 && t < 5300 && !living.isEmpty() && living.get(0).entityTags().contains(KnightPhantomRework.TAG_UNTOUCHABLE)
                && !living.get(0).entityTags().contains("tr_test_probe")) {
            living.get(0).addTag("tr_test_probe");
            hurtProbe(level, living.get(0), "hit during oath");
        }
        if (t > 5300 && !living.isEmpty() && stat("oath_done") > 0 && living.get(0).isChargingAtPlayer()
                && !living.get(0).entityTags().contains(KnightPhantomRework.TAG_UNTOUCHABLE) && !living.get(0).entityTags().contains("tr_test_probe2")) {
            living.get(0).addTag("tr_test_probe2");
            hurtProbe(level, living.get(0), "player hit while exposed");
        }
        if (t == 6800) {
            log("END stats=" + stats() + " squad=" + squad() + " marked=" + marked + " stray=" + stray + " straySources=" + straySources
                    + " oathTag=" + (!living.isEmpty() && living.get(0).entityTags().contains(KnightPhantomRework.TAG_OATH)));
            done = true;
            server.halt(false);
        }
    }
}
