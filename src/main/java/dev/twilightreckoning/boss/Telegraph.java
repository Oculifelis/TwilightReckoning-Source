package dev.twilightreckoning.boss;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

/** Low-glow dust markers. The marked shape is exactly the area the attack hits. */
public final class Telegraph {
    public static final int WARN = 0xB0442C;
    public static final int RUNE = 0x6D5FA8;
    public static final int SAFE = 0x4F8F6A;

    private Telegraph() {}

    private static void dust(ServerLevel level, double x, double y, double z, int color, float size) {
        level.sendParticles(new DustParticleOptions(color, size), x, y, z, 1, 0, 0, 0, 0);
    }

    /** Ring on the ground; radius equals the hit radius. Fills inward as progress goes 0 to 1. */
    public static void circle(ServerLevel level, Vec3 c, double radius, double progress, int color) {
        int n = Math.max(12, (int) (radius * 9));
        for (int i = 0; i < n; i++) {
            double a = Math.PI * 2 * i / n;
            dust(level, c.x + Math.cos(a) * radius, c.y + 0.08, c.z + Math.sin(a) * radius, color, 0.8f);
        }
        double inner = radius * Math.max(0, Math.min(1, progress));
        int m = Math.max(4, (int) (inner * 4));
        for (int i = 0; i < m; i++) {
            double a = Math.PI * 2 * i / m + progress * 3;
            dust(level, c.x + Math.cos(a) * inner, c.y + 0.08, c.z + Math.sin(a) * inner, color, 0.6f);
        }
    }

    /** Wedge of a circle between two angles (radians) from inner to outer radius. */
    public static void sector(ServerLevel level, Vec3 c, double a0, double a1, double rIn, double rOut, int color) {
        int arc = Math.max(4, (int) ((a1 - a0) * rOut * 2));
        for (int i = 0; i <= arc; i++) {
            double a = a0 + (a1 - a0) * i / arc;
            dust(level, c.x + Math.cos(a) * rOut, c.y + 0.08, c.z + Math.sin(a) * rOut, color, 0.8f);
            if (i % 2 == 0) {
                dust(level, c.x + Math.cos(a) * (rIn + rOut) / 2, c.y + 0.08, c.z + Math.sin(a) * (rIn + rOut) / 2, color, 0.6f);
            }
        }
        int edge = Math.max(2, (int) (rOut - rIn));
        for (int i = 0; i <= edge; i++) {
            double r = rIn + (rOut - rIn) * i / edge;
            dust(level, c.x + Math.cos(a0) * r, c.y + 0.08, c.z + Math.sin(a0) * r, color, 0.8f);
            dust(level, c.x + Math.cos(a1) * r, c.y + 0.08, c.z + Math.sin(a1) * r, color, 0.8f);
        }
    }

    /** Dotted line from a to b (aim line of a volley). */
    public static void line(ServerLevel level, Vec3 a, Vec3 b, int color) {
        Vec3 d = b.subtract(a);
        int n = Math.max(2, (int) (d.length() * 1.5));
        for (int i = 1; i < n; i++) {
            Vec3 p = a.add(d.scale((double) i / n));
            dust(level, p.x, p.y, p.z, color, 0.6f);
        }
    }

    public static void burst(ServerLevel level, Vec3 c, double radius, int color) {
        int n = (int) (radius * 14);
        for (int i = 0; i < n; i++) {
            double a = level.getRandom().nextDouble() * Math.PI * 2;
            double r = Math.sqrt(level.getRandom().nextDouble()) * radius;
            dust(level, c.x + Math.cos(a) * r, c.y + 0.2 + level.getRandom().nextDouble() * 0.8, c.z + Math.sin(a) * r, color, 1.0f);
        }
    }
}
