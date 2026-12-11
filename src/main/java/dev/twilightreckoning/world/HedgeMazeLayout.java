package dev.twilightreckoning.world;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.RandomSource;

/**
 * Ground plan of the walled garden Hedge Maze, worked out from a seed alone so every chunk of one maze agrees and
 * tests can check thousands of mazes without a world. A square maze of one-thick hedges and three-wide corridors
 * (made by a recursive backtracker with a share of extra walls knocked out, so there are loops), two straight
 * avenues crossing at the centre, a sunken garden round the Keeper's altar, a low garden wall with four gates and a
 * gazebo in each corner. Chests, spawners and small garden nooks sit in dead ends; each gazebo is furnished.
 */
public final class HedgeMazeLayout {
    public static final int PITCH = 4;
    public static final byte LAWN = 0;
    public static final byte PATH = 1;
    public static final byte HEDGE = 2;
    public static final byte LANTERN = 3;
    public static final byte WALL = 4;
    public static final byte GATE = 5;
    public static final byte PILLAR = 6;
    public static final byte PIT = 7;
    public static final byte PIT_PATH = 8;
    public static final byte LEDGE = 9;
    public static final byte STAIR_LOW = 10;
    public static final byte STAIR_HIGH = 11;
    public static final byte GAZEBO = 12;
    public static final byte GAZEBO_PILLAR = 13;
    public static final byte CHEST = 14;
    public static final byte SPAWNER = 15;
    public static final byte ALTAR = 16;
    public static final byte POST = 17;
    /** A dressed dead end: a bench, planter, lamp post, fallen log or bird bath at its centre. */
    public static final byte NOOK = 18;
    /** Gazebo furniture. */
    public static final byte DECOR = 19;
    /** The loot chest a gazebo keeps. */
    public static final byte GAZEBO_CHEST = 20;
    /** Gazebo themes, one each per maze, in the order the corners are listed. */
    public static final int PICNIC = 0;
    public static final int POTTING = 1;
    public static final int READING = 2;
    public static final int BIRDBATH = 3;

    public static final double LOOPS = 0.12;
    public static final int CLEAR_R = 12;
    public static final int PIT_R = 9;

    public final int n;
    public final int half;
    /** Distance from the centre to the garden wall. */
    public final int wh;
    /** Side of the plan; index {@code wh} is the centre. */
    public final int size;
    private final byte[] code;
    public final List<int[]> gazebos = new ArrayList<>();
    public final List<int[]> posts = new ArrayList<>();
    public int deadEnds;

    private HedgeMazeLayout(int n) {
        this.n = n;
        this.half = (n * PITCH + 1) / 2;
        this.wh = half + 4;
        this.size = 2 * wh + 1;
        this.code = new byte[size * size];
    }

    public byte at(int i, int k) {
        return i < 0 || k < 0 || i >= size || k >= size ? LAWN : code[i * size + k];
    }

    private void set(int i, int k, byte c) {
        if (i >= 0 && k >= 0 && i < size && k < size) {
            code[i * size + k] = c;
        }
    }

    private static boolean in(int dx, int dz, double r) {
        return dx * dx + dz * dz <= (r + 0.4) * (r + 0.4);
    }

    /** The seed of the maze whose centre is at x, z. */
    public static long seed(long worldSeed, int x, int z) {
        return worldSeed ^ (x * 341873128712L + z * 132897987541L) ^ 0x4ED6E3A2L;
    }

    public static HedgeMazeLayout of(long seed, int cells) {
        int n = Math.max(7, cells | 1);
        HedgeMazeLayout l = new HedgeMazeLayout(n);
        l.build(RandomSource.create(seed));
        return l;
    }

    /** Centre of maze cell {@code c} along either axis, as a plan index. */
    public int cellCentre(int c) {
        return (wh - half) + c * PITCH + 2;
    }

    private void build(RandomSource rng) {
        int mid = n / 2;
        boolean[][] east = new boolean[n][n];
        boolean[][] south = new boolean[n][n];
        boolean[][] keep = new boolean[n][n];
        boolean[][] seen = new boolean[n][n];
        for (int i = 0; i < n; i++) {
            for (int j = 0; j < n; j++) {
                east[i][j] = true;
                south[i][j] = true;
                int ci = cellCentre(i) - wh;
                int cj = cellCentre(j) - wh;
                keep[i][j] = Math.hypot(ci, cj) < CLEAR_R - 1;
            }
        }
        // the open cells at the centre are one room, the backtracker starts from all of them
        ArrayDeque<int[]> stack = new ArrayDeque<>();
        for (int i = 0; i < n; i++) {
            for (int j = 0; j < n; j++) {
                if (keep[i][j]) {
                    seen[i][j] = true;
                    if (i + 1 < n && keep[i + 1][j]) {
                        east[i][j] = false;
                    }
                    if (j + 1 < n && keep[i][j + 1]) {
                        south[i][j] = false;
                    }
                    stack.addLast(new int[] {i, j});
                }
            }
        }
        if (stack.isEmpty()) {
            seen[0][0] = true;
            stack.add(new int[] {0, 0});
        }
        int[][] steps = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        while (!stack.isEmpty()) {
            int[] c = stack.peekLast();
            List<int[]> nb = new ArrayList<>(4);
            for (int[] s : steps) {
                int a = c[0] + s[0];
                int b = c[1] + s[1];
                if (a >= 0 && b >= 0 && a < n && b < n && !seen[a][b]) {
                    nb.add(new int[] {a, b});
                }
            }
            if (nb.isEmpty()) {
                stack.removeLast();
                continue;
            }
            int[] next = nb.get(rng.nextInt(nb.size()));
            if (next[0] != c[0]) {
                east[Math.min(next[0], c[0])][c[1]] = false;
            } else {
                south[c[0]][Math.min(next[1], c[1])] = false;
            }
            seen[next[0]][next[1]] = true;
            stack.addLast(next);
        }
        for (int i = 0; i < n; i++) {
            for (int j = 0; j < n; j++) {
                if (rng.nextDouble() < LOOPS) {
                    east[i][j] = false;
                }
                if (rng.nextDouble() < LOOPS) {
                    south[i][j] = false;
                }
            }
        }
        // two straight avenues through the middle row and column, for the Keeper's lunge
        for (int i = 0; i < n - 1; i++) {
            east[i][mid] = false;
            south[mid][i] = false;
        }

        // hedges: posts, inner walls, the outer wall with a gate in the middle of each side
        int o = wh - half;
        int span = n * PITCH + 1;
        boolean[][] hedge = new boolean[span][span];
        for (int i = 0; i <= n; i++) {
            for (int j = 0; j <= n; j++) {
                hedge[i * PITCH][j * PITCH] = true;
            }
        }
        for (int i = 0; i < n; i++) {
            for (int j = 0; j < n; j++) {
                int x0 = i * PITCH;
                int z0 = j * PITCH;
                if (i == n - 1 || east[i][j]) {
                    for (int t = 0; t <= PITCH; t++) {
                        hedge[x0 + PITCH][z0 + t] = true;
                    }
                }
                if (j == n - 1 || south[i][j]) {
                    for (int t = 0; t <= PITCH; t++) {
                        hedge[x0 + t][z0 + PITCH] = true;
                    }
                }
                if (i == 0) {
                    for (int t = 0; t <= PITCH; t++) {
                        hedge[0][z0 + t] = true;
                    }
                }
                if (j == 0) {
                    for (int t = 0; t <= PITCH; t++) {
                        hedge[x0 + t][0] = true;
                    }
                }
            }
        }
        int g = mid * PITCH + 1;
        for (int t = 0; t < PITCH - 1; t++) {
            hedge[g + t][0] = false;
            hedge[g + t][span - 1] = false;
            hedge[0][g + t] = false;
            hedge[span - 1][g + t] = false;
        }
        for (int a = 0; a < span; a++) {
            for (int b = 0; b < span; b++) {
                int dx = a + o - wh;
                int dz = b + o - wh;
                if (hedge[a][b] && !in(dx, dz, CLEAR_R)) {
                    set(a + o, b + o, HEDGE);
                }
            }
        }
        // avenues paved where they are open
        for (int a = -half; a <= half; a++) {
            for (int t = -1; t <= 1; t++) {
                for (int[] p : new int[][] {{a, t}, {t, a}}) {
                    if (!in(p[0], p[1], CLEAR_R) && at(wh + p[0], wh + p[1]) == LAWN) {
                        set(wh + p[0], wh + p[1], PATH);
                    }
                }
            }
        }
        // garden wall, gates and gate pillars
        for (int a = -wh; a <= wh; a++) {
            for (int[] p : new int[][] {{a, -wh}, {a, wh}, {-wh, a}, {wh, a}}) {
                set(wh + p[0], wh + p[1], Math.abs(a) <= 2 ? GATE : Math.abs(a) == 3 ? PILLAR : WALL);
            }
        }
        // corner gazebos: the maze gives way round them
        for (int sx = -1; sx <= 1; sx += 2) {
            for (int sz = -1; sz <= 1; sz += 2) {
                int gx = wh + sx * (wh - 3);
                int gz = wh + sz * (wh - 3);
                gazebos.add(new int[] {gx, gz, sx, sz});
                for (int dx = -4; dx <= 4; dx++) {
                    for (int dz = -4; dz <= 4; dz++) {
                        byte c = at(gx + dx, gz + dz);
                        boolean corner = Math.abs(dx) == 3 && Math.abs(dz) == 3;
                        if (c == WALL || c == PILLAR || c == GATE) {
                            if (corner) {
                                set(gx + dx, gz + dz, GAZEBO_PILLAR);
                            }
                            continue;
                        }
                        if (Math.abs(dx) <= 3 && Math.abs(dz) <= 3) {
                            set(gx + dx, gz + dz, corner ? GAZEBO_PILLAR : GAZEBO);
                        } else if (c == HEDGE) {
                            set(gx + dx, gz + dz, LAWN);
                        }
                    }
                }
            }
        }
        // sunken garden: pit, stone ledge round it, stairs down from each avenue
        for (int dx = -CLEAR_R; dx <= CLEAR_R; dx++) {
            for (int dz = -CLEAR_R; dz <= CLEAR_R; dz++) {
                if (in(dx, dz, PIT_R)) {
                    set(wh + dx, wh + dz, in(dx, dz, 4) && !in(dx, dz, 3) ? PIT_PATH : PIT);
                } else if (in(dx, dz, CLEAR_R)) {
                    set(wh + dx, wh + dz, LEDGE);
                }
            }
        }
        for (int t = -1; t <= 1; t++) {
            for (int[] d : new int[][] {{0, 1}, {0, -1}, {1, 0}, {-1, 0}}) {
                int ax = d[1] != 0 ? t : 0;
                int az = d[0] != 0 ? t : 0;
                set(wh + d[0] * PIT_R + ax, wh + d[1] * PIT_R + az, STAIR_LOW);
                set(wh + d[0] * (PIT_R + 1) + ax, wh + d[1] * (PIT_R + 1) + az, STAIR_HIGH);
            }
        }
        // the altar and its ring of lantern posts
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                set(wh + dx, wh + dz, ALTAR);
            }
        }
        for (int k = 0; k < 8; k++) {
            double a = k * Math.PI / 4 + Math.PI / 8;
            int x = wh + (int) Math.round(Math.cos(a) * 7);
            int z = wh + (int) Math.round(Math.sin(a) * 7);
            set(x, z, POST);
            posts.add(new int[] {x, z});
        }
        // chests and spawners in dead ends, lanterns tucked into hedge faces
        List<int[]> ends = new ArrayList<>();
        boolean chest = false;
        for (int i = 0; i < n; i++) {
            for (int j = 0; j < n; j++) {
                if (keep[i][j]) {
                    continue;
                }
                int walls = (i == 0 || east[i - 1][j] ? 1 : 0) + (i == n - 1 || east[i][j] ? 1 : 0)
                        + (j == 0 || south[i][j - 1] ? 1 : 0) + (j == n - 1 || south[i][j] ? 1 : 0);
                if (walls != 3) {
                    continue;
                }
                int x = cellCentre(i);
                int z = cellCentre(j);
                double r = rng.nextDouble();
                byte here = at(x, z);
                if (here != LAWN && here != PATH) {
                    continue;
                }
                deadEnds++;
                ends.add(new int[] {x, z});
                if (r < 0.15) {
                    set(x, z, CHEST);
                    chest = true;
                } else if (r < 0.38) {
                    set(x, z, SPAWNER);
                } else if (r < 0.88) {
                    set(x, z, NOOK);
                }
            }
        }
        // every maze holds at least one chest
        if (!chest && !ends.isEmpty()) {
            int[] e = ends.get(rng.nextInt(ends.size()));
            set(e[0], e[1], CHEST);
            chest = true;
        }
        if (!chest) {
            // no dead ends: a chest on open lawn whose eight neighbours stay walkable, so it blocks no path
            List<int[]> open = new ArrayList<>();
            for (int x = 1; x < size - 1; x++) {
                for (int z = 1; z < size - 1; z++) {
                    if (at(x, z) != LAWN) {
                        continue;
                    }
                    boolean clear = true;
                    for (int dx = -1; dx <= 1 && clear; dx++) {
                        for (int dz = -1; dz <= 1 && clear; dz++) {
                            clear = walkable(at(x + dx, z + dz));
                        }
                    }
                    if (clear) {
                        open.add(new int[] {x, z});
                    }
                }
            }
            if (!open.isEmpty()) {
                int[] e = open.get(rng.nextInt(open.size()));
                set(e[0], e[1], CHEST);
            }
        }
        for (int i = 0; i < size; i++) {
            for (int k = 0; k < size; k++) {
                if (at(i, k) == HEDGE && openNext(i, k) && rng.nextDouble() < 0.025) {
                    set(i, k, LANTERN);
                }
            }
        }
        // gazebo furniture, set against the two garden walls so the floor stays one open room
        for (int t = 0; t < gazebos.size(); t++) {
            int[] gz = gazebos.get(t);
            for (int[] c : gazeboCells(t)) {
                int x = gz[0] + c[0] * gz[2];
                int z = gz[1] + c[1] * gz[3];
                if (at(x, z) == GAZEBO) {
                    set(x, z, (byte) c[2]);
                }
            }
        }
    }

    /**
     * Furniture cells of gazebo theme {@code t} as {u, v, code}: u and v run from the maze side (-3) to the garden
     * wall (+3), so u = 2 is the row against one wall and v = 2 the row against the other.
     */
    public static int[][] gazeboCells(int theme) {
        return switch (theme) {
            case PICNIC -> new int[][] {{0, 0, DECOR}, {-1, 0, DECOR}, {1, 0, DECOR}, {2, 2, GAZEBO_CHEST}, {2, -1, DECOR}};
            case POTTING -> new int[][] {{2, -1, DECOR}, {2, 0, DECOR}, {2, 1, DECOR}, {2, 2, DECOR}, {1, 2, DECOR}, {0, 2, DECOR}};
            case READING -> new int[][] {{2, -1, DECOR}, {2, 0, DECOR}, {2, 1, DECOR}, {2, 2, GAZEBO_CHEST}, {0, 0, DECOR}, {-1, 2, DECOR}};
            default -> new int[][] {{0, 0, DECOR}, {2, 0, DECOR}, {0, 2, DECOR}};
        };
    }

    private boolean openNext(int i, int k) {
        return walkable(at(i + 1, k)) || walkable(at(i - 1, k)) || walkable(at(i, k + 1)) || walkable(at(i, k - 1));
    }

    public static boolean walkable(byte c) {
        return c == LAWN || c == PATH || c == GATE || c == PIT || c == PIT_PATH || c == LEDGE || c == STAIR_LOW || c == STAIR_HIGH
                || c == GAZEBO;
    }

    /** Height a player stands at over a walkable cell, in blocks above the lawn: the pit is two down. */
    public static int level(byte c) {
        return c == PIT || c == PIT_PATH ? -2 : c == STAIR_LOW ? -1 : 0;
    }

    /**
     * Null when the maze is fully passable: from the south gate every walkable cell is reached, the four gates
     * included, and the pit round the altar can be entered and left again. Else what is wrong.
     */
    public String passability() {
        boolean[] seen = new boolean[size * size];
        ArrayDeque<Integer> queue = new ArrayDeque<>();
        int start = wh * size + (size - 1);
        if (!walkable(code[start])) {
            return "south gate blocked";
        }
        seen[start] = true;
        queue.add(start);
        int reached = 0;
        while (!queue.isEmpty()) {
            int c = queue.poll();
            reached++;
            int i = c / size;
            int k = c % size;
            for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                int a = i + d[0];
                int b = k + d[1];
                if (a < 0 || b < 0 || a >= size || b >= size) {
                    continue;
                }
                int id = a * size + b;
                byte to = code[id];
                if (seen[id] || !walkable(to) || Math.abs(level(to) - level(code[c])) > 1) {
                    continue;
                }
                seen[id] = true;
                queue.add(id);
            }
        }
        int walk = 0;
        int firstMissed = -1;
        for (int id = 0; id < code.length; id++) {
            if (walkable(code[id])) {
                walk++;
                if (!seen[id] && firstMissed < 0) {
                    firstMissed = id;
                }
            }
        }
        if (firstMissed >= 0) {
            return "reached " + reached + " of " + walk + " open cells; first sealed off at " + (firstMissed / size - wh) + ","
                    + (firstMissed % size - wh) + " from the centre";
        }
        int[][] gates = {{wh, 0}, {wh, size - 1}, {0, wh}, {size - 1, wh}};
        for (int[] g : gates) {
            if (!seen[g[0] * size + g[1]]) {
                return "gate " + (g[0] - wh) + "," + (g[1] - wh) + " not reached";
            }
        }
        if (!seen[wh * size + wh + 3]) {
            return "altar side not reached";
        }
        return null;
    }

    public int count(byte c) {
        int out = 0;
        for (byte b : code) {
            if (b == c) {
                out++;
            }
        }
        return out;
    }
}
