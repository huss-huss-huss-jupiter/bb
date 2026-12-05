package pl.bbingame;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gl.ShaderProgramKeys;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.text.Text;
import org.joml.Matrix4f;
import org.lwjgl.glfw.GLFW;
import pl.bbingame.Project.Anim;
import pl.bbingame.Project.Bone;
import pl.bbingame.Project.BoneAnim;
import pl.bbingame.Project.Cube;
import pl.bbingame.Project.Disp;
import pl.bbingame.Project.Key;

import java.nio.file.Path;
import java.util.*;
import java.util.function.*;

/**
 * Blockbench w grze. Prawy Ctrl + U.
 * Tryby: Edit (kostki/kości/pivot/rotacja/UV), Paint (malowanie po modelu i po teksturze),
 * Animate (oś czasu, klatki kluczowe), Display (podgląd w ręku / na głowie / GUI / ziemia / ramka).
 */
public class EditorScreen extends Screen {
    enum Mode { EDIT, PAINT, ANIMATE, DISPLAY }

    // ===================== stan globalny (zostaje między otwarciami) =====================
    static Mode mode = Mode.EDIT;
    static double yaw = 215, pitch = 25, zoom = 5;
    static double[] cam = {8, 8, 8};
    static int tool = 0, ptool = 0, brush = 1, dispSlot = 5, animIdx = 0, uvFace = 0;
    static double snap = 1, animTime = 0, tlPps = 120, tlOff = 0, tvZoom = 0, tvPx = 0, tvPy = 0;
    static boolean playing = false;
    static int camMode = 0; // 0 normal, 1 obrót palcem, 2 przesuwanie palcem
    static int color = 0xFF3FA7D6;
    static final ArrayDeque<String> undo = new ArrayDeque<>(), redo = new ArrayDeque<>();

    // ===================== stałe =====================
    static final int TOP = 20, LEFT = 150, RIGHT = 204;
    static final int[] AXC = {0xFFE04040, 0xFF40C040, 0xFF4080F0};
    static final int EMPTY = 0xFFB9B9C8;
    static final int[] PAL = {
            0xFF000000, 0xFF1D2B53, 0xFF7E2553, 0xFF008751, 0xFFAB5236, 0xFF5F574F, 0xFFC2C3C7, 0xFFFFF1E8,
            0xFFFF004D, 0xFFFFA300, 0xFFFFEC27, 0xFF00E436, 0xFF29ADFF, 0xFF83769C, 0xFFFF77A8, 0xFFFFCCAA,
            0xFF291814, 0xFF111D35, 0xFF422136, 0xFF125359, 0xFF742F29, 0xFF49333B, 0xFFA28879, 0xFFF3EF7D,
            0xFFBE1250, 0xFFFF6C24, 0xFFA8E72E, 0xFF00B543, 0xFF065AB5, 0xFF754665, 0xFFFF6E59, 0xFFFF9D81};
    static final double[] SHADE = {0.8, 0.6, 0.8, 0.6, 1.0, 0.5};
    static final int[][][] CORN = {
            {{1, 1, 0}, {0, 1, 0}, {0, 0, 0}, {1, 0, 0}},
            {{1, 1, 1}, {1, 1, 0}, {1, 0, 0}, {1, 0, 1}},
            {{0, 1, 1}, {1, 1, 1}, {1, 0, 1}, {0, 0, 1}},
            {{0, 1, 0}, {0, 1, 1}, {0, 0, 1}, {0, 0, 0}},
            {{0, 1, 0}, {1, 1, 0}, {1, 1, 1}, {0, 1, 1}},
            {{0, 0, 1}, {1, 0, 1}, {1, 0, 0}, {0, 0, 0}}};
    static final int[] FACE_COL = {0xFFFF5555, 0xFF55FF55, 0xFF5555FF, 0xFFFFFF55, 0xFFFF55FF, 0xFF55FFFF};

    // ===================== instancja =====================
    final Project P;
    Cube selCube;
    Bone selBone;
    final List<W> ws = new ArrayList<>();
    W active, focus;
    boolean needRebuild = true;
    String toast = "";
    long toastUntil, lastNs = System.nanoTime();

    // viewport
    List<Fd> lastFaces = new ArrayList<>();
    double vs = 5, vcx, vcy;
    M V = M.id();
    boolean gizmoOk;
    double gx, gy;
    final double[] hx = new double[3], hy = new double[3], svx = new double[3], svy = new double[3];
    final double[] nhx = new double[3], nhy = new double[3], pStart3 = new double[3];
    boolean gNeg;
    int vdrag = 0, gAxis = -1;
    double gStart, gMx0, gMy0, lastMx, lastMy;
    int lastTx = -9999, lastTy = -9999;
    String lastKey = "";

    // overlay (lista plików)
    String ovTitle;
    List<Path> ovList;
    Consumer<Path> ovPick;
    int ovScroll;

    public EditorScreen() {
        super(Text.literal("Blockbench"));
        P = BBClient.project();
        if (mode == Mode.ANIMATE && P.anims.isEmpty()) newAnim();
    }

    @Override
    protected void init() {
        needRebuild = true;
    }

    @Override
    public void removed() {
        ProjectIO.autosave(P);
    }

    // ===================== układ =====================
    int botH() {
        return mode == Mode.ANIMATE ? 84 : 0;
    }

    int vx0() { return LEFT; }
    int vy0() { return TOP; }
    int vx1() { return width - RIGHT; }
    int vy1() { return height - botH(); }

    boolean inViewport(int mx, int my) {
        return mx >= vx0() && mx < vx1() && my >= vy0() && my < vy1();
    }

    // ===================== narzędzia pomocnicze =====================
    static int clampI(int v, int a, int b) { return Math.max(a, Math.min(b, v)); }
    static double clampD(double v, double a, double b) { return Math.max(a, Math.min(b, v)); }

    static String fmt(double v) {
        if (Math.abs(v - Math.rint(v)) < 1e-9) return Long.toString(Math.round(v));
        String s = String.format(Locale.ROOT, "%.3f", v).replaceAll("0+$", "");
        if (s.endsWith(".")) s = s.substring(0, s.length() - 1);
        return s;
    }

    static int shade(int col, double k) {
        int a = col >>> 24, r = (int) ((col >> 16 & 255) * k), g = (int) ((col >> 8 & 255) * k), b = (int) ((col & 255) * k);
        return a << 24 | r << 16 | g << 8 | b;
    }

    void toast(String s) {
        toast(s, s.length() > 60 ? 8000 : 3000);
    }

    void toast(String s, int ms) {
        toast = s;
        toastUntil = System.currentTimeMillis() + ms;
    }

    static double[] defV(int ch) { return ch == 2 ? Project.ONE3 : Project.ZERO3; }

    Anim curAnim() {
        if (P.anims.isEmpty()) return null;
        animIdx = Math.max(0, Math.min(animIdx, P.anims.size() - 1));
        return P.anims.get(animIdx);
    }

    Bone animBone() {
        if (selBone != null) return selBone;
        if (selCube != null && selCube.bone != null) return P.bone(selCube.bone);
        return null;
    }

    void newAnim() {
        Anim a = new Anim();
        a.name = "animacja" + (P.anims.size() + 1);
        P.anims.add(a);
        animIdx = P.anims.size() - 1;
        animTime = 0;
    }

    void setTime(double t) {
        Anim a = curAnim();
        double len = a == null ? 1 : a.length;
        animTime = Math.round(clampD(t, 0, len) * 100) / 100.0;
    }

    // ===================== undo / redo (snapshot całego projektu) =====================
    void pushUndo() {
        String s = ProjectIO.toJson(P);
        if (!undo.isEmpty() && undo.peekLast().equals(s)) return;
        undo.addLast(s);
        while (undo.size() > 60) undo.pollFirst();
        redo.clear();
    }

    void doUndo() {
        if (undo.isEmpty()) {
            toast("Nie ma czego cofać");
            return;
        }
        redo.addLast(ProjectIO.toJson(P));
        restore(undo.pollLast());
    }

    void doRedo() {
        if (redo.isEmpty()) return;
        undo.addLast(ProjectIO.toJson(P));
        restore(redo.pollLast());
    }

    void restore(String s) {
        String sc = selCube != null ? selCube.name : null, sb = selBone != null ? selBone.name : null;
        P.copyFrom(ProjectIO.fromJson(s));
        selCube = P.cube(sc);
        selBone = P.bone(sb);
        needRebuild = true;
    }

    // ===================== operacje na modelu =====================
    void addCube() {
        pushUndo();
        Cube c = new Cube();
        c.name = P.unique("kostka", null);
        Bone pb = selBone != null ? selBone : (selCube != null ? P.bone(selCube.bone) : null);
        c.bone = pb == null ? null : pb.name;
        c.origin = c.center();
        c.uv = intsToD(P.nextFreeUv(c));
        P.cubes.add(c);
        selCube = c;
        selBone = null;
        needRebuild = true;
    }

    static double[] intsToD(int[] a) { return new double[]{a[0], a[1]}; }

    void addBone() {
        pushUndo();
        Bone b = new Bone();
        b.name = P.unique("kość", null);
        Bone pb = selBone != null ? selBone : (selCube != null ? P.bone(selCube.bone) : null);
        b.parent = pb == null ? null : pb.name;
        b.origin = pb == null ? new double[]{8, 0, 8} : pb.origin.clone();
        P.bones.add(b);
        selBone = b;
        selCube = null;
        needRebuild = true;
    }

    void duplicate() {
        if (selCube == null) {
            toast("Zaznacz kostkę do skopiowania");
            return;
        }
        pushUndo();
        Cube n = selCube.copy();
        n.name = P.unique(selCube.name, null);
        n.uv = intsToD(P.nextFreeUv(n));
        P.cubes.add(n);
        selCube = n;
        needRebuild = true;
    }

    void deleteSel() {
        if (selCube != null) {
            pushUndo();
            P.cubes.remove(selCube);
            selCube = null;
        } else if (selBone != null) {
            pushUndo();
            P.deleteBone(selBone);
            selBone = null;
        }
        needRebuild = true;
    }

    void moveCube(Cube c, int ax, double v) {
        double d = v - c.from[ax];
        c.from[ax] += d;
        c.to[ax] += d;
        c.origin[ax] += d;
    }

    void shiftBone(Bone b, int ax, double d) {
        b.origin[ax] += d;
        for (Cube c : P.cubes) {
            if (b.name.equals(c.bone)) {
                c.from[ax] += d;
                c.to[ax] += d;
                c.origin[ax] += d;
            }
        }
        for (Bone ch : P.children(b)) shiftBone(ch, ax, d);
    }

    String cycleBone(String cur, Bone exclude) {
        List<String> opts = new ArrayList<>();
        opts.add(null);
        for (Bone b : P.bones) {
            if (exclude != null && P.isDesc(exclude, b)) continue;
            opts.add(b.name);
        }
        int i = opts.indexOf(cur);
        return opts.get((i + 1) % opts.size());
    }

    void toggleBoxUv(Cube c) {
        if (c.boxUv) {
            for (int f = 0; f < 6; f++) c.fuv[f] = c.faceUv(f);
            c.boxUv = false;
        } else {
            c.boxUv = true;
        }
    }

    // klatki
    Key findKey(List<Key> l, double t) {
        for (Key k : l) if (Math.abs(k.time - t) < 0.005) return k;
        return null;
    }

    void keyAll() {
        Bone b = animBone();
        Anim a = curAnim();
        if (b == null || a == null) {
            toast("Zaznacz kość");
            return;
        }
        pushUndo();
        BoneAnim ba = a.get(b.name, true);
        double t = Math.round(animTime * 100) / 100.0;
        for (int ch = 0; ch < 3; ch++) {
            List<Key> l = ba.ch(ch);
            if (findKey(l, t) == null) {
                Key k = new Key();
                k.time = t;
                k.v = Project.eval(l, t, defV(ch));
                l.add(k);
                l.sort(Comparator.comparingDouble(q -> q.time));
            }
        }
    }

    void delKey() {
        Bone b = animBone();
        Anim a = curAnim();
        if (b == null || a == null) return;
        BoneAnim ba = a.get(b.name, false);
        if (ba == null) return;
        pushUndo();
        double t = Math.round(animTime * 100) / 100.0;
        for (int ch = 0; ch < 3; ch++) ba.ch(ch).removeIf(k -> Math.abs(k.time - t) < 0.005);
    }

    void smoothKey() {
        Bone b = animBone();
        Anim a = curAnim();
        if (b == null || a == null) return;
        BoneAnim ba = a.get(b.name, false);
        if (ba == null) return;
        pushUndo();
        double t = Math.round(animTime * 100) / 100.0;
        for (int ch = 0; ch < 3; ch++) {
            Key k = findKey(ba.ch(ch), t);
            if (k != null) k.smooth = !k.smooth;
        }
    }

    // pliki
    void save() {
        try {
            Path f = ProjectIO.saveModel(P);
            toast("Zapisano: " + f.getFileName() + " (folder .minecraft/blockbench)");
        } catch (Exception e) {
            toast("Błąd zapisu: " + e.getMessage());
        }
    }

    void openFile() {
        openList("Otwórz model (.bbmodel)", ".bbmodel", p -> {
            try {
                pushUndo();
                Project n = ProjectIO.fromJson(java.nio.file.Files.readString(p));
                P.copyFrom(n);
                selCube = null;
                selBone = null;
                animIdx = 0;
                animTime = 0;
                tvZoom = 0;
                needRebuild = true;
                toast("Wczytano: " + p.getFileName());
            } catch (Exception e) {
                toast("Błąd odczytu: " + e.getMessage());
            }
        });
    }

    void newProject() {
        pushUndo();
        P.copyFrom(Project.starter());
        selCube = null;
        selBone = null;
        animIdx = 0;
        animTime = 0;
        tvZoom = 0;
        needRebuild = true;
    }

    void exportPack() {
        exportAndEnable(true);
    }

    void exportAndEnable(boolean ignored) {
        try {
            ProjectIO.saveModel(P);
            ItemStore.save();
            List<String> ids = ProjectIO.exportAll(ItemStore.defs);
            enablePack();
            toast("Paczka BB_models: " + ids.size() + " modeli " + ids + "\nFolder: " + ProjectIO.packDir()
                    + "\nZa chwilę naciśnij: Diagnoza paczki", 12000);
        } catch (Exception e) {
            toast("Błąd eksportu: " + e, 10000);
        }
    }

    /** Sprawdza po kolei: pliki paczki, widoczność w grze, włączenie i czy gra faktycznie widzi modele. */
    void diagnose() {
        List<String> out = new ArrayList<>();
        try {
            java.nio.file.Path root = ProjectIO.packDir();
            out.add((java.nio.file.Files.exists(root.resolve("pack.mcmeta")) ? "OK  " : "BRAK ") + "plik pack.mcmeta w folderze paczki");
            net.minecraft.resource.ResourcePackManager m = client.getResourcePackManager();
            m.scanPacks();
            boolean listed = m.getIds().contains("file/BB_models");
            boolean on = m.getEnabledIds().contains("file/BB_models");
            out.add((listed ? "OK  " : "BRAK ") + "gra widzi paczkę BB_models");
            out.add((on ? "OK  " : "NIE ") + "paczka jest włączona");
            List<String> ids = ProjectIO.exportedIds();
            if (ids.isEmpty()) out.add("BRAK modeli w paczce - zapisz model i zrób Eksport");
            for (String id : ids) {
                boolean j = client.getResourceManager().getResource(net.minecraft.util.Identifier.of("bb", "models/item/" + id + ".json")).isPresent();
                boolean t = client.getResourceManager().getResource(net.minecraft.util.Identifier.of("bb", "textures/item/" + id + ".png")).isPresent();
                boolean i = client.getResourceManager().getResource(net.minecraft.util.Identifier.of("bb", "items/" + id + ".json")).isPresent();
                out.add((j && t && i ? "OK  " : "NIE ") + "bb:" + id + (j && t && i ? " załadowany" : " nie załadowany (włącz paczkę / Eksport)"));
            }
        } catch (Throwable t) {
            out.add("Błąd diagnozy: " + t);
        }
        toast(String.join("\n", out), 20000);
    }

    void enablePack() {
        try {
            net.minecraft.resource.ResourcePackManager m = client.getResourcePackManager();
            m.scanPacks();
            if (m.getEnabledIds().contains("file/BB_models")) {
                client.reloadResources();
            } else {
                m.enable("file/BB_models");
                client.options.refreshResourcePacks(m);
            }
        } catch (Throwable t) {
            toast("Włącz paczkę BB_models ręcznie: Opcje > Paczki zasobów");
        }
    }

    void copy(String s) {
        client.keyboard.setClipboard(s);
        toast("Skopiowano do schowka:\n" + (s.length() > 90 ? s.substring(0, 90) + "..." : s));
    }

    String giveModelCmd() {
        return "/give @s minecraft:stick[item_model=\"bb:" + ProjectIO.safe(P.name) + "\"]";
    }

    String groundModelCmd() {
        return "/summon item_display ~ ~1 ~ {item:{id:\"minecraft:stick\",count:1,components:{\"minecraft:item_model\":\"bb:"
                + ProjectIO.safe(P.name) + "\"}},item_display:\"fixed\"}";
    }

    void openList(String title, String ext, Consumer<Path> pick) {
        ovTitle = title;
        ovList = ProjectIO.list(ext);
        ovPick = pick;
        ovScroll = 0;
    }

    // ===================== tryby / kamera =====================
    void setMode(Mode m) {
        if (mode == Mode.DISPLAY && m != Mode.DISPLAY) resetCam();
        mode = m;
        playing = false;
        if (m == Mode.ANIMATE && P.anims.isEmpty()) newAnim();
        if (m == Mode.DISPLAY) applyScene();
        tvZoom = 0;
        needRebuild = true;
    }

    void resetCam() {
        yaw = 215;
        pitch = 25;
        zoom = 5;
        cam = new double[]{8, 8, 8};
    }

    void applyScene() {
        Scene s = scene(Project.SLOTS[dispSlot]);
        yaw = s.yaw;
        pitch = s.pitch;
        zoom = s.zoom;
        cam = s.center.clone();
    }

    // ===================== sceny display =====================
    static final class RefBox {
        final double[] lo, hi;
        final int col;
        RefBox(double[] lo, double[] hi, int col) { this.lo = lo; this.hi = hi; this.col = col; }
    }

    static final class Scene {
        List<RefBox> boxes = new ArrayList<>();
        M anchor = M.id();
        double yaw = 215, pitch = 20, zoom = 5;
        double[] center = {0, 16, 0};
    }

    static final int SKIN = 0xFFC9A27E, SHIRT = 0xFF2EA5B0, PANTS = 0xFF3D3D99;

    static List<RefBox> player() {
        List<RefBox> l = new ArrayList<>();
        l.add(new RefBox(new double[]{-4, 24, -4}, new double[]{4, 32, 4}, SKIN));
        l.add(new RefBox(new double[]{-4, 12, -2}, new double[]{4, 24, 2}, SHIRT));
        l.add(new RefBox(new double[]{-8, 12, -2}, new double[]{-4, 24, 2}, SKIN));
        l.add(new RefBox(new double[]{4, 12, -2}, new double[]{8, 24, 2}, SKIN));
        l.add(new RefBox(new double[]{-4, 0, -2}, new double[]{0, 12, 2}, PANTS));
        l.add(new RefBox(new double[]{0, 0, -2}, new double[]{4, 12, 2}, PANTS));
        return l;
    }

    static Scene scene(String slot) {
        Scene s = new Scene();
        switch (slot) {
            case "thirdperson_righthand":
                s.boxes = player();
                s.anchor = M.t(-6, 10, 3);
                s.yaw = 215; s.pitch = 15; s.zoom = 6; s.center = new double[]{0, 16, 0};
                break;
            case "thirdperson_lefthand":
                s.boxes = player();
                s.anchor = M.t(6, 10, 3);
                s.yaw = 145; s.pitch = 15; s.zoom = 6; s.center = new double[]{0, 16, 0};
                break;
            case "firstperson_righthand":
                s.boxes.add(new RefBox(new double[]{-10, -6, -2}, new double[]{-6, -2, 14}, SKIN));
                s.anchor = M.t(-8, -1, 14);
                s.yaw = 160; s.pitch = 20; s.zoom = 7; s.center = new double[]{-8, -2, 6};
                break;
            case "firstperson_lefthand":
                s.boxes.add(new RefBox(new double[]{6, -6, -2}, new double[]{10, -2, 14}, SKIN));
                s.anchor = M.t(8, -1, 14);
                s.yaw = 200; s.pitch = 20; s.zoom = 7; s.center = new double[]{8, -2, 6};
                break;
            case "head":
                s.boxes = player();
                s.anchor = M.t(0, 32, 0);
                s.yaw = 215; s.pitch = 15; s.zoom = 6; s.center = new double[]{0, 28, 0};
                break;
            case "ground":
                s.boxes.add(new RefBox(new double[]{-16, -3, -16}, new double[]{16, 0, 16}, 0xFF5B8C3A));
                s.anchor = M.t(0, 4, 0);
                s.yaw = 215; s.pitch = 25; s.zoom = 8; s.center = new double[]{0, 3, 0};
                break;
            case "fixed":
                s.boxes.add(new RefBox(new double[]{-9, -9, -1}, new double[]{9, 9, 0.4}, 0xFF8B5A2B));
                s.boxes.add(new RefBox(new double[]{-7.5, -7.5, 0.4}, new double[]{7.5, 7.5, 0.6}, 0xFFD9C9A0));
                s.anchor = M.t(0, 0, 1.5);
                s.yaw = 335; s.pitch = 12; s.zoom = 8; s.center = new double[]{0, 0, 0};
                break;
            default:
                break;
        }
        return s;
    }

    // ===================== widgety =====================
    abstract class W {
        int x, y, w, h;
        void draw(DrawContext c, int mx, int my) {}
        boolean click(int mx, int my, int b) { return false; }
        void drag(int mx, int my) {}
        void release() {}
        boolean scroll(int mx, int my, double v) { return false; }
        boolean key(int k, int sc, int mod) { return false; }
        boolean chr(char ch) { return false; }
        void blur() {}
        String editText() { return null; }
        boolean in(int mx, int my) { return mx >= x && my >= y && mx < x + w && my < y + h; }
    }

    <T extends W> T add(T w) {
        ws.add(w);
        return w;
    }

    class Lbl extends W {
        final Supplier<String> s;
        final int col;
        Lbl(int x, int y, Supplier<String> s, int col) { this.x = x; this.y = y; this.s = s; this.col = col; }
        @Override void draw(DrawContext c, int mx, int my) {
            c.drawText(textRenderer, s.get(), x, y, col, false);
        }
    }

    class Btn extends W {
        final Supplier<String> lab;
        final Runnable act;
        final BooleanSupplier on;
        int style = 0, tcol = 0xFFFFFFFF;

        Btn(int x, int y, int w, int h, Supplier<String> lab, Runnable act, BooleanSupplier on) {
            this.x = x; this.y = y; this.w = w; this.h = h; this.lab = lab; this.act = act; this.on = on;
        }
        /** 0 zwykły, 1 zakładka, 2 akcent, 3 niebezpieczny */
        Btn style(int s) { style = s; return this; }
        Btn color(int c) { tcol = c; return this; }

        @Override void draw(DrawContext c, int mx, int my) {
            boolean hov = in(mx, my), sel = on != null && on.getAsBoolean();
            int col;
            if (style == 1) {
                col = sel ? Ui.CARD2 : hov ? Ui.CARD : 0;
            } else {
                int base = style == 2 ? Ui.ACC : style == 3 ? 0xFFB4424A : Ui.CARD2;
                col = sel ? (style == 0 ? Ui.ACC : Ui.mix(base, 0xFFFFFFFF, 0.25)) : hov ? Ui.mix(base, 0xFFFFFFFF, 0.14) : base;
            }
            if (col != 0) {
                Ui.rrect(c, x, y + 1, w, h, 3, 0x44000000);
                Ui.rrect(c, x, y, w, h, 3, col);
            }
            if (style == 1 && sel) c.fill(x + 4, y + h - 2, x + w - 4, y + h, Ui.ACC2);
            String t = textRenderer.trimToWidth(lab.get(), w - 4);
            c.drawText(textRenderer, t, x + (w - textRenderer.getWidth(t)) / 2, y + (h - 8) / 2,
                    (style == 1 && !sel) ? Ui.SUB : tcol, false);
        }
        @Override boolean click(int mx, int my, int b) {
            if (b == 0) act.run();
            return true;
        }
    }

    class Num extends W {
        final DoubleSupplier get;
        final DoubleConsumer set;
        final double step;
        final int axc;
        boolean isInt, editing, pressed, dragging, pushed;
        double min = -1e9, max = 1e9, startV;
        String buf = "";
        int downX;

        Num(int x, int y, int w, int h, DoubleSupplier g, DoubleConsumer s, double step, int axc) {
            this.x = x; this.y = y; this.w = w; this.h = h; this.get = g; this.set = s; this.step = step; this.axc = axc;
        }
        Num ints() { isInt = true; return this; }
        Num range(double a, double b) { min = a; max = b; return this; }

        @Override String editText() { return editing ? buf + "_" : null; }

        void apply(double v) {
            v = clampD(v, min, max);
            if (isInt) v = Math.round(v);
            set.accept(v);
        }

        @Override void draw(DrawContext c, int mx, int my) {
            boolean hov = in(mx, my);
            Ui.field(c, x, y, w, h, editing, hov, axc);
            String s = editing ? buf + "_" : (isInt ? Long.toString(Math.round(get.getAsDouble())) : fmt(get.getAsDouble()));
            c.drawText(textRenderer, textRenderer.trimToWidth(s, w - 4), x + 3, y + (h - 8) / 2, 0xFFFFFFFF, false);
        }
        @Override boolean click(int mx, int my, int b) {
            if (editing) return true;
            if (b == 0) {
                pressed = true;
                dragging = false;
                pushed = false;
                downX = mx;
                startV = get.getAsDouble();
            } else {
                startEdit();
            }
            return true;
        }
        void startEdit() {
            editing = true;
            buf = isInt ? Long.toString(Math.round(get.getAsDouble())) : fmt(get.getAsDouble());
            focus = this;
        }
        @Override void drag(int mx, int my) {
            if (!pressed || editing) return;
            if (Math.abs(mx - downX) > 2) dragging = true;
            if (dragging) {
                if (!pushed) {
                    pushUndo();
                    pushed = true;
                }
                double st = isInt ? Math.max(1, step) : step;
                double v = startV + (mx - downX) * st * 0.25 * (hasShiftDown() ? 0.1 : 1);
                v = Math.round(v / st) * st;
                v = Math.round(v * 1000) / 1000.0;
                apply(v);
            }
        }
        @Override void release() {
            if (pressed && !dragging && !editing) startEdit();
            pressed = false;
        }
        @Override boolean scroll(int mx, int my, double v) {
            if (!in(mx, my)) return false;
            pushUndo();
            double st = isInt ? Math.max(1, step) : step;
            apply(Math.round((get.getAsDouble() + Math.signum(v) * st) * 1000) / 1000.0);
            return true;
        }
        @Override boolean key(int k, int sc, int mod) {
            if (!editing) return false;
            if (k == GLFW.GLFW_KEY_ENTER || k == GLFW.GLFW_KEY_KP_ENTER) {
                blur();
                focus = null;
            } else if (k == GLFW.GLFW_KEY_ESCAPE) {
                editing = false;
                focus = null;
            } else if (k == GLFW.GLFW_KEY_BACKSPACE && !buf.isEmpty()) {
                buf = buf.substring(0, buf.length() - 1);
            }
            return true;
        }
        @Override boolean chr(char ch) {
            if (!editing) return false;
            if ((ch >= '0' && ch <= '9') || ch == '-' || ch == '.' || ch == ',') {
                if (buf.length() < 12) buf += ch;
            }
            return true;
        }
        @Override void blur() {
            if (!editing) return;
            editing = false;
            try {
                double v = Double.parseDouble(buf.replace(',', '.'));
                pushUndo();
                apply(v);
            } catch (Exception ignored) {
            }
        }
    }

    class Str extends W {
        final Supplier<String> get;
        final Consumer<String> set;
        boolean editing;
        String buf = "";

        @Override String editText() { return editing ? buf + "_" : null; }

        Str(int x, int y, int w, int h, Supplier<String> g, Consumer<String> s) {
            this.x = x; this.y = y; this.w = w; this.h = h; this.get = g; this.set = s;
        }
        @Override void draw(DrawContext c, int mx, int my) {
            boolean hov = in(mx, my);
            Ui.field(c, x, y, w, h, editing, hov, 0);
            String s = editing ? buf + "_" : get.get();
            c.drawText(textRenderer, textRenderer.trimToWidth(s, w - 4), x + 3, y + (h - 8) / 2, 0xFFFFFFFF, false);
        }
        @Override boolean click(int mx, int my, int b) {
            if (!editing) {
                editing = true;
                buf = get.get();
                focus = this;
            }
            return true;
        }
        @Override boolean key(int k, int sc, int mod) {
            if (!editing) return false;
            if (k == GLFW.GLFW_KEY_ENTER || k == GLFW.GLFW_KEY_KP_ENTER) {
                blur();
                focus = null;
            } else if (k == GLFW.GLFW_KEY_ESCAPE) {
                editing = false;
                focus = null;
            } else if (k == GLFW.GLFW_KEY_BACKSPACE && !buf.isEmpty()) {
                buf = buf.substring(0, buf.length() - 1);
            }
            return true;
        }
        @Override boolean chr(char ch) {
            if (!editing) return false;
            if (ch >= 32 && ch != 127 && buf.length() < 200) buf += ch;
            return true;
        }
        @Override void blur() {
            if (!editing) return;
            editing = false;
            if (!buf.equals(get.get())) {
                pushUndo();
                set.accept(buf);
                needRebuild = true;
            }
        }
    }

    class Palette extends W {
        Palette(int x, int y, int w) { this.x = x; this.y = y; this.w = w; this.h = (w / 16) * 2; }
        @Override void draw(DrawContext c, int mx, int my) {
            int cs = w / 16;
            for (int i = 0; i < 32; i++) {
                int cx = x + (i % 16) * cs, cy = y + (i / 16) * cs;
                c.fill(cx, cy, cx + cs, cy + cs, PAL[i]);
                if ((PAL[i] & 0xFFFFFF) == (color & 0xFFFFFF)) {
                    c.fill(cx, cy, cx + cs, cy + 1, 0xFFFFFFFF);
                    c.fill(cx, cy + cs - 1, cx + cs, cy + cs, 0xFFFFFFFF);
                    c.fill(cx, cy, cx + 1, cy + cs, 0xFFFFFFFF);
                    c.fill(cx + cs - 1, cy, cx + cs, cy + cs, 0xFFFFFFFF);
                }
            }
        }
        @Override boolean click(int mx, int my, int b) {
            int cs = w / 16;
            int i = (mx - x) / cs + ((my - y) / cs) * 16;
            if (i >= 0 && i < 32) color = PAL[i];
            return true;
        }
    }

    class Swatch extends W {
        Swatch(int x, int y, int w, int h) { this.x = x; this.y = y; this.w = w; this.h = h; }
        @Override void draw(DrawContext c, int mx, int my) {
            c.fill(x - 1, y - 1, x + w + 1, y + h + 1, 0xFFFFFFFF);
            c.fill(x, y, x + w, y + h, color | 0xFF000000);
        }
    }

    class Outliner extends W {
        int scroll;
        final List<Object> rows = new ArrayList<>();
        final List<Integer> dep = new ArrayList<>();
        Outliner(int x, int y, int w, int h) { this.x = x; this.y = y; this.w = w; this.h = h; }

        void collect(String parent, int d) {
            if (d > 32) return;
            for (Bone b : P.bones) {
                if (Objects.equals(b.parent, parent)) {
                    rows.add(b);
                    dep.add(d);
                    collect(b.name, d + 1);
                }
            }
            for (Cube cu : P.cubes) {
                if (Objects.equals(cu.bone, parent)) {
                    rows.add(cu);
                    dep.add(d);
                }
            }
        }

        @Override void draw(DrawContext c, int mx, int my) {
            rows.clear();
            dep.clear();
            collect(null, 0);
            Ui.rrect(c, x, y, w, h, 4, Ui.FIELD);
            int max = Math.max(0, rows.size() * 11 - h);
            scroll = Math.max(0, Math.min(scroll, max));
            c.enableScissor(x, y, x + w, y + h);
            for (int i = 0; i < rows.size(); i++) {
                int ry = y + i * 11 - scroll;
                if (ry + 11 < y || ry > y + h) continue;
                Object o = rows.get(i);
                int d = dep.get(i) * 8;
                boolean sel = o == selCube || o == selBone;
                if (sel) c.fill(x, ry, x + w, ry + 11, 0xFF34507A);
                else if (in(mx, my) && my >= ry && my < ry + 11) c.fill(x, ry, x + w, ry + 11, 0xFF25252E);
                boolean isB = o instanceof Bone;
                boolean vis = isB ? ((Bone) o).visible : ((Cube) o).visible;
                c.fill(x + 3, ry + 3, x + 8, ry + 8, vis ? 0xFFD0D0D0 : 0xFF444444);
                String nm = (isB ? "+ " : "- ") + (isB ? ((Bone) o).name : ((Cube) o).name);
                c.drawText(textRenderer, textRenderer.trimToWidth(nm, Math.max(10, w - 14 - d)), x + 12 + d, ry + 2,
                        isB ? 0xFFFFD36B : 0xFFDDDDDD, false);
            }
            c.disableScissor();
        }

        @Override boolean click(int mx, int my, int b) {
            int idx = (my - y + scroll) / 11;
            if (idx >= 0 && idx < rows.size()) {
                Object o = rows.get(idx);
                if (mx < x + 10) {
                    pushUndo();
                    if (o instanceof Bone) ((Bone) o).visible = !((Bone) o).visible;
                    else ((Cube) o).visible = !((Cube) o).visible;
                } else if (o instanceof Bone) {
                    selBone = (Bone) o;
                    selCube = null;
                    needRebuild = true;
                } else {
                    selCube = (Cube) o;
                    selBone = null;
                    needRebuild = true;
                }
            }
            return true;
        }

        @Override boolean scroll(int mx, int my, double v) {
            if (!in(mx, my)) return false;
            scroll -= (int) Math.signum(v) * 22;
            return true;
        }
    }

    // ===================== nowe widgety (nowoczesny styl) =====================
    class Stepper extends Num {
        int hold = 0;
        long holdT, repT;
        String suffix = "";

        Stepper(int x, int y, int w, int h, DoubleSupplier g, DoubleConsumer s, double step) {
            super(x, y, w, h, g, s, step, 0);
        }
        Stepper suf(String s) { suffix = s; return this; }

        void stepBy(int dir) {
            double st = isInt ? Math.max(1, step) : step;
            apply(Math.round((get.getAsDouble() + dir * st) * 1000) / 1000.0);
        }

        @Override void draw(DrawContext c, int mx, int my) {
            if (hold != 0) {
                long n = System.currentTimeMillis();
                if (n - holdT > 400 && n - repT > 80) {
                    stepBy(hold);
                    repT = n;
                }
            }
            boolean hov = in(mx, my), hm = hov && mx < x + h, hp = hov && mx >= x + w - h;
            Ui.rrect(c, x, y, w, h, 3, editing ? Ui.ACC : Ui.LINE);
            Ui.rrect(c, x + 1, y + 1, w - 2, h - 2, 2, Ui.FIELD);
            Ui.rrect(c, x + 1, y + 1, h - 2, h - 2, 2, hm ? Ui.ACC : Ui.CARD2);
            Ui.rrect(c, x + w - h + 1, y + 1, h - 2, h - 2, 2, hp ? Ui.ACC : Ui.CARD2);
            c.drawText(textRenderer, "-", x + h / 2 - 2, y + (h - 8) / 2, 0xFFFFFFFF, false);
            c.drawText(textRenderer, "+", x + w - h / 2 - 3, y + (h - 8) / 2, 0xFFFFFFFF, false);
            String v = isInt ? Long.toString(Math.round(get.getAsDouble())) : fmt(get.getAsDouble());
            String t = editing ? buf + "_" : v + suffix;
            c.drawText(textRenderer, t, x + (w - textRenderer.getWidth(t)) / 2, y + (h - 8) / 2, 0xFFFFFFFF, false);
        }
        @Override boolean click(int mx, int my, int b) {
            if (editing) return true;
            if (mx < x + h) {
                stepBy(-1);
                hold = -1;
                holdT = repT = System.currentTimeMillis();
                return true;
            }
            if (mx >= x + w - h) {
                stepBy(1);
                hold = 1;
                holdT = repT = System.currentTimeMillis();
                return true;
            }
            return super.click(mx, my, b);
        }
        @Override void drag(int mx, int my) {
            if (hold != 0) return;
            super.drag(mx, my);
        }
        @Override void release() {
            hold = 0;
            super.release();
        }
    }

    class Toggle extends W {
        final String lab;
        final BooleanSupplier g;
        final Consumer<Boolean> s;
        Toggle(int x, int y, int w, int h, String lab, BooleanSupplier g, Consumer<Boolean> s) {
            this.x = x; this.y = y; this.w = w; this.h = h; this.lab = lab; this.g = g; this.s = s;
        }
        @Override void draw(DrawContext c, int mx, int my) {
            boolean on = g.getAsBoolean();
            c.drawText(textRenderer, lab, x, y + (h - 8) / 2, in(mx, my) ? Ui.TEXT : Ui.SUB, false);
            int tx = x + w - 30, ty = y + (h - 14) / 2;
            Ui.rrect(c, tx, ty, 28, 14, 7, on ? Ui.GOOD : 0xFF3A4054);
            Ui.rrect(c, on ? tx + 15 : tx + 3, ty + 2, 10, 10, 5, 0xFFFFFFFF);
        }
        @Override boolean click(int mx, int my, int b) {
            if (b == 0) s.accept(!g.getAsBoolean());
            return true;
        }
    }

    class Dropdown extends W {
        final Supplier<String> text;
        final Supplier<List<String>> opts;
        final IntConsumer pick;
        Dropdown(int x, int y, int w, int h, Supplier<String> text, Supplier<List<String>> opts, IntConsumer pick) {
            this.x = x; this.y = y; this.w = w; this.h = h; this.text = text; this.opts = opts; this.pick = pick;
        }
        @Override void draw(DrawContext c, int mx, int my) {
            Ui.field(c, x, y, w, h, popL != null && popX == x && popY == y + h - yShift(this), in(mx, my), 0);
            c.drawText(textRenderer, textRenderer.trimToWidth(text.get(), w - 18), x + 5, y + (h - 8) / 2, 0xFFFFFFFF, false);
            c.drawText(textRenderer, "v", x + w - 10, y + (h - 8) / 2, Ui.SUB, false);
        }
        @Override boolean click(int mx, int my, int b) {
            if (b == 0) openPopup(x, y + h - yShift(this), w, opts.get(), pick);
            return true;
        }
    }

    class CardBg extends W {
        CardBg(int x, int y, int w) { this.x = x; this.y = y; this.w = w; }
        @Override void draw(DrawContext c, int mx, int my) { Ui.card(c, x, y, w, h); }
    }

    class Sec extends W {
        final String t;
        Sec(int x, int y, int w, String t) { this.x = x; this.y = y; this.w = w; this.t = t; }
        @Override void draw(DrawContext c, int mx, int my) {
            c.drawText(textRenderer, t, x, y, Ui.ACC2, false);
            c.fill(x, y + 11, x + w, y + 12, Ui.LINE);
        }
    }

    // ===================== widget tekstury (Paint) =====================
    class TexView extends W {
        boolean painting, pan;
        int lx, ly;

        TexView(int x, int y, int w, int h) { this.x = x; this.y = y; this.w = w; this.h = h; }

        double z() {
            if (tvZoom <= 0) tvZoom = Math.max(0.5, Math.min((w - 4.0) / P.tw, (h - 4.0) / P.th));
            return tvZoom;
        }
        double ox() { return x + (w - P.tw * z()) / 2 + tvPx; }
        double oy() { return y + (h - P.th * z()) / 2 + tvPy; }

        @Override void draw(DrawContext c, int mx, int my) {
            double z = z(), ox = ox(), oy = oy();
            c.fill(x, y, x + w, y + h, 0xFF101014);
            c.draw();
            c.enableScissor(x, y, x + w, y + h);
            Matrix4f mat = c.getMatrices().peek().getPositionMatrix();
            Batch b = new Batch(mat);
            b.rect(ox, oy, ox + P.tw * z, oy + P.th * z, 0xFF46464E);
            int x0 = (int) Math.max(0, Math.floor((x - ox) / z)), x1 = (int) Math.min(P.tw, Math.ceil((x + w - ox) / z));
            int y0 = (int) Math.max(0, Math.floor((y - oy) / z)), y1 = (int) Math.min(P.th, Math.ceil((y + h - oy) / z));
            for (int ty = y0; ty < y1; ty++) {
                int tx = x0;
                while (tx < x1) {
                    int col = P.px[ty * P.tw + tx];
                    int k = tx + 1;
                    while (k < x1 && P.px[ty * P.tw + k] == col) k++;
                    if ((col >>> 24) != 0) b.rect(ox + tx * z, oy + ty * z, ox + k * z, oy + (ty + 1) * z, col);
                    tx = k;
                }
            }
            if (z >= 6) {
                for (int tx = x0; tx <= x1; tx++) b.rect(ox + tx * z, Math.max(y, oy), ox + tx * z + 1, Math.min(y + h, oy + P.th * z), 0x22FFFFFF);
                for (int ty = y0; ty <= y1; ty++) b.rect(Math.max(x, ox), oy + ty * z, Math.min(x + w, ox + P.tw * z), oy + ty * z + 1, 0x22FFFFFF);
            }
            outline(b, ox, oy, ox + P.tw * z, oy + P.th * z, 0xFFAAAAAA);
            if (selCube != null) {
                for (int f = 0; f < 6; f++) {
                    double[] uv = selCube.faceUv(f);
                    outline(b, ox + Math.min(uv[0], uv[2]) * z, oy + Math.min(uv[1], uv[3]) * z,
                            ox + Math.max(uv[0], uv[2]) * z, oy + Math.max(uv[1], uv[3]) * z, FACE_COL[f]);
                }
            }
            if (in(mx, my)) {
                int tx = (int) Math.floor((mx - ox) / z), ty = (int) Math.floor((my - oy) / z);
                int s = (brush - 1) / 2;
                b.rect(ox + (tx - s) * z, oy + (ty - s) * z, ox + (tx - s + brush) * z, oy + (ty - s + brush) * z, 0x55FFFFFF);
            }
            b.flush();
            c.draw();
            c.disableScissor();
            c.drawText(textRenderer, P.tw + "x" + P.th, x + 3, y + h - 11, 0xFFAAAAAA, false);
        }

        void outline(Batch b, double x0, double y0, double x1, double y1, int col) {
            b.rect(x0, y0, x1, y0 + 1, col);
            b.rect(x0, y1 - 1, x1, y1, col);
            b.rect(x0, y0, x0 + 1, y1, col);
            b.rect(x1 - 1, y0, x1, y1, col);
        }

        @Override boolean click(int mx, int my, int bt) {
            if (bt == 0) {
                int tx = (int) Math.floor((mx - ox()) / z()), ty = (int) Math.floor((my - oy()) / z());
                if (ptool != 3) pushUndo();
                applyPaint(tx, ty, true);
                lastTx = tx;
                lastTy = ty;
                lastKey = "tex";
                painting = true;
            } else {
                pan = true;
                lx = mx;
                ly = my;
            }
            return true;
        }

        @Override void drag(int mx, int my) {
            if (pan) {
                tvPx += mx - lx;
                tvPy += my - ly;
                lx = mx;
                ly = my;
            } else if (painting) {
                int tx = (int) Math.floor((mx - ox()) / z()), ty = (int) Math.floor((my - oy()) / z());
                if (ptool <= 1) line(lastTx, lastTy, tx, ty);
                else applyPaint(tx, ty, false);
                lastTx = tx;
                lastTy = ty;
            }
        }

        @Override void release() {
            painting = false;
            pan = false;
        }

        @Override boolean scroll(int mx, int my, double v) {
            if (!in(mx, my)) return false;
            double zz = z();
            double tx = (mx - ox()) / zz, ty = (my - oy()) / zz;
            double nz = clampD(zz * Math.pow(1.2, v), 0.5, 64);
            tvZoom = nz;
            tvPx += mx - (ox() + tx * nz);
            tvPy += my - (oy() + ty * nz);
            return true;
        }
    }

    // ===================== widget osi czasu (Animate) =====================
    class Timeline extends W {
        static final int RUL = 14, ROW = 13;
        int dm = 0;
        Key dk;
        List<Key> dl;

        Timeline(int x, int y, int w, int h) { this.x = x; this.y = y; this.w = w; this.h = h; }

        double tx(double t) { return x + 58 + (t - tlOff) * tlPps; }
        double tt(double px) { return (px - x - 58) / tlPps + tlOff; }

        @Override void draw(DrawContext c, int mx, int my) {
            c.fill(x, y, x + w, y + h, 0xFF1B1B21);
            c.fill(x, y, x + w, y + 1, 0xFF3A3A44);
            Anim a = curAnim();
            if (a == null) {
                c.drawText(textRenderer, "Brak animacji", x + 6, y + 6, 0xFFAAAAAA, false);
                return;
            }
            int left = x + 58;
            c.fill(left, y + 1, x + w, y + RUL, 0xFF262630);
            Bone ab = animBone();
            BoneAnim ba = ab == null ? null : a.get(ab.name, false);
            String[] ln = {"Obrót", "Pozycja", "Skala"};
            for (int i = 0; i < 3; i++) {
                int ry = y + RUL + i * ROW;
                c.fill(x, ry, x + w, ry + ROW, i % 2 == 0 ? 0xFF202028 : 0xFF1C1C24);
                c.drawText(textRenderer, ln[i], x + 4, ry + 3, 0xFFAAAAAA, false);
            }
            c.enableScissor(left, y + 1, x + w, y + h);
            int k0 = (int) Math.floor(tlOff * 10), k1 = (int) Math.ceil((tlOff + (w - 58) / tlPps) * 10);
            for (int k = k0; k <= k1; k++) {
                if (k < 0) continue;
                double t = k / 10.0;
                int px = (int) Math.round(tx(t));
                boolean maj = k % 10 == 0;
                if (!maj && tlPps < 50) continue;
                c.fill(px, y + RUL - (maj ? 7 : 3), px + 1, y + RUL, maj ? 0xFF9A9AA8 : 0xFF55555F);
                if (maj) c.drawText(textRenderer, (k / 10) + "s", px + 2, y + 3, 0xFFBBBBBB, false);
            }
            int lx = (int) tx(a.length);
            c.fill(Math.max(left, lx), y + RUL, x + w, y + 3 * ROW + RUL, 0x55000000);
            c.fill(lx, y + 1, lx + 1, y + RUL + 3 * ROW, 0xFFAA3333);
            if (ba != null) {
                for (int ch = 0; ch < 3; ch++) {
                    int ry = y + RUL + ch * ROW;
                    for (Key k : ba.ch(ch)) {
                        int px = (int) tx(k.time);
                        c.fill(px - 2, ry + 3, px + 3, ry + ROW - 3, k.smooth ? 0xFF7FD6FF : 0xFFFFC040);
                    }
                }
            }
            int px = (int) tx(animTime);
            c.fill(px, y + 1, px + 1, y + RUL + 3 * ROW, 0xFFFF4545);
            c.fill(px - 3, y + 1, px + 4, y + 4, 0xFFFF4545);
            c.disableScissor();
            c.drawText(textRenderer, String.format(Locale.ROOT, "%.2fs", animTime), x + 4, y + 4, 0xFFFFFFFF, false);
            String hint = ab == null ? "Zaznacz kość (lista po lewej lub kliknij kostkę)"
                    : "PPM na ścieżce: dodaj/usuń klatkę | LPM: przesuń klatkę | kółko: przewiń | Ctrl+kółko: zoom";
            c.drawText(textRenderer, textRenderer.trimToWidth(hint, w - 8), x + 4, y + RUL + 3 * ROW + 6, 0xFF8A8A99, false);
            c.drawText(textRenderer, "Spacja: odtwarzanie", x + 4, y + RUL + 3 * ROW + 18, 0xFF8A8A99, false);
        }

        @Override boolean click(int mx, int my, int b) {
            Anim a = curAnim();
            if (a == null) return true;
            int ry = my - y;
            if (ry < RUL) {
                if (b == 0) {
                    dm = 1;
                    playing = false;
                    setTime(tt(mx));
                }
                return true;
            }
            int r = (ry - RUL) / ROW;
            if (r < 0 || r > 2) return true;
            Bone ab = animBone();
            if (ab == null) return true;
            BoneAnim ba = a.get(ab.name, false);
            Key hit = null;
            if (ba != null) for (Key k : ba.ch(r)) if (Math.abs(tx(k.time) - mx) <= 4) hit = k;
            if (b == 1) {
                pushUndo();
                if (hit != null) {
                    ba.ch(r).remove(hit);
                } else {
                    BoneAnim nb = a.get(ab.name, true);
                    double t = clampD(Math.round(tt(mx) * 20) / 20.0, 0, a.length);
                    List<Key> l = nb.ch(r);
                    Key k = new Key();
                    k.time = t;
                    k.v = Project.eval(l, t, defV(r));
                    l.add(k);
                    l.sort(Comparator.comparingDouble(q -> q.time));
                }
                return true;
            }
            if (b == 0) {
                playing = false;
                if (hit != null) {
                    dm = 2;
                    dk = hit;
                    dl = ba.ch(r);
                    pushUndo();
                    setTime(hit.time);
                } else {
                    dm = 1;
                    setTime(tt(mx));
                }
            }
            return true;
        }

        @Override void drag(int mx, int my) {
            Anim a = curAnim();
            if (a == null) return;
            if (dm == 1) {
                setTime(tt(mx));
            } else if (dm == 2 && dk != null) {
                dk.time = clampD(Math.round(tt(mx) * 20) / 20.0, 0, a.length);
                setTime(dk.time);
            }
        }

        @Override void release() {
            if (dm == 2 && dl != null) dl.sort(Comparator.comparingDouble(q -> q.time));
            dm = 0;
            dk = null;
            dl = null;
        }

        @Override boolean scroll(int mx, int my, double v) {
            if (!in(mx, my)) return false;
            if (hasControlDown()) tlPps = clampD(tlPps * Math.pow(1.15, v), 20, 600);
            else tlOff = Math.max(0, tlOff - v * 0.3);
            return true;
        }
    }

    // ===================== budowanie panelu =====================
    void rebuild() {
        needRebuild = false;
        ws.clear();
        active = null;
        focus = null;
        topBar();
        leftPanel();
        int x = width - RIGHT + 6, w = RIGHT - 12, y = TOP + 6;
        switch (mode) {
            case EDIT: panelEdit(x, y, w); break;
            case PAINT: panelPaint(x, y, w); break;
            case ANIMATE: panelAnim(x, y, w); break;
            default: panelDisplay(x, y, w); break;
        }
        camTools();
        if (mode == Mode.EDIT || mode == Mode.ANIMATE) viewTools();
        if (mode == Mode.ANIMATE) add(new Timeline(vx0(), vy1(), vx1() - vx0(), botH()));
    }

    void topBar() {
        int x = 4;
        add(new Lbl(x, 6, () -> "Blockbench", 0xFFFFD36B));
        x += 70;
        Mode[] ms = Mode.values();
        String[] mn = {"Edit", "Paint", "Animate", "Display"};
        for (int i = 0; i < 4; i++) {
            final Mode m = ms[i];
            final String lab = mn[i];
            add(new Btn(x, 3, 54, 14, () -> lab, () -> setMode(m), () -> mode == m));
            x += 56;
        }
        x += 10;
        String[] fn = {"Nowy", "Otwórz", "Zapisz", "Eksport", "Diagnoza paczki", "Cofnij", "Ponów", "/give", "/połóż", "Przedmioty"};
        Runnable[] fa = {this::newProject, this::openFile, this::save, this::exportPack, this::diagnose, this::doUndo, this::doRedo,
                () -> copy(giveModelCmd()), () -> copy(groundModelCmd()), () -> client.setScreen(new ItemsScreen())};
        for (int i = 0; i < fn.length; i++) {
            final String lab = fn[i];
            int bw = textRenderer.getWidth(lab) + 12;
            add(new Btn(x, 3, bw, 14, () -> lab, fa[i], null));
            x += bw + 2;
        }
        add(new Btn(width - 76, 3, 52, 14, () -> vkb ? "Klaw: ON" : "Klaw: OFF", () -> vkb = !vkb, () -> vkb));
        add(new Btn(width - 20, 3, 16, 14, () -> "X", this::close, null));
    }

    void leftPanel() {
        int w = LEFT - 8;
        add(new Str(4, TOP + 4, w, 13, () -> P.name, v -> P.name = v.isBlank() ? "model" : v));
        int bw = w / 2 - 1;
        add(new Btn(4, TOP + 20, bw, 13, () -> "+ Kostka", this::addCube, null));
        add(new Btn(4 + bw + 2, TOP + 20, bw, 13, () -> "+ Kość", this::addBone, null));
        add(new Btn(4, TOP + 35, bw, 13, () -> "Kopiuj", this::duplicate, null));
        add(new Btn(4 + bw + 2, TOP + 35, bw, 13, () -> "Usuń", this::deleteSel, null));
        add(new Outliner(4, TOP + 52, w, height - TOP - 52 - 22));
        add(new Btn(4, height - 18, w, 14, () -> "Auto UV (wszystkie)", () -> {
            pushUndo();
            P.autoUv();
        }, null));
    }

    void camTools() {
        int bx = vx0() + 4, by = vy0() + 22;
        add(new Btn(bx, by, 52, 14, () -> "Obrót", () -> camMode = camMode == 1 ? 0 : 1, () -> camMode == 1));
        add(new Btn(bx + 54, by, 52, 14, () -> "Przesuń", () -> camMode = camMode == 2 ? 0 : 2, () -> camMode == 2));
        add(new Btn(bx + 108, by, 20, 14, () -> "+", () -> zoom = clampD(zoom * 1.25, 0.5, 60), null));
        add(new Btn(bx + 130, by, 20, 14, () -> "-", () -> zoom = clampD(zoom / 1.25, 0.5, 60), null));
        int by2 = by + 18;
        String[] vn = {"Przód", "Tył", "Wsch.", "Zach.", "Góra", "3D"};
        final double[][] vv = {{180, 0}, {0, 0}, {270, 0}, {90, 0}, {180, 89}, {215, 25}};
        for (int i = 0; i < vn.length; i++) {
            final int ii = i;
            final String lab = vn[i];
            add(new Btn(bx + i * 38, by2, 36, 14, () -> lab, () -> {
                yaw = vv[ii][0];
                pitch = vv[ii][1];
            }, null));
        }
    }

    void viewTools() {
        int bx = vx0() + 4, by = vy0() + 4;
        String[] tn = {"Przesuń (W)", "Obróć (E)", "Skala (R)"};
        for (int i = 0; i < 3; i++) {
            final int ii = i;
            add(new Btn(bx + i * 70, by, 68, 14, () -> tn[ii], () -> tool = ii, () -> tool == ii));
        }
        add(new Btn(bx + 214, by, 84, 14, () -> "Siatka: " + fmt(snap), () -> {
            double[] s = {1, 0.5, 0.25, 0.1};
            int i = 0;
            for (int k = 0; k < s.length; k++) if (s[k] == snap) i = k;
            snap = s[(i + 1) % s.length];
        }, null));
    }

    int triple(int x, int y, int w, String lab, IntToDoubleFunction g, BiConsumer<Integer, Double> s, double step) {
        add(new Lbl(x, y + 3, () -> lab, 0xFFAAAAAA));
        int lw = 46, bw = (w - lw) / 3;
        for (int i = 0; i < 3; i++) {
            final int ii = i;
            add(new Num(x + lw + i * bw, y, bw - 2, 13, () -> g.applyAsDouble(ii), v -> s.accept(ii, v), step, AXC[i]));
        }
        return y + 16;
    }

    // ----- Edit -----
    void panelEdit(int x, int y, int w) {
        if (selCube != null) {
            final Cube c = selCube;
            add(new Str(x, y, w, 13, () -> c.name, v -> c.name = P.unique(v, c)));
            y += 17;
            y = triple(x, y, w, "Pozycja", i -> c.from[i], (i, v) -> moveCube(c, i, v), 1);
            y = triple(x, y, w, "Rozmiar", i -> c.to[i] - c.from[i], (i, v) -> c.to[i] = c.from[i] + Math.max(0, v), 1);
            y = triple(x, y, w, "Pivot", i -> c.origin[i], (i, v) -> c.origin[i] = v, 1);
            y = triple(x, y, w, "Obrót", i -> c.rot[i], (i, v) -> c.rot[i] = v, 1);
            add(new Lbl(x, y + 3, () -> "Powiększ", 0xFFAAAAAA));
            add(new Num(x + 46, y, w - 46, 13, () -> c.inflate, v -> c.inflate = v, 0.25, 0xFF888888));
            y += 16;
            add(new Btn(x, y, w, 13, () -> "Kość: " + (c.bone == null ? "(brak)" : c.bone), () -> {
                pushUndo();
                c.bone = cycleBone(c.bone, null);
            }, null));
            y += 16;
            add(new Btn(x, y, w, 13, () -> c.visible ? "Widoczna" : "Ukryta", () -> {
                pushUndo();
                c.visible = !c.visible;
            }, () -> c.visible));
            y += 16;
            add(new Btn(x, y, w, 13, () -> c.boxUv ? "UV: box (kliknij: wolne UV)" : "UV: wolne (kliknij: box)", () -> {
                pushUndo();
                toggleBoxUv(c);
                needRebuild = true;
            }, null));
            y += 16;
            if (c.boxUv) {
                add(new Lbl(x, y + 3, () -> "UV offset", 0xFFAAAAAA));
                int bw = (w - 46) / 2;
                add(new Num(x + 46, y, bw - 2, 13, () -> c.uv[0], v -> c.uv[0] = v, 1, AXC[0]).ints());
                add(new Num(x + 46 + bw, y, bw - 2, 13, () -> c.uv[1], v -> c.uv[1] = v, 1, AXC[1]).ints());
                y += 16;
                add(new Btn(x, y, w, 13, () -> "Auto UV tej kostki", () -> {
                    pushUndo();
                    c.uv = intsToD(P.nextFreeUv(c));
                }, null));
            } else {
                String[] fn = {"N", "E", "S", "W", "U", "D"};
                int fw = w / 6;
                for (int f = 0; f < 6; f++) {
                    final int ff = f;
                    add(new Btn(x + f * fw, y, fw - 2, 13, () -> fn[ff], () -> uvFace = ff, () -> uvFace == ff));
                }
                y += 16;
                int bw = w / 2;
                for (int k = 0; k < 4; k++) {
                    final int kk = k;
                    add(new Num(x + (k % 2) * bw, y + (k / 2) * 16, bw - 2, 13, () -> c.fuv[uvFace][kk], v -> c.fuv[uvFace][kk] = v, 1, FACE_COL[k]));
                }
            }
        } else if (selBone != null) {
            final Bone b = selBone;
            add(new Str(x, y, w, 13, () -> b.name, v -> P.renameBone(b, v)));
            y += 17;
            add(new Btn(x, y, w, 13, () -> "Rodzic: " + (b.parent == null ? "(brak)" : b.parent), () -> {
                pushUndo();
                b.parent = cycleBone(b.parent, b);
            }, null));
            y += 16;
            y = triple(x, y, w, "Pivot", i -> b.origin[i], (i, v) -> b.origin[i] = v, 1);
            y = triple(x, y, w, "Obrót", i -> b.rot[i], (i, v) -> b.rot[i] = v, 1);
            add(new Btn(x, y, w, 13, () -> b.visible ? "Widoczna" : "Ukryta", () -> {
                pushUndo();
                b.visible = !b.visible;
            }, () -> b.visible));
        } else {
            add(new Lbl(x, y, () -> "Zaznacz kostkę lub kość", 0xFFAAAAAA));
            add(new Lbl(x, y + 12, () -> "(lista po lewej albo klik w modelu).", 0xFF777788));
            add(new Lbl(x, y + 30, () -> "LPM+przeciągnij: obrót kamery", 0xFF777788));
            add(new Lbl(x, y + 42, () -> "PPM: obrót, ŚPM: przesuwanie", 0xFF777788));
            add(new Lbl(x, y + 54, () -> "Kółko: zoom, Del: usuń", 0xFF777788));
            add(new Lbl(x, y + 66, () -> "Ctrl+Z/Y cofnij/ponów, Ctrl+S zapis", 0xFF777788));
        }
    }

    // ----- Paint -----
    void panelPaint(int x, int y, int w) {
        String[] pn = {"Pędzel", "Gumka", "Wiadro", "Pipeta"};
        int bw = (w - 6) / 4;
        for (int i = 0; i < 4; i++) {
            final int ii = i;
            add(new Btn(x + i * (bw + 2), y, bw, 13, () -> pn[ii], () -> ptool = ii, () -> ptool == ii));
        }
        y += 17;
        add(new Lbl(x, y + 3, () -> "Rozmiar", 0xFFAAAAAA));
        add(new Num(x + 46, y, 50, 13, () -> brush, v -> brush = (int) v, 1, 0xFF888888).ints().range(1, 32));
        add(new Swatch(x + 106, y, w - 106, 13));
        y += 17;
        y = triple(x, y, w, "Kolor RGB",
                i -> (color >> (16 - 8 * i)) & 255,
                (i, v) -> {
                    int sh = 16 - 8 * i;
                    color = 0xFF000000 | (color & ~(255 << sh) & 0xFFFFFF) | (((int) clampD(v, 0, 255)) << sh);
                }, 1);
        add(new Lbl(x, y + 3, () -> "Hex", 0xFFAAAAAA));
        add(new Str(x + 46, y, w - 46, 13, () -> String.format("%06X", color & 0xFFFFFF), v -> {
            try {
                color = 0xFF000000 | (Integer.parseInt(v.replace("#", "").trim(), 16) & 0xFFFFFF);
            } catch (Exception ignored) {
            }
        }));
        y += 17;
        Palette pal = add(new Palette(x, y, w - (w % 16)));
        y += pal.h + 5;
        add(new Lbl(x, y + 3, () -> "Tekstura", 0xFFAAAAAA));
        add(new Num(x + 46, y, (w - 46) / 2 - 2, 13, () -> P.tw, v -> {
            P.resizeTex((int) v, P.th);
            tvZoom = 0;
            tvPx = tvPy = 0;
        }, 1, AXC[0]).ints().range(1, 1024));
        add(new Num(x + 46 + (w - 46) / 2, y, (w - 46) / 2 - 2, 13, () -> P.th, v -> {
            P.resizeTex(P.tw, (int) v);
            tvZoom = 0;
            tvPx = tvPy = 0;
        }, 1, AXC[1]).ints().range(1, 1024));
        y += 17;
        int b3 = (w - 4) / 3;
        add(new Btn(x, y, b3, 13, () -> "Wyczyść", () -> {
            pushUndo();
            Arrays.fill(P.px, Project.EMPTY);
        }, null));
        add(new Btn(x + b3 + 2, y, b3, 13, () -> "Wczytaj PNG", () -> openList("Wczytaj teksturę (.png)", ".png", p -> {
            try {
                pushUndo();
                ProjectIO.loadPng(P, p);
                tvZoom = 0;
                needRebuild = true;
            } catch (Exception e) {
                toast("Błąd PNG: " + e.getMessage());
            }
        }), null));
        add(new Btn(x + 2 * (b3 + 2), y, b3, 13, () -> "Zapisz PNG", () -> {
            try {
                toast("Zapisano: " + ProjectIO.savePng(P).getFileName());
            } catch (Exception e) {
                toast("Błąd: " + e.getMessage());
            }
        }, null));
        y += 17;
        add(new TexView(x, y, w, Math.max(40, height - y - 6)));
    }

    // ----- Animate -----
    void panelAnim(int x, int y, int w) {
        add(new Btn(x, y, 18, 13, () -> "<", () -> {
            if (!P.anims.isEmpty()) {
                animIdx = (animIdx + P.anims.size() - 1) % P.anims.size();
                animTime = 0;
                needRebuild = true;
            }
        }, null));
        add(new Str(x + 20, y, w - 40, 13, () -> {
            Anim a = curAnim();
            return a == null ? "" : a.name;
        }, v -> {
            Anim a = curAnim();
            if (a != null) a.name = v;
        }));
        add(new Btn(x + w - 18, y, 18, 13, () -> ">", () -> {
            if (!P.anims.isEmpty()) {
                animIdx = (animIdx + 1) % P.anims.size();
                animTime = 0;
                needRebuild = true;
            }
        }, null));
        y += 17;
        int hw = w / 2 - 1;
        add(new Btn(x, y, hw, 13, () -> "Nowa animacja", () -> {
            pushUndo();
            newAnim();
            needRebuild = true;
        }, null));
        add(new Btn(x + hw + 2, y, hw, 13, () -> "Usuń animację", () -> {
            Anim a = curAnim();
            if (a != null) {
                pushUndo();
                P.anims.remove(a);
                animIdx = 0;
                animTime = 0;
                if (P.anims.isEmpty()) newAnim();
                needRebuild = true;
            }
        }, null));
        y += 17;
        add(new Lbl(x, y + 3, () -> "Długość s", 0xFFAAAAAA));
        add(new Num(x + 46, y, w - 46, 13, () -> {
            Anim a = curAnim();
            return a == null ? 1 : a.length;
        }, v -> {
            Anim a = curAnim();
            if (a != null) a.length = Math.max(0.05, v);
        }, 0.1, 0xFF888888));
        y += 17;
        add(new Btn(x, y, hw, 13, () -> {
            Anim a = curAnim();
            return a != null && a.loop ? "Pętla: tak" : "Pętla: nie";
        }, () -> {
            Anim a = curAnim();
            if (a != null) {
                pushUndo();
                a.loop = !a.loop;
            }
        }, null));
        add(new Btn(x + hw + 2, y, hw, 13, () -> playing ? "Stop" : "Odtwórz", () -> playing = !playing, () -> playing));
        y += 17;
        add(new Btn(x, y, hw, 13, () -> "+ Klatka (wszystko)", this::keyAll, null));
        add(new Btn(x + hw + 2, y, hw, 13, () -> "- Usuń klatkę", this::delKey, null));
        y += 17;
        add(new Btn(x, y, w, 13, () -> "Płynna/liniowa klatka (przełącz)", this::smoothKey, null));
        y += 19;
        add(new Lbl(x, y, () -> {
            Bone b = animBone();
            return "Kość: " + (b == null ? "(zaznacz kość)" : b.name);
        }, 0xFFFFD36B));
        y += 13;
        y = triple(x, y, w, "Obrót", i -> aget(0, i), (i, v) -> aset(0, i, v), 1);
        y = triple(x, y, w, "Pozycja", i -> aget(1, i), (i, v) -> aset(1, i, v), 1);
        triple(x, y, w, "Skala", i -> aget(2, i), (i, v) -> aset(2, i, v), 0.1);
    }

    double aget(int ch, int ax) {
        Bone b = animBone();
        Anim a = curAnim();
        if (b == null || a == null) return ch == 2 ? 1 : 0;
        BoneAnim ba = a.get(b.name, false);
        if (ba == null) return ch == 2 ? 1 : 0;
        return Project.eval(ba.ch(ch), animTime, defV(ch))[ax];
    }

    void aset(int ch, int ax, double v) {
        Bone b = animBone();
        Anim a = curAnim();
        if (b == null || a == null) return;
        BoneAnim ba = a.get(b.name, true);
        Project.setKey(ba.ch(ch), Math.round(animTime * 100) / 100.0, ax, v, defV(ch));
    }

    // ----- Display -----
    Disp d() {
        return P.disp.get(Project.SLOTS[dispSlot]);
    }

    void panelDisplay(int x, int y, int w) {
        int bw = (w - 4) / 2;
        for (int i = 0; i < 8; i++) {
            final int ii = i;
            add(new Btn(x + (i % 2) * (bw + 4), y + (i / 2) * 16, bw, 14, () -> Project.SLOT_PL[ii], () -> {
                dispSlot = ii;
                applyScene();
            }, () -> dispSlot == ii));
        }
        y += 4 * 16 + 6;
        y = triple(x, y, w, "Obrót", i -> d().rot[i], (i, v) -> d().rot[i] = v, 1);
        y = triple(x, y, w, "Pozycja", i -> d().tr[i], (i, v) -> d().tr[i] = clampD(v, -80, 80), 0.5);
        y = triple(x, y, w, "Skala", i -> d().sc[i], (i, v) -> d().sc[i] = clampD(v, -4, 4), 0.05);
        int hw = w / 2 - 1;
        add(new Btn(x, y, hw, 13, () -> "Reset slotu", () -> {
            pushUndo();
            P.disp.put(Project.SLOTS[dispSlot], Disp.def(Project.SLOTS[dispSlot]));
        }, null));
        add(new Btn(x + hw + 2, y, hw, 13, () -> "Reset kamery", this::applyScene, null));
        y += 17;
        add(new Btn(x, y, w, 13, () -> "Kopiuj do lustrzanego slotu", () -> {
            int i = dispSlot;
            int j = i < 4 ? (i ^ 1) : -1;
            if (j < 0) {
                toast("Ten slot nie ma lustrzanego odpowiednika");
                return;
            }
            pushUndo();
            P.disp.put(Project.SLOTS[j], d().copy());
            toast("Skopiowano do: " + Project.SLOT_PL[j]);
        }, null));
        y += 21;
        add(new Lbl(x, y, () -> "Slot: " + Project.SLOT_PL[dispSlot], 0xFFFFD36B));
        add(new Lbl(x, y + 12, () -> "Przeciągnij LPM/PPM: obrót kamery", 0xFF777788));
        add(new Lbl(x, y + 24, () -> "(slot GUI ma stałą kamerę)", 0xFF777788));
    }

    // ===================== batch rysowania (Tessellator) =====================
    static final class Batch {
        final Matrix4f m;
        BufferBuilder b;
        int n;

        Batch(Matrix4f m) { this.m = m; }

        void v(double x, double y, int col) {
            if (b == null) b = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_COLOR);
            b.vertex(m, (float) x, (float) y, 0f).color(col);
            n++;
        }

        void quad(double x1, double y1, double x2, double y2, double x3, double y3, double x4, double y4, int col) {
            v(x1, y1, col);
            v(x2, y2, col);
            v(x3, y3, col);
            v(x4, y4, col);
        }

        void rect(double x0, double y0, double x1, double y1, int col) {
            quad(x0, y0, x1, y0, x1, y1, x0, y1, col);
        }

        void line(double x1, double y1, double x2, double y2, double wd, int col) {
            double dx = x2 - x1, dy = y2 - y1, len = Math.hypot(dx, dy);
            if (len < 1e-6) return;
            double nx = -dy / len * wd / 2, ny = dx / len * wd / 2;
            quad(x1 + nx, y1 + ny, x2 + nx, y2 + ny, x2 - nx, y2 - ny, x1 - nx, y1 - ny, col);
        }

        void flush() {
            if (n == 0 || b == null) return;
            RenderSystem.setShader(ShaderProgramKeys.POSITION_COLOR);
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableCull();
            RenderSystem.disableDepthTest();
            BufferRenderer.drawWithGlobalProgram(b.end());
            RenderSystem.enableDepthTest();
            b = null;
            n = 0;
        }
    }

    static final class Fd {
        Cube cube;
        int face, solid;
        double depth, shade;
        double[] uv;
        final double[] sx = new double[4], sy = new double[4];
    }

    static final class Hit {
        Fd f;
        double a, b;
        int tx, ty;
    }

    // ===================== render =====================
    @Override
    public void render(DrawContext c, int mx, int my, float delta) {
        if (needRebuild) rebuild();
        long now = System.nanoTime();
        double dt = Math.min(0.1, (now - lastNs) / 1e9);
        lastNs = now;
        if (mode == Mode.ANIMATE && playing) {
            Anim a = curAnim();
            if (a != null) {
                animTime += dt;
                if (animTime > a.length) {
                    if (a.loop) animTime = animTime % Math.max(a.length, 0.01);
                    else {
                        animTime = a.length;
                        playing = false;
                    }
                }
            }
        }
        c.fill(0, 0, width, height, Ui.BG);
        drawViewport(c, mx, my);
        Ui.header(c, width, TOP);
        c.fill(0, TOP, LEFT, height, Ui.PANEL);
        c.fill(LEFT - 1, TOP, LEFT, height, Ui.LINE);
        c.fill(width - RIGHT, TOP, width, height, Ui.PANEL);
        c.fill(width - RIGHT, TOP, width - RIGHT + 1, height, Ui.LINE);
        for (W w : ws) w.draw(c, mx, my);

        drawToast(c);
        if (ovList != null) drawOverlay(c, mx, my);
        drawLayers(c, mx, my);
    }

    void drawToast(DrawContext c) {
        if (System.currentTimeMillis() < toastUntil && !toast.isEmpty()) {
            String[] lines = toast.split("\n");
            int bw = 0;
            for (String l : lines) bw = Math.max(bw, textRenderer.getWidth(l));
            int bx = vx0() + 8, by = vy1() - 8 - lines.length * 11 - 6;
            c.fill(bx - 4, by - 3, bx + bw + 4, by + lines.length * 11 + 3, 0xDD000000);
            for (int i = 0; i < lines.length; i++) c.drawText(textRenderer, lines[i], bx, by + i * 11, 0xFFFFFFFF, false);
        }
    }

    void drawOverlay(DrawContext c, int mx, int my) {
        c.fill(0, 0, width, height, 0xAA000000);
        int bw = 280, bx = (width - bw) / 2, by = 50;
        int rows = Math.min(16, Math.max(1, ovList.size()));
        int bh = 30 + rows * 13 + 6;
        c.fill(bx - 1, by - 1, bx + bw + 1, by + bh + 1, 0xFF555566);
        c.fill(bx, by, bx + bw, by + bh, 0xFF1B1B22);
        c.drawText(textRenderer, ovTitle, bx + 6, by + 5, 0xFFFFD36B, false);
        c.drawText(textRenderer, "Folder: .minecraft/blockbench   (Esc: zamknij)", bx + 6, by + 16, 0xFF777788, false);
        if (ovList.isEmpty()) {
            c.drawText(textRenderer, "Brak plików w tym folderze.", bx + 6, by + 32, 0xFFAAAAAA, false);
        }
        for (int r = 0; r < rows; r++) {
            int idx = ovScroll + r;
            if (idx >= ovList.size()) break;
            int ry = by + 30 + r * 13;
            boolean hov = mx >= bx && mx < bx + bw && my >= ry && my < ry + 13;
            if (hov) c.fill(bx + 2, ry, bx + bw - 2, ry + 13, 0xFF34507A);
            c.drawText(textRenderer, ovList.get(idx).getFileName().toString(), bx + 8, ry + 3, 0xFFFFFFFF, false);
        }
    }

    boolean overlayClick(int mx, int my) {
        int bw = 280, bx = (width - bw) / 2, by = 50;
        int rows = Math.min(16, Math.max(1, ovList.size()));
        for (int r = 0; r < rows; r++) {
            int idx = ovScroll + r;
            if (idx >= ovList.size()) break;
            int ry = by + 30 + r * 13;
            if (mx >= bx && mx < bx + bw && my >= ry && my < ry + 13) {
                Path p = ovList.get(idx);
                Consumer<Path> pick = ovPick;
                ovList = null;
                ovPick = null;
                pick.accept(p);
                return true;
            }
        }
        ovList = null;
        ovPick = null;
        return true;
    }

    // ===================== lista wyboru (dropdown) i klawiatura ekranowa =====================
    List<String> popL;
    IntConsumer popPick;
    int popX, popY, popW, popScroll, popDrawX, popDrawY;
    static boolean vkb = System.getenv("POJAV_RENDERER") != null || System.getenv("POJAV_ENV") != null
            || System.getenv("ANDROID_ROOT") != null || System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("android");
    int vkbPage = 0;
    boolean vkbShift = false;

    static final class VKey {
        int x, y, w, h, type;
        String label = "";
        char ch;
    }

    int yShift(W w) { return 0; }

    void openPopup(int x, int y, int w, List<String> labels, IntConsumer pick) {
        popL = new ArrayList<>(labels);
        popPick = pick;
        popX = x;
        popY = y;
        popW = Math.max(w, 90);
        popScroll = 0;
        popDrawX = x;
        popDrawY = y;
    }

    int popRows() { return Math.min(10, popL.size()); }

    int popRowAt(int mx, int my) {
        if (popL == null) return -1;
        int rows = popRows(), h = rows * 16 + 4;
        if (mx < popDrawX || mx >= popDrawX + popW || my < popDrawY || my >= popDrawY + h) return -1;
        int r = (my - popDrawY - 2) / 16;
        int idx = popScroll + r;
        return (r >= 0 && r < rows && idx < popL.size()) ? idx : -1;
    }

    void drawPopup(DrawContext c, int mx, int my) {
        if (popL == null) return;
        int rows = popRows(), h = rows * 16 + 4;
        int px = Math.max(2, Math.min(popX, width - popW - 2)), py = popY;
        if (py + h > height - 2) py = Math.max(2, popY - h - 18);
        popDrawX = px;
        popDrawY = py;
        Ui.rrect(c, px - 1, py + 1, popW + 2, h + 2, 4, 0x77000000);
        Ui.rrect(c, px, py, popW, h, 4, Ui.LINE);
        Ui.rrect(c, px + 1, py + 1, popW - 2, h - 2, 3, Ui.CARD);
        int hover = popRowAt(mx, my);
        for (int r = 0; r < rows; r++) {
            int idx = popScroll + r;
            if (idx >= popL.size()) break;
            int ry = py + 2 + r * 16;
            if (idx == hover) Ui.rrect(c, px + 2, ry, popW - 4, 15, 3, Ui.ACC);
            c.drawText(textRenderer, textRenderer.trimToWidth(popL.get(idx), popW - 12), px + 6, ry + 4, 0xFFFFFFFF, false);
        }
        if (popL.size() > rows) {
            int bh = Math.max(8, (h - 8) * rows / popL.size());
            int by = py + 4 + (h - 8 - bh) * popScroll / Math.max(1, popL.size() - rows);
            c.fill(px + popW - 4, by, px + popW - 2, by + bh, Ui.SUB);
        }
    }

    boolean vkbVisible() { return vkb && focus != null && focus.editText() != null; }

    int vkbH() { return 16 + 5 * 21 + 8; }

    List<VKey> layoutKeys() {
        List<VKey> out = new ArrayList<>();
        int top = height - vkbH() + 20;
        String[][] pages = {
                {"1234567890", "qwertyuiop", "asdfghjkl", "zxcvbnm"},
                {"1234567890", "&-_:;()/@\"", "',.?!#%=+", "*<>[]{}~^|"},
                {"ąćęłńóśźż", "ĄĆĘŁŃÓŚŹŻ", "1234567890", "-_.,"}};
        String[] rows = pages[vkbPage];
        int kw = Math.max(14, Math.min(28, (width - 12) / 11)), kh = 18, gap = 3;
        for (int r = 0; r < 4; r++) {
            String row = rows[r];
            int total = row.length() * (kw + gap) - gap;
            int x0 = (width - total) / 2;
            for (int i = 0; i < row.length(); i++) {
                VKey k = new VKey();
                k.x = x0 + i * (kw + gap);
                k.y = top + r * (kh + 3);
                k.w = kw;
                k.h = kh;
                char ch = row.charAt(i);
                k.ch = (vkbShift && vkbPage == 0) ? Character.toUpperCase(ch) : ch;
                k.label = String.valueOf(k.ch);
                out.add(k);
            }
        }
        int rowW = Math.min(width - 12, 440), x0 = (width - rowW) / 2, y = top + 4 * (kh + 3);
        String[] labs = {"abc", "#&", "ąć", "Aa", null, "<-", "OK"};
        int[] types = {4, 5, 6, 3, 7, 1, 2};
        int fixed = 38, n = 6;
        int spaceW = rowW - n * (fixed + gap);
        int cx = x0;
        for (int i = 0; i < labs.length; i++) {
            VKey k = new VKey();
            k.type = types[i];
            k.label = labs[i] == null ? "spacja" : labs[i];
            k.x = cx;
            k.y = y;
            k.h = kh;
            k.w = labs[i] == null ? Math.max(40, spaceW) : fixed;
            cx += k.w + gap;
            out.add(k);
        }
        return out;
    }

    void drawKeyboard(DrawContext c, int mx, int my) {
        if (!vkbVisible()) return;
        int top = height - vkbH();
        c.fill(0, top, width, height, 0xF2141722);
        c.fill(0, top, width, top + 1, Ui.ACC);
        String txt = focus.editText();
        while (textRenderer.getWidth(txt) > width - 24 && txt.length() > 1) txt = txt.substring(1);
        Ui.rrect(c, 6, top + 3, width - 12, 14, 3, Ui.FIELD);
        c.drawText(textRenderer, txt, 10, top + 6, 0xFFFFFFFF, false);
        for (VKey k : layoutKeys()) {
            boolean hov = mx >= k.x && mx < k.x + k.w && my >= k.y && my < k.y + k.h;
            boolean on = (k.type == 3 && vkbShift) || (k.type == 4 && vkbPage == 0) || (k.type == 5 && vkbPage == 1) || (k.type == 6 && vkbPage == 2);
            int col = k.type == 2 ? Ui.GOOD : on ? Ui.ACC : hov ? 0xFF3A4260 : Ui.CARD2;
            Ui.rrect(c, k.x, k.y, k.w, k.h, 3, col);
            c.drawText(textRenderer, k.label, k.x + (k.w - textRenderer.getWidth(k.label)) / 2, k.y + (k.h - 8) / 2, 0xFFFFFFFF, false);
        }
    }

    void vkbPress(VKey k) {
        W f = focus;
        if (f == null) return;
        switch (k.type) {
            case 0:
                f.chr(k.ch);
                vkbShift = false;
                break;
            case 1:
                f.key(GLFW.GLFW_KEY_BACKSPACE, 0, 0);
                break;
            case 2:
                f.key(GLFW.GLFW_KEY_ENTER, 0, 0);
                break;
            case 3:
                vkbShift = !vkbShift;
                break;
            case 4:
                vkbPage = 0;
                break;
            case 5:
                vkbPage = 1;
                break;
            case 6:
                vkbPage = 2;
                break;
            default:
                f.chr(' ');
                break;
        }
    }

    /** Obsługa kliknięć warstw nad interfejsem (lista wyboru, klawiatura). Zwraca true jeśli klik został zużyty. */
    boolean layerClick(int mx, int my) {
        if (popL != null) {
            int r = popRowAt(mx, my);
            IntConsumer p = popPick;
            popL = null;
            if (r >= 0 && p != null) p.accept(r);
            return true;
        }
        if (vkbVisible()) {
            for (VKey k : layoutKeys()) {
                if (mx >= k.x && mx < k.x + k.w && my >= k.y && my < k.y + k.h) {
                    vkbPress(k);
                    return true;
                }
            }
            if (my >= height - vkbH()) return true;
        }
        return false;
    }

    void drawLayers(DrawContext c, int mx, int my) {
        drawKeyboard(c, mx, my);
        drawPopup(c, mx, my);
    }

    // ===================== viewport 3D =====================
    void seg(Batch b, double x1, double y1, double z1, double x2, double y2, double z2, double wd, int col) {
        double[] p = V.p(x1, y1, z1), q = V.p(x2, y2, z2);
        b.line(vcx + p[0] * vs, vcy - p[1] * vs, vcx + q[0] * vs, vcy - q[1] * vs, wd, col);
    }

    void grid(Batch b) {
        for (int i = -16; i <= 32; i++) {
            boolean maj = i % 16 == 0;
            int col = maj ? 0x66FFFFFF : 0x1CFFFFFF;
            double wd = maj ? 1.4 : 1.0;
            seg(b, i, 0, -16, i, 0, 32, wd, col);
            seg(b, -16, 0, i, 32, 0, i, wd, col);
        }
    }

    void addBox(List<Fd> out, M mv, double[] lo, double[] hi, double inf, Cube cube, int solid) {
        double[] l = {lo[0] - inf, lo[1] - inf, lo[2] - inf}, h = {hi[0] + inf, hi[1] + inf, hi[2] + inf};
        for (int f = 0; f < 6; f++) {
            double[][] p = new double[4][];
            for (int k = 0; k < 4; k++) {
                int[] ch = CORN[f][k];
                p[k] = mv.p(ch[0] == 0 ? l[0] : h[0], ch[1] == 0 ? l[1] : h[1], ch[2] == 0 ? l[2] : h[2]);
            }
            double cz = (p[1][0] - p[0][0]) * (p[3][1] - p[0][1]) - (p[1][1] - p[0][1]) * (p[3][0] - p[0][0]);
            if (cz >= 0) continue;
            Fd d = new Fd();
            d.cube = cube;
            d.face = f;
            d.solid = solid;
            d.shade = SHADE[f];
            d.uv = cube == null ? null : cube.faceUv(f);
            double dep = 0;
            for (int k = 0; k < 4; k++) {
                d.sx[k] = vcx + p[k][0] * vs;
                d.sy[k] = vcy - p[k][1] * vs;
                dep += p[k][2];
            }
            d.depth = dep / 4;
            out.add(d);
        }
    }

    static int cells(double d) {
        return (int) Math.max(1, Math.min(128, Math.round(Math.abs(d))));
    }

    int texCol(int x, int y) {
        int p = P.px[y * P.tw + x];
        return (p >>> 24) == 0 ? EMPTY : p;
    }

    void cell(Batch b, Fd f, double i0, double j0, double i1, double j1, int nx, int ny, int col) {
        double a0 = i0 / nx, a1 = i1 / nx, b0 = j0 / ny, b1 = j1 / ny;
        double ex = f.sx[1] - f.sx[0], ey = f.sy[1] - f.sy[0], fx = f.sx[3] - f.sx[0], fy = f.sy[3] - f.sy[0];
        b.quad(f.sx[0] + a0 * ex + b0 * fx, f.sy[0] + a0 * ey + b0 * fy,
                f.sx[0] + a1 * ex + b0 * fx, f.sy[0] + a1 * ey + b0 * fy,
                f.sx[0] + a1 * ex + b1 * fx, f.sy[0] + a1 * ey + b1 * fy,
                f.sx[0] + a0 * ex + b1 * fx, f.sy[0] + a0 * ey + b1 * fy, col);
    }

    void drawTex(Batch b, Fd f) {
        double[] uv = f.uv;
        double du = uv[2] - uv[0], dv = uv[3] - uv[1];
        int nx = cells(du), ny = cells(dv);
        for (int j = 0; j < ny; j++) {
            int ty = clampI((int) Math.floor(uv[1] + (j + 0.5) * dv / ny), 0, P.th - 1);
            int i = 0;
            while (i < nx) {
                int col = texCol(clampI((int) Math.floor(uv[0] + (i + 0.5) * du / nx), 0, P.tw - 1), ty);
                int k = i + 1;
                while (k < nx && texCol(clampI((int) Math.floor(uv[0] + (k + 0.5) * du / nx), 0, P.tw - 1), ty) == col) k++;
                cell(b, f, i, j, k, j + 1, nx, ny, shade(col, f.shade));
                i = k;
            }
        }
    }

    Hit pick(double mx, double my) {
        for (int i = lastFaces.size() - 1; i >= 0; i--) {
            Fd f = lastFaces.get(i);
            if (f.cube == null) continue;
            double ex = f.sx[1] - f.sx[0], ey = f.sy[1] - f.sy[0], fx = f.sx[3] - f.sx[0], fy = f.sy[3] - f.sy[0];
            double det = ex * fy - ey * fx;
            if (Math.abs(det) < 1e-9) continue;
            double px = mx - f.sx[0], py = my - f.sy[0];
            double a = (px * fy - py * fx) / det, b = (ex * py - ey * px) / det;
            if (a >= 0 && a < 1 && b >= 0 && b < 1) {
                Hit h = new Hit();
                h.f = f;
                h.a = a;
                h.b = b;
                h.tx = (int) Math.floor(f.uv[0] + a * (f.uv[2] - f.uv[0]));
                h.ty = (int) Math.floor(f.uv[1] + b * (f.uv[3] - f.uv[1]));
                return h;
            }
        }
        return null;
    }

    boolean toolAvailable(int t) {
        if (mode == Mode.EDIT) {
            if (selCube != null) return true;
            return selBone != null && t != 2;
        }
        if (mode == Mode.ANIMATE) return animBone() != null;
        return false;
    }

    double[] pivot(Map<String, M> bm) {
        if (mode == Mode.EDIT && selCube != null) {
            M cm = P.cubeMat(selCube, bm);
            double[] ce = selCube.center();
            return cm.p(ce[0], ce[1], ce[2]);
        }
        Bone b = mode == Mode.ANIMATE ? animBone() : selBone;
        if (b != null) {
            M m = bm.get(b.name);
            if (m != null) return m.p(b.origin[0], b.origin[1], b.origin[2]);
        }
        return null;
    }

    void drawViewport(DrawContext c, int mx, int my) {
        int x0 = vx0(), y0 = vy0(), x1 = vx1(), y1 = vy1();
        c.fillGradient(x0, y0, x1, y1, 0xFF1D212C, 0xFF11141B);
        c.draw();
        c.enableScissor(x0, y0, x1, y1);
        vcx = (x0 + x1) / 2.0;
        vcy = (y0 + y1) / 2.0;
        Matrix4f mat = c.getMatrices().peek().getPositionMatrix();
        Anim anim = mode == Mode.ANIMATE ? curAnim() : null;
        Map<String, M> bm = P.boneMats(anim, animTime);
        boolean disp = mode == Mode.DISPLAY;
        String slot = Project.SLOTS[dispSlot];
        boolean gui = disp && slot.equals("gui");
        M model = M.id();
        List<Fd> faces = new ArrayList<>();
        Batch bg = new Batch(mat);
        if (gui) {
            vs = Math.min(x1 - x0, y1 - y0) / 26.0;
            V = M.id();
            double s = 16 * vs;
            bg.rect(vcx - s / 2 - 3, vcy - s / 2 - 3, vcx + s / 2 + 3, vcy + s / 2 + 3, 0xFF373737);
            bg.rect(vcx - s / 2, vcy - s / 2, vcx + s / 2, vcy + s / 2, 0xFF8B8B8B);
        } else {
            vs = zoom;
            V = M.rx(pitch).mul(M.ry(yaw)).mul(M.t(-cam[0], -cam[1], -cam[2]));
            if (!disp) grid(bg);
        }
        if (disp) {
            Scene sc = scene(slot);
            Disp dd = P.disp.get(slot);
            model = sc.anchor.mul(M.t(dd.tr[0], dd.tr[1], dd.tr[2]))
                    .mul(M.eulerXYZ(dd.rot[0], dd.rot[1], dd.rot[2]))
                    .mul(M.s(dd.sc[0], dd.sc[1], dd.sc[2]))
                    .mul(M.t(-8, -8, -8));
            for (RefBox rb : sc.boxes) addBox(faces, V, rb.lo, rb.hi, 0, null, rb.col);
        }
        bg.flush();
        for (Cube cu : P.cubes) {
            if (!P.visible(cu)) continue;
            M cm = model.mul(P.cubeMat(cu, bm));
            addBox(faces, V.mul(cm), cu.lo(), cu.hi(), cu.inflate, cu, 0);
        }
        faces.sort(Comparator.comparingDouble(f -> f.depth));
        Batch b = new Batch(mat);
        for (Fd f : faces) {
            if (f.cube == null) b.quad(f.sx[0], f.sy[0], f.sx[1], f.sy[1], f.sx[2], f.sy[2], f.sx[3], f.sy[3], shade(f.solid, f.shade));
            else drawTex(b, f);
        }
        b.flush();
        lastFaces = faces;

        Batch ov = new Batch(mat);
        // obrys zaznaczonej kostki
        if (!disp && selCube != null && P.visible(selCube)) {
            M mv = V.mul(model.mul(P.cubeMat(selCube, bm)));
            double[] lo = selCube.lo(), hi = selCube.hi();
            double inf = selCube.inflate;
            double[][] pts = new double[8][];
            for (int i = 0; i < 8; i++) {
                double[] q = mv.p((i & 1) == 0 ? lo[0] - inf : hi[0] + inf, (i & 2) == 0 ? lo[1] - inf : hi[1] + inf, (i & 4) == 0 ? lo[2] - inf : hi[2] + inf);
                pts[i] = new double[]{vcx + q[0] * vs, vcy - q[1] * vs};
            }
            int[][] E = {{0, 1}, {2, 3}, {4, 5}, {6, 7}, {0, 2}, {1, 3}, {4, 6}, {5, 7}, {0, 4}, {1, 5}, {2, 6}, {3, 7}};
            for (int[] e : E) ov.line(pts[e[0]][0], pts[e[0]][1], pts[e[1]][0], pts[e[1]][1], 1.5, 0xFFFFC040);
        }
        // podświetlenie pędzla w Paint
        if (mode == Mode.PAINT && inViewport(mx, my) && vdrag == 0) {
            Hit h = pick(mx, my);
            if (h != null) {
                double[] uv = h.f.uv;
                int nx = cells(uv[2] - uv[0]), ny = cells(uv[3] - uv[1]);
                int ci = (int) Math.floor(h.a * nx), cj = (int) Math.floor(h.b * ny);
                int s = (brush - 1) / 2;
                for (int i = 0; i < brush; i++) {
                    for (int j = 0; j < brush; j++) {
                        int ii = ci - s + i, jj = cj - s + j;
                        if (ii < 0 || jj < 0 || ii >= nx || jj >= ny) continue;
                        cell(ov, h.f, ii, jj, ii + 1, jj + 1, nx, ny, 0x66FFFFFF);
                    }
                }
            }
        }
        // gizmo
        gizmoOk = false;
        if ((mode == Mode.EDIT || mode == Mode.ANIMATE) && toolAvailable(tool)) {
            double[] pv = pivot(bm);
            if (pv != null) {
                double[] q = V.p(pv[0], pv[1], pv[2]);
                gx = vcx + q[0] * vs;
                gy = vcy - q[1] * vs;
                double[] o = V.p(0, 0, 0);
                for (int ax = 0; ax < 3; ax++) {
                    double[] u = {0, 0, 0};
                    u[ax] = 1;
                    double[] e = V.p(u[0], u[1], u[2]);
                    double dx = (e[0] - o[0]) * vs, dy = -(e[1] - o[1]) * vs;
                    svx[ax] = dx;
                    svy[ax] = dy;
                    double L = Math.hypot(dx, dy);
                    if (L < 1e-6) {
                        dx = 0;
                        dy = -1;
                        L = 1;
                    }
                    hx[ax] = gx + dx / L * 40;
                    hy[ax] = gy + dy / L * 40;
                    nhx[ax] = gx - dx / L * 40;
                    nhy[ax] = gy - dy / L * 40;
                    ov.line(gx, gy, hx[ax], hy[ax], 2, AXC[ax]);
                    if (tool == 1) {
                        ov.quad(hx[ax], hy[ax] - 5, hx[ax] + 5, hy[ax], hx[ax], hy[ax] + 5, hx[ax] - 5, hy[ax], AXC[ax]);
                    } else {
                        ov.rect(hx[ax] - 4, hy[ax] - 4, hx[ax] + 4, hy[ax] + 4, AXC[ax]);
                        if (tool == 2) ov.rect(hx[ax] - 2, hy[ax] - 2, hx[ax] + 2, hy[ax] + 2, 0xFF202020);
                    }
                    if (tool == 2 && mode == Mode.EDIT && selCube != null) {
                        ov.line(gx, gy, nhx[ax], nhy[ax], 2, AXC[ax]);
                        ov.rect(nhx[ax] - 4, nhy[ax] - 4, nhx[ax] + 4, nhy[ax] + 4, Ui.mix(AXC[ax], 0xFFFFFFFF, 0.45));
                        ov.rect(nhx[ax] - 2, nhy[ax] - 2, nhx[ax] + 2, nhy[ax] + 2, 0xFF202020);
                    }
                }
                if (tool == 0) ov.rect(gx - 6, gy - 6, gx + 6, gy + 6, 0x55FFFFFF);
                ov.rect(gx - 3, gy - 3, gx + 3, gy + 3, 0xFFFFFFFF);
                gizmoOk = true;
            }
        }
        ov.flush();
        c.draw();
        c.disableScissor();

        String hint = disp ? "Display: " + Project.SLOT_PL[dispSlot]
                : mode == Mode.PAINT ? "Paint: LPM maluj po modelu lub po teksturze (prawy panel)" : "";
        if (!hint.isEmpty()) c.drawText(textRenderer, hint, x0 + 6, y0 + 60, 0xFFAAAAAA, false);
        if (mode == Mode.ANIMATE) {
            Anim a = curAnim();
            if (a != null) c.drawText(textRenderer, a.name + "  " + String.format(Locale.ROOT, "%.2f/%.2fs", animTime, a.length), x0 + 6, y0 + 60, 0xFFAAAAAA, false);
        }
    }

    // ===================== malowanie =====================
    void stamp(int tx, int ty, int col) {
        int s = tx - (brush - 1) / 2, t = ty - (brush - 1) / 2;
        for (int i = 0; i < brush; i++) for (int j = 0; j < brush; j++) P.set(s + i, t + j, col);
    }

    void line(int x0, int y0, int x1, int y1) {
        if (x0 == -9999) {
            stamp(x1, y1, ptool == 1 ? 0 : color);
            return;
        }
        int dx = Math.abs(x1 - x0), dy = Math.abs(y1 - y0), sx = x0 < x1 ? 1 : -1, sy = y0 < y1 ? 1 : -1, err = dx - dy, n = 0;
        while (true) {
            stamp(x0, y0, ptool == 1 ? 0 : color);
            if ((x0 == x1 && y0 == y1) || n++ > 2048) break;
            int e2 = 2 * err;
            if (e2 > -dy) {
                err -= dy;
                x0 += sx;
            }
            if (e2 < dx) {
                err += dx;
                y0 += sy;
            }
        }
    }

    void applyPaint(int tx, int ty, boolean first) {
        switch (ptool) {
            case 0:
                stamp(tx, ty, color);
                break;
            case 1:
                stamp(tx, ty, 0);
                break;
            case 2:
                if (first) P.flood(tx, ty, color);
                break;
            default: {
                int p = P.get(tx, ty);
                if ((p >>> 24) != 0) color = 0xFF000000 | (p & 0xFFFFFF);
                break;
            }
        }
    }

    // ===================== wejście =====================
    @Override
    public boolean mouseClicked(double dmx, double dmy, int btn) {
        int mx = (int) dmx, my = (int) dmy;
        if (ovList != null) return overlayClick(mx, my);
        if (layerClick(mx, my)) return true;
        W prev = focus, hit = null;
        for (int i = ws.size() - 1; i >= 0; i--) {
            W w = ws.get(i);
            if (w.in(mx, my) && w.click(mx, my, btn)) {
                hit = w;
                break;
            }
        }
        if (prev != null && prev != hit) {
            prev.blur();
            if (focus == prev) focus = null;
        }
        if (hit != null) {
            active = hit;
            return true;
        }
        if (inViewport(mx, my)) {
            lastMx = dmx;
            lastMy = dmy;
            if (btn == 2) {
                vdrag = 3;
                return true;
            }
            if (btn == 1) {
                vdrag = 2;
                return true;
            }
            if (btn == 0 && camMode == 1) {
                vdrag = 2;
                return true;
            }
            if (btn == 0 && camMode == 2) {
                vdrag = 3;
                return true;
            }
            if (btn == 0) {
                if (mode == Mode.PAINT) {
                    Hit h = pick(dmx, dmy);
                    if (h == null) {
                        vdrag = 2;
                        return true;
                    }
                    if (ptool != 3) pushUndo();
                    applyPaint(h.tx, h.ty, true);
                    lastTx = h.tx;
                    lastTy = h.ty;
                    lastKey = h.f.cube.name + "#" + h.f.face;
                    vdrag = 4;
                    return true;
                }
                if (mode == Mode.EDIT || mode == Mode.ANIMATE) {
                    if (gizmoOk && tool == 0 && Math.hypot(dmx - gx, dmy - gy) < 8) {
                        for (int i = 0; i < 3; i++) pStart3[i] = pget(0, i);
                        gMx0 = dmx;
                        gMy0 = dmy;
                        pushUndo();
                        vdrag = 5;
                        return true;
                    }
                    if (gizmoOk && tool == 2 && mode == Mode.EDIT && selCube != null) {
                        for (int ax = 0; ax < 3; ax++) {
                            if (Math.hypot(dmx - nhx[ax], dmy - nhy[ax]) < 9) {
                                gAxis = ax;
                                gNeg = true;
                                gStart = selCube.from[ax];
                                gMx0 = dmx;
                                gMy0 = dmy;
                                pushUndo();
                                vdrag = 1;
                                return true;
                            }
                        }
                    }
                    if (gizmoOk) {
                        for (int ax = 0; ax < 3; ax++) {
                            if (Math.hypot(dmx - hx[ax], dmy - hy[ax]) < 9) {
                                gAxis = ax;
                                gNeg = false;
                                gStart = pget(tool, ax);
                                gMx0 = dmx;
                                gMy0 = dmy;
                                pushUndo();
                                vdrag = 1;
                                return true;
                            }
                        }
                    }
                    Hit h = pick(dmx, dmy);
                    if (h != null) {
                        selCube = h.f.cube;
                        selBone = null;
                        needRebuild = true;
                        return true;
                    }
                    selCube = null;
                    selBone = null;
                    needRebuild = true;
                    vdrag = 2;
                    return true;
                }
                vdrag = 2;
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseDragged(double dmx, double dmy, int btn, double ddx, double ddy) {
        if (ovList != null) return true;
        if (active != null) {
            active.drag((int) dmx, (int) dmy);
            return true;
        }
        boolean guiLock = mode == Mode.DISPLAY && Project.SLOTS[dispSlot].equals("gui");
        if (vdrag == 2 && !guiLock) {
            yaw += (dmx - lastMx) * 0.5;
            pitch = clampD(pitch + (dmy - lastMy) * 0.5, -89, 89);
        } else if (vdrag == 3 && !guiLock) {
            double[] u = {-(dmx - lastMx) / vs, (dmy - lastMy) / vs, 0};
            M inv = M.ry(-yaw).mul(M.rx(-pitch));
            double[] w = inv.p(u[0], u[1], u[2]);
            cam[0] += w[0];
            cam[1] += w[1];
            cam[2] += w[2];
        } else if (vdrag == 1) {
            gizmoDrag(dmx, dmy);
        } else if (vdrag == 5) {
            planeDrag(dmx, dmy);
        } else if (vdrag == 4) {
            Hit h = pick(dmx, dmy);
            if (h != null) {
                String key = h.f.cube.name + "#" + h.f.face;
                if (key.equals(lastKey) && ptool <= 1) line(lastTx, lastTy, h.tx, h.ty);
                else applyPaint(h.tx, h.ty, false);
                lastTx = h.tx;
                lastTy = h.ty;
                lastKey = key;
            }
        }
        lastMx = dmx;
        lastMy = dmy;
        return true;
    }

    /** Przesuwanie w płaszczyźnie widoku (przeciągnięcie środkowej kropki). */
    void planeDrag(double dmx, double dmy) {
        double[] u = {(dmx - gMx0) / vs, -(dmy - gMy0) / vs, 0};
        M inv = M.ry(-yaw).mul(M.rx(-pitch));
        double[] w = inv.p(u[0], u[1], u[2]);
        double stp = mode == Mode.ANIMATE ? 0.5 : snap;
        for (int i = 0; i < 3; i++) {
            double v = Math.round((pStart3[i] + w[i]) / stp) * stp;
            pset(0, i, Math.round(v * 1000) / 1000.0);
        }
    }

    void gizmoDrag(double dmx, double dmy) {
        double dx = dmx - gMx0, dy = dmy - gMy0, v;
        if (gNeg && selCube != null) {
            double L2n = svx[gAxis] * svx[gAxis] + svy[gAxis] * svy[gAxis];
            double dd = L2n < 0.25 ? dx / vs : (dx * svx[gAxis] + dy * svy[gAxis]) / L2n;
            double nv = Math.round((gStart + dd) / snap) * snap;
            nv = Math.min(nv, selCube.to[gAxis]);
            selCube.from[gAxis] = Math.round(nv * 1000) / 1000.0;
            return;
        }
        if (tool == 1) {
            double ux = hx[gAxis] - gx, uy = hy[gAxis] - gy, L = Math.hypot(ux, uy);
            if (L < 1e-6) L = 1;
            double rs = hasShiftDown() ? 5 : 1;
            v = gStart + (dx * ux + dy * uy) / L * 0.8;
            v = Math.round(v / rs) * rs;
        } else {
            boolean animScale = mode == Mode.ANIMATE && tool == 2;
            double L2 = svx[gAxis] * svx[gAxis] + svy[gAxis] * svy[gAxis];
            double d = L2 < 0.25 ? dx / vs : (dx * svx[gAxis] + dy * svy[gAxis]) / L2;
            double stp = animScale ? 0.05 : snap;
            v = gStart + (animScale ? d * 0.05 : d);
            v = Math.round(v / stp) * stp;
        }
        pset(tool, gAxis, Math.round(v * 1000) / 1000.0);
    }

    @Override
    public boolean mouseReleased(double dmx, double dmy, int btn) {
        if (active != null) {
            active.release();
            active = null;
        }
        vdrag = 0;
        gAxis = -1;
        return true;
    }

    @Override
    public boolean mouseScrolled(double dmx, double dmy, double hAmount, double vAmount) {
        int mx = (int) dmx, my = (int) dmy;
        if (ovList != null) {
            ovScroll = Math.max(0, Math.min(Math.max(0, ovList.size() - 16), ovScroll - (int) Math.signum(vAmount)));
            return true;
        }
        if (popL != null) {
            popScroll = clampI(popScroll - (int) Math.signum(vAmount), 0, Math.max(0, popL.size() - popRows()));
            return true;
        }
        for (int i = ws.size() - 1; i >= 0; i--) {
            W w = ws.get(i);
            if (w.in(mx, my) && w.scroll(mx, my, vAmount)) return true;
        }
        boolean guiLock = mode == Mode.DISPLAY && Project.SLOTS[dispSlot].equals("gui");
        if (inViewport(mx, my) && !guiLock) {
            zoom = clampD(zoom * Math.pow(1.12, vAmount), 0.5, 60);
            return true;
        }
        return false;
    }

    @Override
    public boolean keyPressed(int key, int sc, int mod) {
        if (ovList != null) {
            if (key == GLFW.GLFW_KEY_ESCAPE) {
                ovList = null;
                ovPick = null;
            }
            return true;
        }
        if (focus != null) {
            focus.key(key, sc, mod);
            return true;
        }
        boolean ctrl = (mod & GLFW.GLFW_MOD_CONTROL) != 0;
        if (key == GLFW.GLFW_KEY_ESCAPE || (ctrl && key == GLFW.GLFW_KEY_U)) {
            close();
            return true;
        }
        if (ctrl && key == GLFW.GLFW_KEY_Z) {
            doUndo();
            return true;
        }
        if (ctrl && key == GLFW.GLFW_KEY_Y) {
            doRedo();
            return true;
        }
        if (ctrl && key == GLFW.GLFW_KEY_S) {
            save();
            return true;
        }
        if (ctrl && key == GLFW.GLFW_KEY_D) {
            duplicate();
            return true;
        }
        if (key == GLFW.GLFW_KEY_DELETE) {
            deleteSel();
            return true;
        }
        if (key == GLFW.GLFW_KEY_SPACE && mode == Mode.ANIMATE) {
            playing = !playing;
            return true;
        }
        if (key == GLFW.GLFW_KEY_W) {
            tool = 0;
            return true;
        }
        if (key == GLFW.GLFW_KEY_E) {
            tool = 1;
            return true;
        }
        if (key == GLFW.GLFW_KEY_R) {
            tool = 2;
            return true;
        }
        return false;
    }

    @Override
    public boolean charTyped(char chr, int mod) {
        if (ovList != null) return true;
        if (focus != null) return focus.chr(chr);
        return false;
    }

    // ===================== właściwości sterowane gizmo =====================
    static int chOfTool(int t) {
        return t == 0 ? 1 : t == 1 ? 0 : 2;
    }

    double pget(int t, int ax) {
        if (mode == Mode.ANIMATE) return aget(chOfTool(t), ax);
        if (selCube != null) {
            Cube c = selCube;
            return t == 0 ? c.from[ax] : t == 1 ? c.rot[ax] : c.to[ax] - c.from[ax];
        }
        if (selBone != null) return t == 0 ? selBone.origin[ax] : selBone.rot[ax];
        return 0;
    }

    void pset(int t, int ax, double v) {
        if (mode == Mode.ANIMATE) {
            aset(chOfTool(t), ax, v);
            return;
        }
        if (selCube != null) {
            Cube c = selCube;
            if (t == 0) moveCube(c, ax, v);
            else if (t == 1) c.rot[ax] = v;
            else c.to[ax] = c.from[ax] + Math.max(0, v);
        } else if (selBone != null) {
            if (t == 0) shiftBone(selBone, ax, v - selBone.origin[ax]);
            else if (t == 1) selBone.rot[ax] = v;
        }
    }
}
