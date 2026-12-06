package dev.twilightreckoning.boss.dread;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.EntityInvulnerabilityCheckEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/**
 * Game hooks for the Dread: its rune anchors count hits instead of exploding, every hit from the Dread is one of its
 * fight goal's marked attacks, and the fight cleans up after itself on death and unload.
 */
public final class DreadRework {
    public static final String NAME = "dread";

    private DreadRework() {}

    static DreadFightGoal goal(DreadEntity d) {
        return d.goalSelector.getAvailableGoals().stream()
                .filter(w -> w.getGoal() instanceof DreadFightGoal)
                .map(w -> (DreadFightGoal) w.getGoal())
                .findFirst().orElse(null);
    }

    private static DreadEntity ownerOf(EndCrystal crystal) {
        if (!(crystal.level() instanceof ServerLevel level)) {
            return null;
        }
        String id = crystal.getPersistentData().getStringOr(DreadFightGoal.ANCHOR_OWNER, "");
        if (id.isEmpty()) {
            return null;
        }
        try {
            Entity e = level.getEntity(java.util.UUID.fromString(id));
            return e instanceof DreadEntity d ? d : null;
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    /**
     * Anchor crystals cannot be hurt or blown up; a hit by someone is counted by the fight goal instead. An anchor
     * whose Dread is gone (a leftover) is removed by the first hit.
     */
    @SubscribeEvent
    public static void onInvulnerable(EntityInvulnerabilityCheckEvent event) {
        if (!(event.getEntity() instanceof EndCrystal crystal) || !crystal.entityTags().contains(DreadFightGoal.TAG_ANCHOR)) {
            return;
        }
        if (event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return;
        }
        event.setInvulnerable(true);
        Entity attacker = event.getSource().getEntity();
        if (attacker == null || !(crystal.level() instanceof ServerLevel level)) {
            return;
        }
        DreadEntity owner = ownerOf(crystal);
        if (owner == null) {
            crystal.discard();
            return;
        }
        DreadFightGoal g = goal(owner);
        if (g != null) {
            g.onAnchorHit(level, crystal, attacker);
        }
    }

    /** Blocks any hit from the Dread that is not one of the goal's marked attacks. */
    @SubscribeEvent
    public static void onIncoming(LivingIncomingDamageEvent event) {
        if (event.getSource().getEntity() instanceof DreadEntity && !DreadFightGoal.dealing) {
            event.setCanceled(true);
            DreadFightGoal.STATS.merge("stray_damage_blocked", 1, Integer::sum);
        }
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof DreadEntity d) {
            DreadFightGoal g = goal(d);
            if (g != null) {
                g.cleanup();
            }
        }
    }

    @SubscribeEvent
    public static void onLeave(EntityLeaveLevelEvent event) {
        if (event.getLevel().isClientSide() || !(event.getEntity() instanceof DreadEntity d)) {
            return;
        }
        DreadFightGoal g = goal(d);
        if (g == null) {
            return;
        }
        if (d.isAlive() && !d.isRemoved() || d.getRemovalReason() != null && !d.getRemovalReason().shouldDestroy()) {
            g.unload();
        } else {
            g.cleanup();
        }
    }
}
