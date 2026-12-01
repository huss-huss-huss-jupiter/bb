package pl.bbingame;

import java.util.*;

/** Cały model: kostki, kości, animacje, display, tekstura. */
public final class Project {
    public static final String[] SLOTS = {
            "thirdperson_righthand", "thirdperson_lefthand",
            "firstperson_righthand", "firstperson_lefthand",
            "head", "gui", "ground", "fixed"};
    public static final String[] SLOT_PL = {
            "3 os. prawa", "3 os. lewa", "1 os. prawa", "1 os. lewa",
            "Głowa", "GUI", "Ziemia", "Ramka"};
    public static final int EMPTY = 0xFFB9B9C8;
    public static final double[] ZERO3 = {0, 0, 0};
    public static final double[] ONE3 = {1, 1, 1};

    public String name = "model";
    public int tw = 64, th = 64;
    public int[] px = new int[64 * 64];
    public final List<Bone> bones = new ArrayList<>();
    public final List<Cube> cubes = new ArrayList<>();
    public final List<Anim> anims = new ArrayList<>();
    public final Map<String, Disp> disp = new LinkedHashMap<>();

    public Project() {
        Arrays.fill(px, EMPTY);
        for (String s : SLOTS) disp.put(s, Disp.def(s));
    }

    public static Project starter() {
        Project p = new Project();
        Bone root = new Bone();
        root.name = "root";
        root.origin = new double[]{8, 0, 8};
        p.bones.add(root);
        Cube c = new Cube();
        c.name = "kostka";
        c.bone = "root";
        c.from = new double[]{4, 0, 4};
        c.to = new double[]{12, 8, 12};
        c.origin = c.center();
        p.cubes.add(c);
        return p;
    }

    // ===================== klasy danych =====================

    public static final class Cube {
        public String name = "kostka";
        public String bone;
        public double[] from = {6, 6, 6}, to = {10, 10, 10}, origin = {8, 8, 8}, rot = {0, 0, 0};
        public double inflate = 0;
        public boolean boxUv = true;
        public double[] uv = {0, 0};
        public double[][] fuv = new double[6][4];
        public boolean visible = true;

        public Cube copy() {
            Cube c = new Cube();
            c.name = name;
            c.bone = bone;
            c.from = from.clone();
            c.to = to.clone();
            c.origin = origin.clone();
            c.rot = rot.clone();
            c.inflate = inflate;
            c.boxUv = boxUv;
            c.uv = uv.clone();
            for (int i = 0; i < 6; i++) c.fuv[i] = fuv[i].clone();
            c.visible = visible;
            return c;
        }

        public double[] lo() {
            return new double[]{Math.min(from[0], to[0]), Math.min(from[1], to[1]), Math.min(from[2], to[2])};
        }

        public double[] hi() {
            return new double[]{Math.max(from[0], to[0]), Math.max(from[1], to[1]), Math.max(from[2], to[2])};
        }

        public double[] center() {
            return new double[]{(from[0] + to[0]) / 2, (from[1] + to[1]) / 2, (from[2] + to[2]) / 2};
        }

        /** Kolejność ścian: 0 north, 1 east, 2 south, 3 west, 4 up, 5 down. Zwraca [u0,v0,u1,v1] w pikselach. */
        public double[] faceUv(int f) {
            if (!boxUv) return fuv[f].clone();
            double w = Math.abs(to[0] - from[0]), h = Math.abs(to[1] - from[1]), d = Math.abs(to[2] - from[2]);
            double u = uv[0], v = uv[1];
            switch (f) {
                case 0: return new double[]{u + d, v + d, u + d + w, v + d + h};
                case 1: return new double[]{u, v + d, u + d, v + d + h};
                case 2: return new double[]{u + 2 * d + w, v + d, u + 2 * d + 2 * w, v + d + h};
                case 3: return new double[]{u + d + w, v + d, u + 2 * d + w, v + d + h};
                case 4: return new double[]{u + d, v, u + d + w, v + d};
                default: return new double[]{u + d + w, v, u + d + 2 * w, v + d};
            }
        }

        public int boxW() {
            double w = Math.abs(to[0] - from[0]), d = Math.abs(to[2] - from[2]);
            return (int) Math.ceil(2 * (w + d));
        }

        public int boxH() {
            double h = Math.abs(to[1] - from[1]), d = Math.abs(to[2] - from[2]);
            return (int) Math.ceil(d + h);
        }
    }

    public static final class Bone {
        public String name = "kość";
        public String parent;
        public double[] origin = {0, 0, 0}, rot = {0, 0, 0};
        public boolean visible = true;
    }

    public static final class Key {
        public double time;
        public double[] v = new double[3];
        public boolean smooth;
    }

    public static final class BoneAnim {
        public final List<Key> rot = new ArrayList<>(), pos = new ArrayList<>(), scl = new ArrayList<>();

        public List<Key> ch(int i) {
            return i == 0 ? rot : i == 1 ? pos : scl;
        }
    }

    public static final class Anim {
        public String name = "animacja";
        public double length = 1.0;
        public boolean loop = true;
        public final Map<String, BoneAnim> bones = new LinkedHashMap<>();

        public BoneAnim get(String bone, boolean create) {
            BoneAnim b = bones.get(bone);
            if (b == null && create) {
                b = new BoneAnim();
                bones.put(bone, b);
            }
            return b;
        }
    }

    public static final class Disp {
        public double[] rot = {0, 0, 0}, tr = {0, 0, 0}, sc = {1, 1, 1};

        public Disp copy() {
            Disp d = new Disp();
            d.rot = rot.clone();
            d.tr = tr.clone();
            d.sc = sc.clone();
            return d;
        }

        public static Disp def(String s) {
            Disp d = new Disp();
            switch (s) {
                case "gui":
                    d.rot = new double[]{30, 225, 0};
                    d.sc = new double[]{.625, .625, .625};
                    break;
                case "ground":
                    d.tr = new double[]{0, 3, 0};
                    d.sc = new double[]{.25, .25, .25};
                    break;
                case "fixed":
                    d.sc = new double[]{.5, .5, .5};
                    break;
                case "thirdperson_righthand":
                case "thirdperson_lefthand":
                    d.rot = new double[]{75, 45, 0};
                    d.tr = new double[]{0, 2.5, 0};
                    d.sc = new double[]{.375, .375, .375};
                    break;
                case "firstperson_righthand":
                    d.rot = new double[]{0, 45, 0};
                    d.sc = new double[]{.4, .4, .4};
                    break;
                case "firstperson_lefthand":
                    d.rot = new double[]{0, 225, 0};
                    d.sc = new double[]{.4, .4, .4};
                    break;
                default:
                    break;
            }
            return d;
        }
    }

    // ===================== wyszukiwanie / nazwy =====================

    public Bone bone(String n) {
        if (n == null) return null;
        for (Bone b : bones) if (b.name.equals(n)) return b;
        return null;
    }

    public Cube cube(String n) {
        if (n == null) return null;
        for (Cube c : cubes) if (c.name.equals(n)) return c;
        return null;
    }

    public List<Bone> children(Bone b) {
        List<Bone> r = new ArrayList<>();
        for (Bone x : bones) if (b.name.equals(x.parent)) r.add(x);
        return r;
    }

    /** true jeśli x == anc albo x jest potomkiem anc. */
    public boolean isDesc(Bone anc, Bone x) {
        int g = 0;
        while (x != null && g++ < 64) {
            if (x == anc) return true;
            x = bone(x.parent);
        }
        return false;
    }

    private boolean used(String n, Object self) {
        for (Cube c : cubes) if (c != self && c.name.equals(n)) return true;
        for (Bone b : bones) if (b != self && b.name.equals(n)) return true;
        return false;
    }

    public String unique(String base, Object self) {
        if (base == null || base.isBlank()) base = "obiekt";
        if (!used(base, self)) return base;
        for (int i = 1; i < 10000; i++) {
            String n = base + "_" + i;
            if (!used(n, self)) return n;
        }
        return base + "_x";
    }

    public void renameBone(Bone b, String nn) {
        nn = unique(nn, b);
        String old = b.name;
        if (old.equals(nn)) return;
        b.name = nn;
        for (Cube c : cubes) if (old.equals(c.bone)) c.bone = nn;
        for (Bone x : bones) if (old.equals(x.parent)) x.parent = nn;
        for (Anim a : anims) {
            BoneAnim ba = a.bones.remove(old);
            if (ba != null) a.bones.put(nn, ba);
        }
    }

    public void deleteBone(Bone b) {
        Set<String> names = new HashSet<>();
        collect(b, names);
        cubes.removeIf(c -> c.bone != null && names.contains(c.bone));
        bones.removeIf(x -> names.contains(x.name));
        for (Anim a : anims) for (String n : names) a.bones.remove(n);
    }

    private void collect(Bone b, Set<String> out) {
        out.add(b.name);
        for (Bone c : children(b)) if (!out.contains(c.name)) collect(c, out);
    }

    public boolean visible(Cube c) {
        if (!c.visible) return false;
        Bone b = bone(c.bone);
        int g = 0;
        while (b != null && g++ < 64) {
            if (!b.visible) return false;
            b = bone(b.parent);
        }
        return true;
    }

    public void copyFrom(Project o) {
        name = o.name;
        tw = o.tw;
        th = o.th;
        px = o.px.clone();
        bones.clear();
        bones.addAll(o.bones);
        cubes.clear();
        cubes.addAll(o.cubes);
        anims.clear();
        anims.addAll(o.anims);
        disp.clear();
        disp.putAll(o.disp);
        for (String s : SLOTS) disp.putIfAbsent(s, Disp.def(s));
    }

    // ===================== macierze / animacja =====================

    public Map<String, M> boneMats(Anim anim, double t) {
        Map<String, M> memo = new HashMap<>();
        for (Bone b : bones) boneMat(b, anim, t, memo, 0);
        return memo;
    }

    private M boneMat(Bone b, Anim anim, double t, Map<String, M> memo, int depth) {
        M m = memo.get(b.name);
        if (m != null) return m;
        M parent = M.id();
        if (b.parent != null && depth < 32) {
            Bone p = bone(b.parent);
            if (p != null) parent = boneMat(p, anim, t, memo, depth + 1);
        }
        double[] rot = b.rot.clone(), pos = {0, 0, 0}, sc = {1, 1, 1};
        if (anim != null) {
            BoneAnim ba = anim.bones.get(b.name);
            if (ba != null) {
                double[] r = eval(ba.rot, t, ZERO3), p2 = eval(ba.pos, t, ZERO3), s2 = eval(ba.scl, t, ONE3);
                for (int i = 0; i < 3; i++) {
                    rot[i] += r[i];
                    pos[i] = p2[i];
                    sc[i] = s2[i];
                }
            }
        }
        double[] o = b.origin;
        m = parent.mul(M.t(o[0] + pos[0], o[1] + pos[1], o[2] + pos[2]))
                .mul(M.eulerZYX(rot[0], rot[1], rot[2]))
                .mul(M.s(sc[0], sc[1], sc[2]))
                .mul(M.t(-o[0], -o[1], -o[2]));
        memo.put(b.name, m);
        return m;
    }

    public M cubeMat(Cube c, Map<String, M> bm) {
        M base = (c.bone != null && bm.containsKey(c.bone)) ? bm.get(c.bone) : M.id();
        double[] o = c.origin;
        return base.mul(M.t(o[0], o[1], o[2])).mul(M.eulerZYX(c.rot[0], c.rot[1], c.rot[2])).mul(M.t(-o[0], -o[1], -o[2]));
    }

    public static double[] eval(List<Key> l, double t, double[] def) {
        if (l.isEmpty()) return def.clone();
        Key a = null, b = null;
        for (Key k : l) if (k.time <= t + 1e-9) a = k;
        for (Key k : l) {
            if (k.time >= t - 1e-9) {
                b = k;
                break;
            }
        }
        if (a == null) return b.v.clone();
        if (b == null) return a.v.clone();
        if (a == b || b.time - a.time < 1e-9) return a.v.clone();
        double f = (t - a.time) / (b.time - a.time);
        if (a.smooth || b.smooth) f = f * f * (3 - 2 * f);
        double[] r = new double[3];
        for (int i = 0; i < 3; i++) r[i] = a.v[i] + (b.v[i] - a.v[i]) * f;
        return r;
    }

    /** Ustawia jedną składową klatki w czasie t (tworzy klatkę jeśli jej nie ma). */
    public static void setKey(List<Key> l, double t, int axis, double val, double[] def) {
        Key k = null;
        for (Key q : l) if (Math.abs(q.time - t) < 0.005) k = q;
        if (k == null) {
            k = new Key();
            k.time = t;
            k.v = eval(l, t, def);
            l.add(k);
            l.sort(Comparator.comparingDouble(q -> q.time));
        }
        k.v[axis] = val;
    }

    // ===================== tekstura =====================

    public int get(int x, int y) {
        if (x < 0 || y < 0 || x >= tw || y >= th) return 0;
        return px[y * tw + x];
    }

    public void set(int x, int y, int c) {
        if (x < 0 || y < 0 || x >= tw || y >= th) return;
        px[y * tw + x] = c;
    }

    public void resizeTex(int nw, int nh) {
        nw = Math.max(1, Math.min(1024, nw));
        nh = Math.max(1, Math.min(1024, nh));
        int[] n = new int[nw * nh];
        Arrays.fill(n, EMPTY);
        for (int y = 0; y < Math.min(th, nh); y++)
            for (int x = 0; x < Math.min(tw, nw); x++) n[y * nw + x] = px[y * tw + x];
        tw = nw;
        th = nh;
        px = n;
    }

    public void flood(int x, int y, int col) {
        if (x < 0 || y < 0 || x >= tw || y >= th) return;
        int target = px[y * tw + x];
        if (target == col) return;
        int[] q = new int[tw * th];
        boolean[] seen = new boolean[tw * th];
        int head = 0, tail = 0;
        q[tail++] = y * tw + x;
        seen[y * tw + x] = true;
        while (head < tail) {
            int i = q[head++];
            px[i] = col;
            int cx = i % tw, cy = i / tw;
            int[][] nb = {{cx + 1, cy}, {cx - 1, cy}, {cx, cy + 1}, {cx, cy - 1}};
            for (int[] n : nb) {
                if (n[0] < 0 || n[1] < 0 || n[0] >= tw || n[1] >= th) continue;
                int j = n[1] * tw + n[0];
                if (!seen[j] && px[j] == target) {
                    seen[j] = true;
                    q[tail++] = j;
                }
            }
        }
    }

    // ===================== UV =====================

    public int[] nextFreeUv(Cube c) {
        int bw = c.boxW(), bh = c.boxH();
        if (bw > tw || bh > th) return new int[]{0, 0};
        for (int y = 0; y <= th - bh; y++) {
            for (int x = 0; x <= tw - bw; x++) {
                boolean ok = true;
                for (Cube o : cubes) {
                    if (o == c || !o.boxUv) continue;
                    int ox = (int) o.uv[0], oy = (int) o.uv[1], ow = o.boxW(), oh = o.boxH();
                    if (x < ox + ow && ox < x + bw && y < oy + oh && oy < y + bh) {
                        ok = false;
                        break;
                    }
                }
                if (ok) return new int[]{x, y};
            }
        }
        return new int[]{0, 0};
    }

    /** Układa wszystkie kostki (box UV) po kolei w teksturze. */
    public void autoUv() {
        int x = 0, y = 0, rowH = 0;
        for (Cube c : cubes) {
            if (!c.boxUv) continue;
            int bw = c.boxW(), bh = c.boxH();
            if (x + bw > tw) {
                x = 0;
                y += rowH;
                rowH = 0;
            }
            c.uv = new double[]{x, y};
            x += bw;
            rowH = Math.max(rowH, bh);
        }
    }
}
