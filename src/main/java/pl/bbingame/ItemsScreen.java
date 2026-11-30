package pl.bbingame;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;
import pl.bbingame.ItemStore.Ability;
import pl.bbingame.ItemStore.ItemDef;

import java.nio.file.Path;
import java.util.*;
import java.util.function.*;

/** Ekran "Przedmioty": biblioteka własnych przedmiotów (jak ItemsAdder): nazwa, lore, CustomModelData, model i umiejętności. */
public class ItemsScreen extends EditorScreen {
    static int selDef = 0, selAb = 0, listScroll = 0, abScroll = 0;

    static final String[] BASES = {"minecraft:stick", "minecraft:paper", "minecraft:blaze_rod", "minecraft:bone",
            "minecraft:diamond_sword", "minecraft:iron_sword", "minecraft:golden_sword", "minecraft:netherite_sword"};
    static final String[] TRIG = {"PPM", "Shift + PPM", "LPM (uderzenie)"};
    static final String[] TYPES = {"PROJECTILE", "DASH", "HEAL", "POTION", "AOE", "COMMAND"};
    static final String[] TYPE_PL = {"Pocisk", "Doskok", "Leczenie", "Efekt mikstury", "Obszar (AOE)", "Komenda"};
    static final String[] ORIG = {"PLAYER", "WATER", "SKY"};
    static final String[] ORIG_PL = {"Z gracza", "Z najbliższej wody", "Z góry nad celem"};
    static final String[] TARG = {"AIM", "ENEMY", "SELF"};
    static final String[] TARG_PL = {"Kierunek patrzenia", "Najbliższy wróg", "W siebie"};
    static final String[] PARTS = {"splash", "dripping_water", "bubble", "flame", "soul_fire_flame", "cloud", "crit",
            "enchanted_hit", "heart", "smoke", "end_rod", "firework", "electric_spark", "snowflake", "portal", "witch"};
    static final String[] EFFECTS = {"speed", "slowness", "strength", "regeneration", "resistance", "fire_resistance",
            "jump_boost", "night_vision", "invisibility", "poison", "weakness", "wither", "blindness", "levitation", "glowing"};

    int colRx;

    public ItemsScreen() {
        super();
        ItemStore.ensure();
    }

    @Override
    void pushUndo() {
        // ten ekran nie używa cofania projektu modelu
    }

    @Override
    public void removed() {
        ItemStore.save();
        super.removed();
    }

    // ===================== pomocnicze =====================
    ItemDef def() {
        if (ItemStore.defs.isEmpty()) return null;
        selDef = clampI(selDef, 0, ItemStore.defs.size() - 1);
        return ItemStore.defs.get(selDef);
    }

    Ability ab() {
        ItemDef d = def();
        if (d == null || d.abilities.isEmpty()) return null;
        selAb = clampI(selAb, 0, d.abilities.size() - 1);
        return d.abilities.get(selAb);
    }

    static String strip(String s) {
        return s.replaceAll("&.", "");
    }

    static String next(String cur, String[] arr) {
        int i = Arrays.asList(arr).indexOf(cur);
        return arr[(i + 1) % arr.length];
    }

    static String label(String[] arr, String[] pl, String cur) {
        int i = Arrays.asList(arr).indexOf(cur);
        return i >= 0 ? pl[i] : cur;
    }

    List<String> models() {
        List<String> r = new ArrayList<>();
        for (Path p : ProjectIO.list(".bbmodel")) {
            String n = p.getFileName().toString();
            n = n.substring(0, n.length() - 8);
            if (n.equals("autosave")) continue;
            r.add(ProjectIO.safe(n));
        }
        return r;
    }

    String uniqueId(String base, ItemDef self) {
        String b = ProjectIO.safe(base);
        String id = b;
        int i = 1;
        while (true) {
            ItemDef f = ItemStore.find(id);
            if (f == null || f == self) return id;
            id = b + "_" + (i++);
        }
    }

    // ===================== wiersze formularza =====================
    static final int LW = 92;

    int strRow(int x, int y, int w, String lab, Supplier<String> g, Consumer<String> s) {
        add(new Lbl(x, y + 3, () -> lab, 0xFFAAAAAA));
        add(new Str(x + LW, y, w - LW, 13, g, s));
        return y + 16;
    }

    int numRow(int x, int y, int w, String lab, DoubleSupplier g, DoubleConsumer s, double step, boolean isInt) {
        add(new Lbl(x, y + 3, () -> lab, 0xFFAAAAAA));
        Num n = add(new Num(x + LW, y, w - LW, 13, g, s, step, 0xFF888888));
        if (isInt) n.ints();
        return y + 16;
    }

    int cycRow(int x, int y, int w, String lab, Supplier<String> text, Runnable nextAct) {
        add(new Lbl(x, y + 3, () -> lab, 0xFFAAAAAA));
        add(new Btn(x + LW, y, w - LW, 13, text, () -> {
            nextAct.run();
            needRebuild = true;
        }, null));
        return y + 16;
    }

    int numPair(int x, int y, int w, String l1, DoubleSupplier g1, DoubleConsumer s1, double st1,
                String l2, DoubleSupplier g2, DoubleConsumer s2, double st2) {
        int half = (w - 4) / 2, lw = 50;
        add(new Lbl(x, y + 3, () -> l1, 0xFFAAAAAA));
        add(new Num(x + lw, y, half - lw, 13, g1, s1, st1, 0xFF888888));
        add(new Lbl(x + half + 4, y + 3, () -> l2, 0xFFAAAAAA));
        add(new Num(x + half + 4 + lw, y, half - lw, 13, g2, s2, st2, 0xFF888888));
        return y + 16;
    }

    int cycleStrRow(int x, int y, int w, String lab, Supplier<String> g, Consumer<String> s, String[] options) {
        add(new Lbl(x, y + 3, () -> lab, 0xFFAAAAAA));
        add(new Str(x + LW, y, w - LW - 18, 13, g, s));
        add(new Btn(x + w - 16, y, 16, 13, () -> ">", () -> {
            s.accept(next(g.get(), options));
            needRebuild = true;
        }, null));
        return y + 16;
    }

    // ===================== podgląd opisu przedmiotu =====================
    class Tip extends W {
        final ItemDef d;

        Tip(int x, int y, int w, ItemDef d) {
            this.x = x;
            this.y = y;
            this.w = w;
            this.d = d;
            this.h = 10 * (2 + d.lore.size()) + 8;
        }

        @Override
        void draw(DrawContext c, int mx, int my) {
            c.fill(x, y, x + w, y + h, 0xF0100010);
            c.fill(x, y, x + w, y + 1, 0xFF5000A0);
            c.fill(x, y + h - 1, x + w, y + h, 0xFF5000A0);
            c.fill(x, y, x + 1, y + h, 0xFF5000A0);
            c.fill(x + w - 1, y, x + w, y + h, 0xFF5000A0);
            c.drawText(textRenderer, Text.literal(d.name.replace('&', '§')), x + 6, y + 5, 0xFFFFFFFF, false);
            for (int i = 0; i < d.lore.size(); i++) {
                c.drawText(textRenderer, Text.literal(d.lore.get(i).replace('&', '§')), x + 6, y + 5 + 10 * (i + 1), 0xFFAA00AA, false);
            }
            String info = d.base.replace("minecraft:", "") + "  |  model: " + (d.model.isEmpty() ? "-" : d.model) + "  |  CMD " + d.cmd;
            c.drawText(textRenderer, textRenderer.trimToWidth(info, w - 12), x + 6, y + 5 + 10 * (d.lore.size() + 1), 0xFF777788, false);
        }
    }

    // ===================== budowa ekranu =====================
    @Override
    void rebuild() {
        needRebuild = false;
        ws.clear();
        active = null;
        focus = null;
        ItemStore.ensure();
        int x = 4;
        add(new Lbl(x, 6, () -> "Przedmioty", 0xFFFFD36B));
        x += 70;
        String[] names = {"Edytor modeli", "Zapisz", "Eksport + włącz paczkę", "/bbgive", "/give", "Połóż: display", "Połóż: item"};
        Runnable[] acts = {
                () -> client.setScreen(new EditorScreen()),
                () -> {
                    ItemStore.save();
                    toast("Zapisano items.json");
                },
                () -> exportAndEnable(false),
                () -> {
                    ItemDef d = def();
                    if (d != null) copy("/bbgive " + d.id);
                },
                () -> {
                    ItemDef d = def();
                    if (d != null) copy(ItemStore.giveCmd(d));
                },
                () -> {
                    ItemDef d = def();
                    if (d != null) copy(ItemStore.displayCmd(d));
                },
                () -> {
                    ItemDef d = def();
                    if (d != null) copy(ItemStore.groundItemCmd(d));
                }};
        for (int i = 0; i < names.length; i++) {
            final String lab = names[i];
            int bw = textRenderer.getWidth(lab) + 12;
            add(new Btn(x, 3, bw, 14, () -> lab, acts[i], null));
            x += bw + 2;
        }
        add(new Btn(width - 20, 3, 16, 14, () -> "X", this::close, null));

        leftList();
        int colMx = 160;
        int colMw = (width - 168) / 2 - 4;
        colRx = colMx + colMw + 8;
        middle(colMx, colMw);
        right(colRx, width - colRx - 4);
    }

    @Override
    public void render(DrawContext c, int mx, int my, float delta) {
        if (needRebuild) rebuild();
        c.fill(0, 0, width, height, 0xFF1E1E24);
        c.fill(0, 0, width, TOP, 0xFF14141A);
        c.fill(0, TOP, 156, height, 0xFF1A1A20);
        c.fill(colRx - 4, TOP, width, height, 0xFF1A1A20);
        for (W w : ws) w.draw(c, mx, my);
        drawToast(c);
    }

    // ===================== lewa kolumna: lista przedmiotów =====================
    void leftList() {
        int x = 4, w = 150, y = TOP + 4;
        add(new Btn(x, y, 48, 14, () -> "+ Nowy", this::newDef, null));
        add(new Btn(x + 50, y, 48, 14, () -> "Kopiuj", this::copyDef, null));
        add(new Btn(x + 100, y, 48, 14, () -> "Usuń", this::delDef, null));
        y += 18;
        int vis = Math.max(1, (height - y - 6) / 14);
        listScroll = clampI(listScroll, 0, Math.max(0, ItemStore.defs.size() - vis));
        for (int i = listScroll; i < Math.min(ItemStore.defs.size(), listScroll + vis); i++) {
            final int ii = i;
            add(new Btn(x, y + (i - listScroll) * 14, w, 13, () -> {
                if (ii >= ItemStore.defs.size()) return "";
                ItemDef d = ItemStore.defs.get(ii);
                return strip(d.name) + "  #" + d.cmd;
            }, () -> {
                selDef = ii;
                selAb = 0;
                abScroll = 0;
                needRebuild = true;
            }, () -> selDef == ii));
        }
    }

    void newDef() {
        ItemDef d = new ItemDef();
        d.id = uniqueId("item", null);
        d.cmd = ItemStore.nextCmd();
        d.lore.add("&7Opis przedmiotu");
        ItemStore.defs.add(d);
        selDef = ItemStore.defs.size() - 1;
        selAb = 0;
        needRebuild = true;
    }

    void copyDef() {
        ItemDef d = def();
        if (d == null) return;
        ItemDef n = ItemStore.copyOf(d);
        n.id = uniqueId(d.id, null);
        n.cmd = ItemStore.nextCmd();
        ItemStore.defs.add(n);
        selDef = ItemStore.defs.size() - 1;
        needRebuild = true;
    }

    void delDef() {
        ItemDef d = def();
        if (d == null) return;
        ItemStore.defs.remove(d);
        selDef = 0;
        selAb = 0;
        needRebuild = true;
    }

    // ===================== środkowa kolumna: właściwości przedmiotu =====================
    void middle(int x, int w) {
        final ItemDef d = def();
        int y = TOP + 4;
        if (d == null) {
            add(new Lbl(x, y, () -> "Kliknij \"+ Nowy\" po lewej, aby dodać przedmiot.", 0xFFAAAAAA));
            return;
        }
        Tip tip = add(new Tip(x, y, w, d));
        y += tip.h + 6;
        y = strRow(x, y, w, "ID (komenda)", () -> d.id, v -> d.id = uniqueId(v, d));
        y = strRow(x, y, w, "Nazwa", () -> d.name, v -> d.name = v);
        add(new Lbl(x, y, () -> "Kolory: &a &b &c &e &6 &d &f &7 | &l pogrubienie", 0xFF777788));
        y += 13;
        y = cycleStrRow(x, y, w, "Item bazowy", () -> d.base, v -> d.base = v.contains(":") ? v : "minecraft:" + v, BASES);
        y = cycRow(x, y, w, "Model", () -> d.model.isEmpty() ? "(brak - zapisz model w edytorze)" : d.model, () -> {
            List<String> l = new ArrayList<>();
            l.add("");
            l.addAll(models());
            int i = l.indexOf(d.model);
            d.model = l.get((i + 1) % l.size());
        });
        y = numRow(x, y, w, "CustomModelData", () -> d.cmd, v -> d.cmd = (int) v, 1, true);
        add(new Lbl(x, y + 3, () -> "Lore (opis)", 0xFFAAAAAA));
        add(new Btn(x + LW, y, w - LW, 13, () -> "+ dodaj linię", () -> {
            d.lore.add("&7Nowa linia");
            needRebuild = true;
        }, null));
        y += 16;
        int maxLines = Math.max(1, (height - y - 6) / 15);
        for (int i = 0; i < Math.min(d.lore.size(), maxLines); i++) {
            final int ii = i;
            add(new Str(x, y, w - 18, 13, () -> ii < d.lore.size() ? d.lore.get(ii) : "", v -> {
                if (ii < d.lore.size()) d.lore.set(ii, v);
            }));
            add(new Btn(x + w - 16, y, 16, 13, () -> "x", () -> {
                if (ii < d.lore.size()) d.lore.remove(ii);
                needRebuild = true;
            }, null));
            y += 15;
        }
    }

    // ===================== prawa kolumna: umiejętności =====================
    void right(int x, int w) {
        final ItemDef d = def();
        int y = TOP + 4;
        if (d == null) return;
        add(new Lbl(x, y + 3, () -> "Umiejętności", 0xFFFFD36B));
        y += 16;
        int b3 = (w - 4) / 3;
        add(new Btn(x, y, b3, 13, () -> "+ Dodaj", () -> {
            d.abilities.add(new Ability());
            selAb = d.abilities.size() - 1;
            needRebuild = true;
        }, null));
        add(new Btn(x + b3 + 2, y, b3, 13, () -> "+ Kula wodna", () -> {
            d.abilities.add(waterBall());
            selAb = d.abilities.size() - 1;
            needRebuild = true;
        }, null));
        add(new Btn(x + 2 * (b3 + 2), y, b3, 13, () -> "Usuń", () -> {
            Ability a = ab();
            if (a != null) {
                d.abilities.remove(a);
                selAb = 0;
                needRebuild = true;
            }
        }, null));
        y += 16;
        int vis = 5;
        abScroll = clampI(abScroll, 0, Math.max(0, d.abilities.size() - vis));
        for (int i = abScroll; i < Math.min(d.abilities.size(), abScroll + vis); i++) {
            final int ii = i;
            add(new Btn(x, y, w, 13, () -> {
                if (ii >= d.abilities.size()) return "";
                Ability a = d.abilities.get(ii);
                return (ii + 1) + ". " + strip(a.name) + "  [" + TRIG[clampI(a.trigger, 0, 2)] + "]";
            }, () -> {
                selAb = ii;
                needRebuild = true;
            }, () -> selAb == ii));
            y += 14;
        }
        if (d.abilities.isEmpty()) {
            add(new Lbl(x, y + 2, () -> "Brak umiejętności. Dodaj przyciskiem wyżej.", 0xFF777788));
            return;
        }
        y += 6;
        final Ability a = ab();
        y = strRow(x, y, w, "Nazwa", () -> a.name, v -> a.name = v);
        y = cycRow(x, y, w, "Wyzwalacz", () -> TRIG[clampI(a.trigger, 0, 2)], () -> a.trigger = (a.trigger + 1) % 3);
        y = numRow(x, y, w, "Odnowienie (s)", () -> a.cooldown, v -> a.cooldown = Math.max(0, v), 0.5, false);
        y = cycRow(x, y, w, "Typ", () -> label(TYPES, TYPE_PL, a.type), () -> a.type = next(a.type, TYPES));
        switch (a.type) {
            case "PROJECTILE":
                y = cycRow(x, y, w, "Początek", () -> label(ORIG, ORIG_PL, a.origin), () -> a.origin = next(a.origin, ORIG));
                y = cycRow(x, y, w, "Cel", () -> label(TARG, TARG_PL, a.target), () -> a.target = next(a.target, TARG));
                y = cycleStrRow(x, y, w, "Cząstka", () -> a.particle, v -> a.particle = v, PARTS);
                y = numPair(x, y, w, "Obrażenia", () -> a.damage, v -> a.damage = v, 0.5,
                        "Prędkość", () -> a.speed, v -> a.speed = v, 0.1);
                y = numPair(x, y, w, "Zasięg", () -> a.range, v -> a.range = v, 1,
                        "Promień", () -> a.hitRadius, v -> a.hitRadius = v, 0.1);
                y = numPair(x, y, w, "Grawitacja", () -> a.gravity, v -> a.gravity = v, 0.01,
                        "Cząstek", () -> a.count, v -> a.count = (int) v, 1);
                y = numPair(x, y, w, "Plama (s)", () -> a.puddleSec, v -> a.puddleSec = v, 0.5,
                        "Plama r", () -> a.puddleRadius, v -> a.puddleRadius = v, 0.5);
                y = numRow(x, y, w, "Plama obr./s", () -> a.puddleDmg, v -> a.puddleDmg = v, 0.5, false);
                break;
            case "DASH":
                y = numRow(x, y, w, "Siła", () -> a.power, v -> a.power = v, 0.1, false);
                y = cycleStrRow(x, y, w, "Cząstka", () -> a.particle, v -> a.particle = v, PARTS);
                break;
            case "HEAL":
                y = numRow(x, y, w, "Leczenie (HP)", () -> a.amount, v -> a.amount = v, 0.5, false);
                break;
            case "POTION":
                y = cycRow(x, y, w, "Cel", () -> "SELF".equals(a.target) ? "W siebie" : "Najbliższy wróg",
                        () -> a.target = "SELF".equals(a.target) ? "ENEMY" : "SELF");
                y = cycleStrRow(x, y, w, "Efekt", () -> a.effect, v -> a.effect = v, EFFECTS);
                y = numPair(x, y, w, "Sekundy", () -> a.seconds, v -> a.seconds = (int) v, 1,
                        "Poziom", () -> a.amplifier, v -> a.amplifier = (int) v, 1);
                y = numRow(x, y, w, "Zasięg celu", () -> a.range, v -> a.range = v, 1, false);
                break;
            case "AOE":
                y = numPair(x, y, w, "Obrażenia", () -> a.damage, v -> a.damage = v, 0.5,
                        "Zasięg", () -> a.range, v -> a.range = v, 0.5);
                y = numRow(x, y, w, "Odrzut", () -> a.power, v -> a.power = v, 0.1, false);
                y = cycleStrRow(x, y, w, "Cząstka", () -> a.particle, v -> a.particle = v, PARTS);
                break;
            default:
                y = strRow(x, y, w, "Komenda", () -> a.command, v -> a.command = v);
                add(new Lbl(x, y, () -> "Wykonuje się jako gracz (@s, ~ ~ ~), np. summon / effect", 0xFF777788));
                y += 13;
                break;
        }
        y = strRow(x, y, w, "Dźwięk (id)", () -> a.sound, v -> a.sound = v);
    }

    static Ability waterBall() {
        Ability a = new Ability();
        a.name = "Kula wodna";
        a.trigger = 0;
        a.cooldown = 5;
        a.type = "PROJECTILE";
        a.origin = "WATER";
        a.target = "ENEMY";
        a.particle = "splash";
        a.damage = 4;
        a.speed = 0.8;
        a.range = 30;
        a.hitRadius = 1.0;
        a.count = 8;
        a.puddleSec = 6;
        a.puddleRadius = 2.5;
        a.puddleDmg = 2;
        a.sound = "minecraft:entity.generic.splash";
        return a;
    }

    // ===================== wejście =====================
    @Override
    public boolean mouseClicked(double dmx, double dmy, int btn) {
        int mx = (int) dmx, my = (int) dmy;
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
        if (hit != null) active = hit;
        return hit != null;
    }

    @Override
    public boolean mouseDragged(double dmx, double dmy, int btn, double ddx, double ddy) {
        if (active != null) active.drag((int) dmx, (int) dmy);
        return true;
    }

    @Override
    public boolean mouseReleased(double dmx, double dmy, int btn) {
        if (active != null) {
            active.release();
            active = null;
        }
        return true;
    }

    @Override
    public boolean mouseScrolled(double dmx, double dmy, double hAmount, double vAmount) {
        int mx = (int) dmx, my = (int) dmy;
        for (int i = ws.size() - 1; i >= 0; i--) {
            W w = ws.get(i);
            if (w.in(mx, my) && w.scroll(mx, my, vAmount)) return true;
        }
        if (mx < 156) {
            listScroll = Math.max(0, listScroll - (int) Math.signum(vAmount));
            needRebuild = true;
            return true;
        }
        if (mx >= colRx) {
            abScroll = Math.max(0, abScroll - (int) Math.signum(vAmount));
            needRebuild = true;
            return true;
        }
        return false;
    }

    @Override
    public boolean keyPressed(int key, int sc, int mod) {
        if (focus != null) {
            focus.key(key, sc, mod);
            return true;
        }
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            close();
            return true;
        }
        return false;
    }

    @Override
    public boolean charTyped(char chr, int mod) {
        if (focus != null) return focus.chr(chr);
        return false;
    }
}
