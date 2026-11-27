"""Voxel blockout kit: a numpy block world plus builder primitives (weathered masonry mixes, round and octagonal
towers, string courses on corbels, cone and gable roofs, windows, crenels, spiral stairs), a little forest terrain
and trees. Material names are vanilla block names, "S:<base>:<facing>:<half>" stairs, "L:<base>:<type>" slabs, plus
a few render-only names (candle, rune, lit_window, chain_link, phylactery, leaves_<wood>, log_<wood>).
"""
import math

import numpy as np
from scipy import ndimage

WALL = (("stone_bricks", 0.70), ("mossy_stone_bricks", 0.16), ("cracked_stone_bricks", 0.14))
TRIM = (("deepslate_bricks", 0.6), ("polished_deepslate", 0.25), ("cracked_deepslate_bricks", 0.15))
FOUND = (("cobblestone", 0.32), ("mossy_cobblestone", 0.3), ("stone", 0.14), ("andesite", 0.1),
         ("mossy_stone_bricks", 0.14))
ROOF = (("deepslate_tiles", 0.85), ("cracked_deepslate_tiles", 0.15))
FLOOR = (("polished_andesite", 0.5), ("stone_bricks", 0.3), ("polished_deepslate", 0.2))


def hsh(x, y, z, seed=0):
    v = np.sin(np.asarray(x) * 12.9898 + np.asarray(y) * 78.233 + np.asarray(z) * 37.719 + seed * 4.1) * 43758.5453
    return v - np.floor(v)


def wall_mix(y, g0):
    m = 0.08 + 0.24 * float(np.clip((g0 + 12 - y) / 12, 0, 1))
    return (("stone_bricks", 0.80 - m), ("mossy_stone_bricks", m), ("cracked_stone_bricks", 0.12),
            ("stone_bricks", 0.08))


def toward(dx, dz):
    """facing (as a stair 'facing') that points from the cell toward the centre"""
    dx, dz = np.asarray(dx), np.asarray(dz)
    return np.where(np.abs(dx) >= np.abs(dz), np.where(dx > 0, "west", "east"), np.where(dz > 0, "north", "south"))


OPP = {"north": "south", "south": "north", "east": "west", "west": "east"}


class World:
    def __init__(self, X=240, Y=170, Z=240, seed=1):
        self.W = np.zeros((X, Y, Z), np.uint16)
        self.X, self.Y, self.Z = X, Y, Z
        self.mats, self.mi = ["air"], {"air": 0}
        self.XX, self.ZZ = np.meshgrid(np.arange(X), np.arange(Z), indexing="ij")
        self.rng = np.random.default_rng(seed)
        self.H = None
        self.seed = seed

    # ---------- basic access
    def m(self, name):
        i = self.mi.get(name)
        if i is None:
            i = self.mi[name] = len(self.mats)
            self.mats.append(name)
        return i

    def inb(self, x, y, z):
        return 0 <= x < self.X and 0 <= y < self.Y and 0 <= z < self.Z

    def put(self, x, y, z, name, only_air=False):
        x, y, z = int(round(x)), int(round(y)), int(round(z))
        if not self.inb(x, y, z):
            return
        if only_air and self.W[x, y, z]:
            return
        self.W[x, y, z] = self.m(name) if name != "air" else 0

    def get(self, x, y, z):
        x, y, z = int(round(x)), int(round(y)), int(round(z))
        if not self.inb(x, y, z):
            return "air"
        return self.mats[self.W[x, y, z]]

    def ids_for(self, mat, xs, y, zs):
        """mat: name, or a mix ((name, weight), ...) -> id array for the given cells"""
        if isinstance(mat, str):
            return np.full(len(xs), self.m(mat) if mat != "air" else 0, np.uint16)
        names = [n for n, _ in mat]
        w = np.cumsum([wt for _, wt in mat])
        w = w / w[-1]
        r = hsh(xs, y, zs, self.seed)
        k = np.searchsorted(w, r)
        ids = np.array([self.m(n) for n in names], np.uint16)
        return ids[np.clip(k, 0, len(ids) - 1)]

    def layer(self, y, mask, mat, only_air=False):
        if y < 0 or y >= self.Y:
            return
        xs, zs = np.nonzero(mask)
        if only_air:
            keep = self.W[xs, y, zs] == 0
            xs, zs = xs[keep], zs[keep]
        if len(xs):
            self.W[xs, y, zs] = self.ids_for(mat, xs, y, zs)

    def clear(self, y, mask):
        if 0 <= y < self.Y:
            self.W[:, y, :][mask] = 0

    def stairs_layer(self, y, mask, cx, cz, base, half="bottom", outward=False):
        """stairs whose tall side faces the centre (roofs) or away from it (outward=True)"""
        xs, zs = np.nonzero(mask)
        if not len(xs) or not 0 <= y < self.Y:
            return
        f = toward(xs - cx, zs - cz)
        for fc in ("north", "south", "east", "west"):
            sel = f == fc
            if sel.any():
                face = OPP[fc] if outward else fc
                self.W[xs[sel], y, zs[sel]] = self.m(f"S:{base}:{face}:{half}")

    # ---------- shapes (2D masks)
    def disc(self, cx, cz, r):
        return (self.XX - cx) ** 2 + (self.ZZ - cz) ** 2 <= (r + 0.4) ** 2

    def ring(self, cx, cz, r, th=1):
        return self.disc(cx, cz, r) & ~self.disc(cx, cz, r - th)

    def rect(self, x0, x1, z0, z1):
        return (self.XX >= min(x0, x1)) & (self.XX <= max(x0, x1)) & (self.ZZ >= min(z0, z1)) & (self.ZZ <= max(z0, z1))

    def octa(self, cx, cz, r):
        dx, dz = np.abs(self.XX - cx), np.abs(self.ZZ - cz)
        return (dx <= r) & (dz <= r) & (dx + dz <= r * 1.42 + 0.5)

    def angle(self, cx, cz):
        return np.arctan2(self.ZZ - cz, self.XX - cx)

    # ---------- terrain
    def terrain(self, base=20, amp=3.0, hmod=None, clearing=None):
        n = self.rng.normal(size=(self.X, self.Z))
        big = ndimage.gaussian_filter(n, 14)
        big /= np.abs(big).max()
        small = ndimage.gaussian_filter(self.rng.normal(size=(self.X, self.Z)), 3)
        small /= np.abs(small).max()
        H = base + amp * big + 0.9 * small
        if hmod is not None:
            H = hmod(H)
        H = np.round(H).astype(int)
        self.H = H
        gy, gx = np.gradient(H.astype(float))
        slope = np.hypot(gx, gy)
        patch = ndimage.gaussian_filter(self.rng.normal(size=(self.X, self.Z)), 4)
        for y in range(max(H.min() - 4, 0), H.max() + 1):
            col = H >= y
            if not col.any():
                continue
            top = H == y
            below = (H > y) & (H <= y + 3)
            deep = H > y + 3
            self.layer(y, deep, (("stone", 0.7), ("andesite", 0.15), ("tuff", 0.15)))
            self.layer(y, below, (("dirt", 0.8), ("coarse_dirt", 0.2)))
            rocky = top & (slope > 1.6)
            self.layer(y, rocky, (("stone", 0.45), ("andesite", 0.2), ("mossy_cobblestone", 0.2), ("cobblestone", 0.15)))
            g = top & ~rocky
            self.layer(y, g & (patch > 0.25), "podzol")
            self.layer(y, g & (patch < -0.3), (("moss_block", 0.6), ("grass_block", 0.4)))
            self.layer(y, g & (patch >= -0.3) & (patch <= 0.25), (("grass_block", 0.9), ("coarse_dirt", 0.1)))
        self.clearing = clearing

    def forest(self, n=70, avoid=None, margin=6):
        """TF-ish canopy: big dark oaks, oaks, a few spruces. avoid: 2D bool mask of no-tree ground"""
        placed = []
        tries = 0
        while len(placed) < n and tries < n * 30:
            tries += 1
            x = int(self.rng.integers(margin, self.X - margin))
            z = int(self.rng.integers(margin, self.Z - margin))
            if avoid is not None and avoid[x, z]:
                continue
            if any((x - a) ** 2 + (z - b) ** 2 < 64 for a, b in placed):
                continue
            placed.append((x, z))
            k = self.rng.random()
            if k < 0.45:
                self.tree_dark(x, z)
            elif k < 0.85:
                self.tree_oak(x, z)
            else:
                self.tree_spruce(x, z)

    def _blob(self, cx, cy, cz, rx, ry, rz, mat, holes=0.18):
        x0, x1 = int(cx - rx - 1), int(cx + rx + 2)
        y0, y1 = int(cy - ry - 1), int(cy + ry + 2)
        z0, z1 = int(cz - rz - 1), int(cz + rz + 2)
        x0, y0, z0 = max(x0, 0), max(y0, 0), max(z0, 0)
        x1, y1, z1 = min(x1, self.X), min(y1, self.Y), min(z1, self.Z)
        if x1 <= x0 or y1 <= y0 or z1 <= z0:
            return
        gx, gy, gz = np.meshgrid(np.arange(x0, x1), np.arange(y0, y1), np.arange(z0, z1), indexing="ij")
        d = ((gx - cx) / rx) ** 2 + ((gy - cy) / ry) ** 2 + ((gz - cz) / rz) ** 2
        r = hsh(gx, gy, gz, 7)
        m = (d <= 1.0) & ~((d > 0.55) & (r < holes))
        sub = self.W[x0:x1, y0:y1, z0:z1]
        sub[m & (sub == 0)] = self.m(mat)

    def tree_dark(self, x, z):
        g = self.H[x, z] + 1
        h = int(self.rng.integers(9, 15))
        for dx in (0, 1):
            for dz in (0, 1):
                for y in range(g, g + h):
                    self.put(x + dx, y, z + dz, "log_dark_oak")
        for _ in range(3):
            ox, oz = self.rng.uniform(-3, 3, 2)
            self._blob(x + 0.5 + ox, g + h + self.rng.uniform(-1, 1), z + 0.5 + oz, 5.5, 3.2, 5.5, "leaves_dark_oak")

    def tree_oak(self, x, z):
        g = self.H[x, z] + 1
        h = int(self.rng.integers(6, 10))
        for y in range(g, g + h):
            self.put(x, y, z, "log_oak")
        self._blob(x, g + h, z, 3.8, 3.0, 3.8, "leaves_oak")

    def tree_spruce(self, x, z):
        g = self.H[x, z] + 1
        h = int(self.rng.integers(12, 18))
        for y in range(g, g + h):
            self.put(x, y, z, "log_spruce")
        for i in range(h - 3):
            y = g + 3 + i
            r = 0.5 + (h - 3 - i) * 0.32 * (1.0 if i % 3 else 0.75)
            m = self.disc(x, z, r) & self.rect(x - 6, x + 6, z - 6, z + 6)
            self.layer(y, m, "leaves_spruce", only_air=True)
        self.put(x, g + h, z, "leaves_spruce")

    # ---------- builder primitives
    def solid_column(self, mask, y0, y1, mat, only_air=False):
        for y in range(y0, y1 + 1):
            self.layer(y, mask, mat if not callable(mat) else mat(y), only_air)

    def foundation(self, mask, ytop, mat=FOUND):
        """fill a footprint down into the terrain so nothing floats"""
        xs, zs = np.nonzero(mask)
        for x, z in zip(xs, zs):
            for y in range(min(self.H[x, z] - 3, ytop), ytop + 1):
                self.W[x, y, z] = self.ids_for(mat, np.array([x]), y, np.array([z]))[0]

    def band(self, cx, cz, y, mask_out, mat=TRIM, corbel="deepslate_brick"):
        """string course: mask_out (thin outer ring) solid at y, upside-down stairs under it"""
        self.layer(y, mask_out, mat)
        self.stairs_layer(y - 1, mask_out & (self.W[:, y - 1, :] == 0), cx, cz, corbel, "top")

    def cone(self, cx, cz, y0, R, H, base="deepslate_tile", full=ROOF, octagonal=False, finial="oxidized_cut_copper",
             tip=4):
        prev = None
        for k in range(H + 1):
            r = R * (1 - k / H)
            if r < 0.3:
                break
            m = self.octa(cx, cz, r) if octagonal else self.disc(cx, cz, r)
            nxt_r = R * (1 - (k + 1) / H)
            nm = (self.octa(cx, cz, nxt_r) if octagonal else self.disc(cx, cz, nxt_r)) if nxt_r >= 0.3 else np.zeros_like(m)
            self.layer(y0 + k, m & nm, full)
            self.stairs_layer(y0 + k, m & ~nm, cx, cz, base, "bottom")
            prev = y0 + k
        top = (prev or y0) + 1
        for i in range(tip):
            self.put(cx, top + i, cz, finial if i < tip - 1 else "lightning_rod" if False else finial)
        return top + tip

    def window(self, cx, cz, ang, r, th, y0, h, glass="dark_window", trim="polished_deepslate"):
        """a lancet slit through a round wall at angle ang"""
        ca, sa = math.cos(ang), math.sin(ang)
        cells = []
        for rr in np.arange(r - th + 0.5, r + 0.6, 0.5):
            c = (int(round(cx + ca * rr)), int(round(cz + sa * rr)))
            if c not in cells:
                cells.append(c)
        if not cells:
            return
        outer, inner = cells[-1], cells[0]
        for y in range(y0, y0 + h):
            for c in cells:
                self.put(c[0], y, c[1], "air")
            self.put(inner[0], y, inner[1], glass)
        self.put(outer[0], y0 + h, outer[1], trim)
        self.put(outer[0], y0 - 1, outer[1], "L:polished_deepslate:top")

    def crenels(self, cx, cz, y, ring_mask, n=None, mat=WALL, gap=2):
        a = self.angle(cx, cz)
        r = np.sqrt((self.XX - cx) ** 2 + (self.ZZ - cz) ** 2)
        seg = np.floor((a + math.pi) * r / gap).astype(int)
        mer = ring_mask & (seg % 2 == 0)
        self.layer(y, ring_mask, mat)
        self.layer(y + 1, mer, mat)
        self.layer(y + 2, mer & (hsh(self.XX, y, self.ZZ, 3) < 0.15), "air")

    def spiral(self, cx, cz, y0, y1, r_in, r_out, step=0.36, mat="S:stone_brick", newel=TRIM, start=0.0, cw=1):
        """spiral stair: one step every `step` radians; tread blocks between radii"""
        n = int((y1 - y0) * 2)
        for i in range(n):
            a = start + cw * i * step / 2
            y = y0 + i // 2
            for rr in np.arange(r_in, r_out + 0.01, 0.5):
                x, z = cx + math.cos(a) * rr, cz + math.sin(a) * rr
                if i % 2 == 0:
                    self.put(x, y, z, "L:stone_brick:bottom" if True else mat)
                else:
                    self.put(x, y, z, "L:stone_brick:double")
        for y in range(y0, y1 + 1):
            self.put(cx, y, cz, "deepslate_bricks")

    def line(self, p0, p1, mat, th=0, only_air=False):
        p0, p1 = np.array(p0, float), np.array(p1, float)
        n = int(np.linalg.norm(p1 - p0) * 2) + 1
        for t in np.linspace(0, 1, n):
            p = p0 + (p1 - p0) * t
            if th:
                for dx in range(-th, th + 1):
                    for dy in range(-th, th + 1):
                        for dz in range(-th, th + 1):
                            if dx * dx + dy * dy + dz * dz <= th * th + 0.5:
                                self.put(p[0] + dx, p[1] + dy, p[2] + dz, mat, only_air)
            else:
                self.put(p[0], p[1], p[2], mat, only_air)

    def candles(self, mask, y, density=0.5, seed=0):
        xs, zs = np.nonzero(mask)
        r = hsh(xs, y, zs, 11 + seed)
        for x, z in zip(xs[r < density], zs[r < density]):
            if self.W[x, y, z] == 0 and self.W[x, y - 1, z] != 0:
                self.W[x, y, z] = self.m("candle")


def gable(w, x0, x1, z0, z1, y0, axis="z", base="deepslate_tile", full=ROOF, under="stone_bricks", ends=None, g0=0):
    """steep gable roof over a rectangle; ridge runs along `axis`. ends: wall mix to fill the gable triangles."""
    if axis == "z":
        a0, a1, b0, b1 = x0, x1, z0, z1
    else:
        a0, a1, b0, b1 = z0, z1, x0, x1
    mid = (a0 + a1) / 2
    half = (a1 - a0) / 2
    k = 0
    while half - k >= -0.01:
        y = y0 + k
        lo, hi = mid - (half - k), mid + (half - k)
        for b in range(b0, b1 + 1):
            for a, fc in ((lo, "pos"), (hi, "neg")):
                ia = int(round(a))
                if axis == "z":
                    facing = "east" if fc == "pos" else "west"
                    x, z = ia, b
                else:
                    facing = "south" if fc == "pos" else "north"
                    x, z = b, ia
                if hi - lo < 0.9:
                    w.put(x, y, z, "deepslate_tiles")
                else:
                    w.put(x, y, z, f"S:{base}:{facing}:bottom")
                    ia2 = ia + (1 if fc == "pos" else -1)
                    if axis == "z":
                        w.put(ia2, y, b, under)
                    else:
                        w.put(b, y, ia2, under)
            if ends is not None and b in (b0, b1):
                for a in range(int(round(lo)) + 1, int(round(hi))):
                    if axis == "z":
                        w.put(a, y, b, ends[0] if hsh(a, y, b) < 0.8 else ends[1])
                    else:
                        w.put(b, y, a, ends[0] if hsh(a, y, b) < 0.8 else ends[1])
        k += 1
    return y0 + k


def pointed(d, a, h):
    """height of a pointed arch of half-width a and rise h at offset d (None outside)"""
    d = abs(d)
    if d > a + 0.01:
        return None
    return h * math.sqrt(max(0.0, 1 - (d / (a + 0.5)) ** 2)) ** 0.75
