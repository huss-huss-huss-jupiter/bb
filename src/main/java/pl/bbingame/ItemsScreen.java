package pl.bbingame;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;
import pl.bbingame.ItemStore.Ability;
import pl.bbingame.ItemStore.ItemDef;

import java.nio.file.Path;
import java.util.*;
import java.util.function.*;

/** Ekran "Przedmioty": biblioteka własnych przedmiotów (nazwa, lore, statystyki, jedzenie, umiejętności, komendy). */
public class ItemsScreen extends EditorScreen {
    static int selDef = 0, selAb = 0, tab = 0, lineSel = -1, contScroll = 0, sideScroll = 0;

    static final String[] TABS = {"Ogólne", "Opis", "Staty", "Moce", "Komendy", "One Piece", "Generator", "Serwer"};
    static final Random RND = new Random();
    static String genPrompt = "";
    static int genPower = 3;
    static String genStyle = "auto";
    static boolean genModels = true;
    static String lastSha = "";
    static final String[] BASES = {"minecraft:stick", "minecraft:paper", "minecraft:blaze_rod", "minecraft:bone",
            "minecraft:diamond_sword", "minecraft:iron_sword", "minecraft:golden_sword", "minecraft:netherite_sword",
            "minecraft:carrot_on_a_stick", "minecraft:nether_star", "minecraft:amethyst_shard", "minecraft:feather"};
    static final String[] RAR = {"common", "uncommon", "rare", "epic"};
    static final String[] RAR_PL = {"Zwykły (biały)", "Niezwykły (żółty)", "Rzadki (niebieski)", "Epicki (fioletowy)"};
    static final int[] RAR_COL = {0xFFBBBBBB, 0xFFFFFF55, 0xFF55FFFF, 0xFFFF55FF};
    static final String[] TRIG_PL = {"PPM", "Shift + PPM", "LPM (uderzenie)", "Trafienie wroga", "Pasywnie w ręce"};
    static final String[] TYPES = {"PROJECTILE", "DASH", "TELEPORT", "HEAL", "POTION", "AOE", "IGNITE", "LAUNCH",
            "LIFESTEAL", "LIGHTNING", "SUMMON", "MESSAGE", "COMMAND"};
    static final String[] TYPE_PL = {"Pocisk", "Doskok", "Teleport (blink)", "Leczenie", "Efekt mikstury", "Obszar (AOE)",
            "Podpalenie celu", "Podrzut celu", "Kradzież życia", "Piorun", "Przywołanie mobów", "Wiadomość", "Komenda"};
    static final String[] ORIG = {"PLAYER", "WATER", "SKY"};
    static final String[] ORIG_PL = {"Z gracza", "Z najbliższej wody", "Z góry nad celem"};
    static final String[] TARG = {"AIM", "ENEMY", "SELF"};
    static final String[] TARG_PL = {"Kierunek patrzenia", "Najbliższy wróg", "W siebie"};
    static final String[] PARTS = {"splash", "dripping_water", "bubble", "flame", "soul_fire_flame", "cloud", "crit",
            "enchanted_hit", "heart", "smoke", "end_rod", "firework", "electric_spark", "snowflake", "portal", "witch",
            "happy_villager", "note", "explosion", "lava"};
    static final String[] EFFECTS = {"speed", "slowness", "strength", "regeneration", "resistance", "fire_resistance",
            "jump_boost", "night_vision", "invisibility", "poison", "weakness", "wither", "blindness", "levitation",
            "glowing", "slow_falling", "absorption", "haste", "mining_fatigue", "nausea", "hunger"};
    static final String[] SOUNDS = {"", "minecraft:entity.generic.splash", "minecraft:entity.blaze.shoot",
            "minecraft:entity.lightning_bolt.thunder", "minecraft:entity.player.levelup", "minecraft:entity.enderman.teleport",
            "minecraft:entity.firework_rocket.launch", "minecraft:entity.generic.explode", "minecraft:entity.ender_dragon.growl",
            "minecraft:entity.evoker.cast_spell", "minecraft:block.beacon.activate", "minecraft:entity.wither.shoot"};
    static final String[] CODES = {"0", "1", "2", "3", "4", "5", "6", "7", "8", "9", "a", "b", "c", "d", "e", "f"};
    static final int[] CODE_COL = {0xFF000000, 0xFF0000AA, 0xFF00AA00, 0xFF00AAAA, 0xFFAA0000, 0xFFAA00AA, 0xFFFFAA00,
            0xFFAAAAAA, 0xFF555555, 0xFF5555FF, 0xFF55FF55, 0xFF55FFFF, 0xFFFF5555, 0xFFFF55FF, 0xFFFFFF55, 0xFFFFFFFF};
    static final String[] FMT = {"l", "o", "n", "m", "r"};

    static final String[] PRESET_NAMES = {"Kula wodna", "Kula ognia", "Piorun", "Teleport", "Doskok", "Leczenie",
            "Fala uderzeniowa", "Podpalenie (trafienie)", "Kradzież życia (trafienie)", "Pasywna szybkość (w ręce)"};

    int sideFrom, contentFrom, contentH, sideH;
    int activeRegion = 0, scrollRegion = 0, lastDragY;
    int cx, cw, cardTop;
    CardBg card;

    // geometria regionów
    int sideX() { return 6; }
    int sideW() { return 152; }
    int regTop() { return TOP + 30; }
    int regBottom() { return height - 6; }
    int contX() { return 168; }
    int contW() { return Math.min(width - 174, 640); }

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

    @Override
    int yShift(W w) {
        int i = ws.indexOf(w);
        if (i >= contentFrom) return contScroll;
        if (i >= sideFrom) return sideScroll;
        return 0;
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

    static int idx(String[] arr, String cur) {
        return Arrays.asList(arr).indexOf(cur);
    }

    static String label(String[] vals, String[] labels, String cur) {
        int i = idx(vals, cur);
        return i >= 0 ? labels[i] : (cur == null || cur.isEmpty() ? "(brak)" : cur);
    }

    static List<String> shortList(String[] a) {
        List<String> l = new ArrayList<>();
        for (String s : a) l.add(s.isEmpty() ? "(brak)" : s.replace("minecraft:", ""));
        return l;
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

    // ===================== widgety tego ekranu =====================
    class Tip extends W {
        final ItemDef d;

        Tip(int x, int y, int w, ItemDef d) {
            this.x = x;
            this.y = y;
            this.w = w;
            this.d = d;
            this.h = 10 * (2 + d.lore.size()) + 10;
        }

        @Override
        void draw(DrawContext c, int mx, int my) {
            Ui.rrect(c, x, y, w, h, 4, 0xFF5000A0);
            Ui.rrect(c, x + 1, y + 1, w - 2, h - 2, 3, 0xF0100010);
            c.drawText(textRenderer, Text.literal(d.name.replace('&', '§')), x + 8, y + 7, 0xFFFFFFFF, false);
            for (int i = 0; i < d.lore.size(); i++)
                c.drawText(textRenderer, Text.literal(d.lore.get(i).replace('&', '§')), x + 8, y + 7 + 10 * (i + 1), 0xFFAA00AA, false);
            String info = d.base.replace("minecraft:", "") + "  |  model: " + (d.model.isEmpty() ? "-" : d.model) + "  |  CMD " + d.cmd;
            c.drawText(textRenderer, textRenderer.trimToWidth(info, w - 16), x + 8, y + 7 + 10 * (d.lore.size() + 1), 0xFF777788, false);
        }
    }

    class ItemCard extends W {
        final int i;

        ItemCard(int x, int y, int w, int i) {
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = 32;
            this.i = i;
        }

        @Override
        void draw(DrawContext c, int mx, int my) {
            if (i >= ItemStore.defs.size()) return;
            ItemDef d = ItemStore.defs.get(i);
            boolean sel = i == selDef, hov = in(mx, my);
            Ui.rrect(c, x, y + 1, w, h, 4, 0x55000000);
            Ui.rrect(c, x, y, w, h, 4, sel ? Ui.ACC : hov ? 0xFF3B4258 : Ui.LINE);
            Ui.rrect(c, x + 1, y + 1, w - 2, h - 2, 3, sel ? 0xFF262244 : hov ? Ui.CARD2 : Ui.CARD);
            int ri = Math.max(0, idx(RAR, d.rarity));
            Ui.rrect(c, x + 6, y + 7, 18, 18, 4, RAR_COL[ri]);
            String ini = strip(d.name).isEmpty() ? "?" : strip(d.name).substring(0, 1).toUpperCase(Locale.ROOT);
            c.drawText(textRenderer, ini, x + 15 - textRenderer.getWidth(ini) / 2, y + 12, 0xFF101018, false);
            c.drawText(textRenderer, Text.literal(textRenderer.trimToWidth(d.name.replace('&', '§'), w - 36)), x + 30, y + 7, 0xFFFFFFFF, false);
            String sub = d.base.replace("minecraft:", "") + " | #" + d.cmd + " | " + d.abilities.size() + " um.";
            c.drawText(textRenderer, textRenderer.trimToWidth(sub, w - 36), x + 30, y + 19, Ui.SUB, false);
        }

        @Override
        boolean click(int mx, int my, int b) {
            selDef = i;
            selAb = 0;
            lineSel = -1;
            needRebuild = true;
            return true;
        }
    }

    class Chip extends W {
        final String code;
        final int col;
        final Runnable act;

        Chip(int x, int y, String code, int col, Runnable act) {
            this.x = x;
            this.y = y;
            this.w = 16;
            this.h = 16;
            this.code = code;
            this.col = col;
            this.act = act;
        }

        @Override
        void draw(DrawContext c, int mx, int my) {
            boolean hov = in(mx, my);
            Ui.rrect(c, x, y, w, h, 3, hov ? 0xFFFFFFFF : Ui.LINE);
            Ui.rrect(c, x + 1, y + 1, w - 2, h - 2, 2, col == 0 ? Ui.CARD2 : col);
            int lum = col == 0 ? 0xFFFFFFFF : (((col >> 16 & 255) + (col >> 8 & 255) + (col & 255)) > 330 ? 0xFF101018 : 0xFFFFFFFF);
            c.drawText(textRenderer, code, x + 8 - textRenderer.getWidth(code) / 2, y + 4, lum, false);
        }

        @Override
        boolean click(int mx, int my, int b) {
            act.run();
            return true;
        }
    }

    class CmdText extends W {
        final Supplier<String> s;

        CmdText(int x, int y, int w, Supplier<String> s) {
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = 16;
            this.s = s;
        }

        @Override
        void draw(DrawContext c, int mx, int my) {
            Ui.field(c, x, y, w, h, false, false, 0);
            c.drawText(textRenderer, textRenderer.trimToWidth(s.get(), w - 10), x + 5, y + 4, Ui.SUB, false);
        }
    }

    // ===================== rzędy formularza =====================
    int begin(int x, int y, int w, String title) {
        cx = x;
        cw = w;
        cardTop = y;
        card = add(new CardBg(x, y, w));
        add(new Sec(x + 10, y + 7, w - 20, title));
        return y + 24;
    }

    int end(int y) {
        card.h = y - cardTop + 4;
        return cardTop + card.h + 8;
    }

    int lw() {
        return Math.max(84, (cw - 20) * 40 / 100);
    }

    int rStr(int y, String lab, Supplier<String> g, Consumer<String> s) {
        add(new Lbl(cx + 10, y + 4, () -> lab, Ui.SUB));
        add(new Str(cx + 10 + lw(), y, cw - 20 - lw(), 16, g, s));
        return y + 22;
    }

    int rStep(int y, String lab, DoubleSupplier g, DoubleConsumer s, double step, boolean isInt) {
        add(new Lbl(cx + 10, y + 4, () -> lab, Ui.SUB));
        Stepper st = add(new Stepper(cx + 10 + lw(), y, cw - 20 - lw(), 16, g, s, step));
        if (isInt) st.ints();
        return y + 22;
    }

    int rDrop(int y, String lab, Supplier<String> text, Supplier<List<String>> opts, IntConsumer pick) {
        add(new Lbl(cx + 10, y + 4, () -> lab, Ui.SUB));
        add(new Dropdown(cx + 10 + lw(), y, cw - 20 - lw(), 16, text, opts, pick));
        return y + 22;
    }

    int rVals(int y, String lab, String[] vals, String[] labels, Supplier<String> g, Consumer<String> s) {
        return rDrop(y, lab, () -> label(vals, labels, g.get()), () -> Arrays.asList(labels), i -> {
            s.accept(vals[i]);
            needRebuild = true;
        });
    }

    int rTog(int y, String lab, BooleanSupplier g, Consumer<Boolean> s) {
        add(new Toggle(cx + 10, y, cw - 20, 16, lab, g, v -> {
            s.accept(v);
            needRebuild = true;
        }));
        return y + 22;
    }

    int rInfo(int y, String text) {
        add(new Lbl(cx + 10, y + 2, () -> text, 0xFF6F7690));
        return y + 14;
    }

    // ===================== budowa ekranu =====================
    @Override
    void rebuild() {
        needRebuild = false;
        ws.clear();
        active = null;
        focus = null;
        popL = null;
        ItemStore.ensure();

        // --- pasek górny (stały)
        int x = 6;
        add(new Lbl(x, 6, () -> "PRZEDMIOTY", Ui.ACC2));
        x += 74;
        String[] names = {"Edytor modeli", "Zapisz", "Eksport + włącz paczkę"};
        Runnable[] acts = {
                () -> client.setScreen(new EditorScreen()),
                () -> {
                    ItemStore.save();
                    toast("Zapisano items.json");
                },
                () -> exportAndEnable(false)};
        for (int i = 0; i < names.length; i++) {
            final String lab = names[i];
            int bw = textRenderer.getWidth(lab) + 14;
            add(new Btn(x, 3, bw, 14, () -> lab, acts[i], null).style(i == 2 ? 2 : 0));
            x += bw + 3;
        }
        add(new Btn(width - 76, 3, 52, 14, () -> vkb ? "Klaw: ON" : "Klaw: OFF", () -> vkb = !vkb, () -> vkb));
        add(new Btn(width - 20, 3, 16, 14, () -> "X", this::close, null).style(3));

        // --- lewy panel: przyciski (stałe)
        int sx = sideX(), sw = sideW();
        int b3 = (sw - 4) / 3;
        add(new Btn(sx, TOP + 6, b3, 18, () -> "+ Nowy", this::newDef, null).style(2));
        add(new Btn(sx + b3 + 2, TOP + 6, b3, 18, () -> "Kopiuj", this::copyDef, null));
        add(new Btn(sx + 2 * (b3 + 2), TOP + 6, b3, 18, () -> "Usuń", this::delDef, null).style(3));

        // --- zakładki (stałe)
        int tx = contX();
        int tw = Math.min(110, (contW() - 4) / TABS.length);
        for (int i = 0; i < TABS.length; i++) {
            final int ii = i;
            add(new Btn(tx + i * (tw + 2), TOP + 6, tw, 18, () -> TABS[ii], () -> {
                tab = ii;
                contScroll = 0;
                needRebuild = true;
            }, () -> tab == ii).style(1));
        }

        // --- lista przedmiotów (przewijana)
        sideFrom = ws.size();
        int y = regTop() + 2;
        for (int i = 0; i < ItemStore.defs.size(); i++) {
            add(new ItemCard(sx, y, sw, i));
            y += 36;
        }
        sideH = y - regTop() + 6;

        // --- zawartość (przewijana)
        contentFrom = ws.size();
        ItemDef d = def();
        int top = regTop() + 2;
        if (tab >= 5) {
            int ye;
            switch (tab) {
                case 5: ye = tabOnePiece(contX(), top, contW()); break;
                case 6: ye = tabGenerator(contX(), top, contW()); break;
                default: ye = tabServer(contX(), top, contW()); break;
            }
            contentH = ye - regTop() + 6;
        } else if (d == null) {
            cx = contX();
            cw = contW();
            cardTop = top;
            card = add(new CardBg(cx, top, cw));
            add(new Sec(cx + 10, top + 7, cw - 20, "Brak przedmiotów"));
            add(new Lbl(cx + 10, top + 28, () -> "Kliknij \"+ Nowy\" po lewej, aby dodać pierwszy przedmiot.", Ui.SUB));
            card.h = 48;
            contentH = 60;
        } else {
            int ye;
            switch (tab) {
                case 0: ye = tabGeneral(contX(), top, contW(), d); break;
                case 1: ye = tabLore(contX(), top, contW(), d); break;
                case 2: ye = tabStats(contX(), top, contW(), d); break;
                case 3: ye = tabAbilities(contX(), top, contW(), d); break;
                default: ye = tabCommands(contX(), top, contW(), d); break;
            }
            contentH = ye - regTop() + 6;
        }
        contentH += 130; // miejsce na klawiaturę ekranową
        clampScroll();
    }

    void clampScroll() {
        contScroll = clampI(contScroll, 0, Math.max(0, contentH - (regBottom() - regTop())));
        sideScroll = clampI(sideScroll, 0, Math.max(0, sideH - (regBottom() - regTop())));
    }

    // ===================== lewa kolumna: operacje =====================
    void newDef() {
        ItemDef d = new ItemDef();
        d.id = uniqueId("item", null);
        d.cmd = ItemStore.nextCmd();
        d.lore.add("&7Opis przedmiotu");
        ItemStore.defs.add(d);
        selDef = ItemStore.defs.size() - 1;
        selAb = 0;
        lineSel = -1;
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

    // ===================== zakładka: Ogólne =====================
    int tabGeneral(int x, int y, int w, ItemDef d) {
        Tip tip = add(new Tip(x, y, w, d));
        y += tip.h + 8;
        y = begin(x, y, w, "Podstawy");
        y = rStr(y, "ID (komenda)", () -> d.id, v -> d.id = uniqueId(v, d));
        y = rStr(y, "Nazwa", () -> d.name, v -> d.name = v);
        y = rDrop(y, "Item bazowy", () -> d.base.replace("minecraft:", ""), () -> shortList(BASES), i -> d.base = BASES[i]);
        y = rStr(y, "...lub wpisz id", () -> d.base, v -> d.base = v.contains(":") ? v : "minecraft:" + v);
        y = rDrop(y, "Model 3D", () -> d.model.isEmpty() ? "(brak - zapisz model w edytorze)" : d.model, () -> {
            List<String> l = new ArrayList<>();
            l.add("(brak)");
            l.addAll(models());
            return l;
        }, i -> {
            List<String> l = new ArrayList<>();
            l.add("");
            l.addAll(models());
            d.model = l.get(i);
        });
        y = rStep(y, "CustomModelData", () -> d.cmd, v -> d.cmd = (int) v, 1, true);
        y = rInfo(y, "Ten sam item bazowy + inny CMD = inny model.");
        y = rStr(y, "Permisja (opcj.)", () -> d.perm, v -> d.perm = v.trim());
        y = rInfo(y, "Np. vip.gumgum - tylko gracze z tą permisją użyją mocy.");
        y = end(y);
        y = begin(x, y, w, "Wygląd i wytrzymałość");
        y = rVals(y, "Rzadkość (kolor nazwy)", RAR, RAR_PL, () -> d.rarity, v -> d.rarity = v);
        y = rTog(y, "Połysk (jak zaklęty)", () -> d.glint, v -> d.glint = v);
        y = rStep(y, "Maks. stack (0 = domyślny)", () -> d.maxStack, v -> d.maxStack = (int) clampD(v, 0, 99), 1, true);
        y = rStep(y, "Wytrzymałość (0 = brak)", () -> d.durability, v -> d.durability = (int) Math.max(0, v), 10, true);
        y = rTog(y, "Niezniszczalny", () -> d.unbreakable, v -> d.unbreakable = v);
        y = rTog(y, "Odporny na ogień i lawę", () -> d.fireproof, v -> d.fireproof = v);
        return end(y);
    }

    // ===================== zakładka: Opis =====================
    void appendCode(ItemDef d, String code) {
        if (lineSel < 0 || lineSel >= d.lore.size()) d.name = d.name + "&" + code;
        else d.lore.set(lineSel, d.lore.get(lineSel) + "&" + code);
    }

    int tabLore(int x, int y, int w, ItemDef d) {
        Tip tip = add(new Tip(x, y, w, d));
        y += tip.h + 8;
        y = begin(x, y, w, "Kolory i style (dopisuje do zaznaczonej linii)");
        int px = cx + 10;
        for (int i = 0; i < CODES.length; i++) {
            final String code = CODES[i];
            int col = i;
            add(new Chip(px + i * 18, y, code, CODE_COL[i], () -> appendCode(d, code)));
        }
        y += 20;
        for (int i = 0; i < FMT.length; i++) {
            final String code = FMT[i];
            add(new Chip(px + i * 18, y, code, 0, () -> appendCode(d, code)));
        }
        y += 22;
        y = end(y);
        y = begin(x, y, w, "Linie opisu (kliknij strzałkę, aby zaznaczyć)");
        final int fw = cw - 20;
        add(new Btn(cx + 10, y, 18, 16, () -> ">", () -> lineSel = -1, () -> lineSel < 0));
        add(new Str(cx + 32, y, fw - 22, 16, () -> d.name, v -> d.name = v));
        y += 22;
        for (int i = 0; i < d.lore.size(); i++) {
            final int ii = i;
            add(new Btn(cx + 10, y, 18, 16, () -> ">", () -> lineSel = ii, () -> lineSel == ii));
            add(new Str(cx + 32, y, fw - 22 - 22, 16, () -> ii < d.lore.size() ? d.lore.get(ii) : "", v -> {
                if (ii < d.lore.size()) d.lore.set(ii, v);
            }));
            add(new Btn(cx + 10 + fw - 18, y, 18, 16, () -> "x", () -> {
                if (ii < d.lore.size()) d.lore.remove(ii);
                lineSel = -1;
                needRebuild = true;
            }, null).style(3));
            y += 22;
        }
        int hw = (fw - 4) / 2;
        add(new Btn(cx + 10, y, hw, 16, () -> "+ Dodaj linię", () -> {
            d.lore.add("&7Nowa linia");
            lineSel = d.lore.size() - 1;
            needRebuild = true;
        }, null).style(2));
        add(new Btn(cx + 10 + hw + 4, y, hw, 16, () -> "+ Pusta linia", () -> {
            d.lore.add(" ");
            needRebuild = true;
        }, null));
        y += 22;
        return end(y);
    }

    // ===================== zakładka: Statystyki =====================
    int tabStats(int x, int y, int w, ItemDef d) {
        y = begin(x, y, w, "Atrybuty (gdy trzymasz w ręce)");
        y = rStep(y, "Obrażenia (+)", () -> d.attackDamage, v -> d.attackDamage = v, 0.5, false);
        y = rStep(y, "Szybkość ataku (+/-)", () -> d.attackSpeed, v -> d.attackSpeed = v, 0.1, false);
        y = rStep(y, "Szybkość ruchu (%)", () -> d.moveSpeed, v -> d.moveSpeed = v, 5, false);
        y = rStep(y, "Maks. zdrowie (+)", () -> d.maxHealth, v -> d.maxHealth = v, 1, false);
        y = rStep(y, "Pancerz (+)", () -> d.armor, v -> d.armor = v, 1, false);
        y = rInfo(y, "0 = bez zmian. Podstawowa szybkość ataku gracza to 4.");
        y = end(y);
        y = begin(x, y, w, "Jedzenie");
        y = rTog(y, "Można zjeść / wypić", () -> d.food, v -> d.food = v);
        if (d.food) {
            y = rStep(y, "Głód (nutrition)", () -> d.nutrition, v -> d.nutrition = (int) clampD(v, 0, 20), 1, true);
            y = rStep(y, "Nasycenie", () -> d.saturation, v -> d.saturation = Math.max(0, v), 0.5, false);
            y = rStep(y, "Czas jedzenia (s)", () -> d.eatSeconds, v -> d.eatSeconds = Math.max(0.1, v), 0.1, false);
            y = rTog(y, "Zawsze można zjeść", () -> d.alwaysEat, v -> d.alwaysEat = v);
        }
        return end(y);
    }

    // ===================== zakładka: Umiejętności =====================
    Ability preset(int i) {
        Ability a = new Ability();
        switch (i) {
            case 0:
                return waterBall();
            case 1:
                a.name = "Kula ognia";
                a.particle = "flame";
                a.speed = 1.2;
                a.range = 40;
                a.damage = 5;
                a.explosion = 2;
                a.hitFire = 5;
                a.cooldown = 4;
                a.sound = "minecraft:entity.blaze.shoot";
                break;
            case 2:
                a.name = "Piorun";
                a.type = "LIGHTNING";
                a.range = 40;
                a.cooldown = 8;
                break;
            case 3:
                a.name = "Teleport";
                a.type = "TELEPORT";
                a.range = 15;
                a.cooldown = 6;
                a.particle = "portal";
                a.sound = "minecraft:entity.enderman.teleport";
                break;
            case 4:
                a.name = "Doskok";
                a.type = "DASH";
                a.power = 1.6;
                a.cooldown = 3;
                a.particle = "cloud";
                break;
            case 5:
                a.name = "Leczenie";
                a.type = "HEAL";
                a.amount = 6;
                a.cooldown = 15;
                a.sound = "minecraft:entity.player.levelup";
                break;
            case 6:
                a.name = "Fala uderzeniowa";
                a.type = "AOE";
                a.trigger = 1;
                a.damage = 6;
                a.range = 5;
                a.power = 1.5;
                a.particle = "cloud";
                a.cooldown = 8;
                a.sound = "minecraft:entity.generic.explode";
                break;
            case 7:
                a.name = "Podpalenie";
                a.type = "IGNITE";
                a.trigger = 3;
                a.seconds = 5;
                a.cooldown = 0;
                break;
            case 8:
                a.name = "Kradzież życia";
                a.type = "LIFESTEAL";
                a.trigger = 3;
                a.amount = 2;
                a.cooldown = 1;
                break;
            default:
                a.name = "Pasywna szybkość";
                a.type = "POTION";
                a.trigger = 4;
                a.target = "SELF";
                a.effect = "speed";
                a.seconds = 2;
                a.amplifier = 1;
                a.cooldown = 0.5;
                break;
        }
        return a;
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

    int tabAbilities(int x, int y, int w, ItemDef d) {
        boolean two = w >= 520;
        int aw = two ? 176 : w, bx = two ? x + aw + 8 : x, bw = two ? w - aw - 8 : w;
        int ya = begin(x, y, aw, "Lista umiejętności");
        for (int i = 0; i < d.abilities.size(); i++) {
            final int ii = i;
            add(new Btn(cx + 8, ya, aw - 16, 18, () -> {
                if (ii >= d.abilities.size()) return "";
                Ability a = d.abilities.get(ii);
                return (ii + 1) + ". " + strip(a.name);
            }, () -> {
                selAb = ii;
                needRebuild = true;
            }, () -> selAb == ii));
            ya += 21;
        }
        if (d.abilities.isEmpty()) ya = rInfo(ya, "Brak. Dodaj poniżej.");
        ya += 2;
        add(new Btn(cx + 8, ya, aw - 16, 18, () -> "+ Pusta umiejętność", () -> {
            d.abilities.add(new Ability());
            selAb = d.abilities.size() - 1;
            needRebuild = true;
        }, null).style(2));
        ya += 22;
        add(new Dropdown(cx + 8, ya, aw - 16, 18, () -> "+ Dodaj z szablonu...", () -> Arrays.asList(PRESET_NAMES), i -> {
            d.abilities.add(preset(i));
            selAb = d.abilities.size() - 1;
            needRebuild = true;
        }));
        ya += 22;
        add(new Btn(cx + 8, ya, aw - 16, 18, () -> "Usuń zaznaczoną", () -> {
            Ability a = ab();
            if (a != null) {
                d.abilities.remove(a);
                selAb = 0;
                needRebuild = true;
            }
        }, null).style(3));
        ya += 22;
        ya = end(ya);

        int yb = two ? y : ya;
        final Ability a = ab();
        if (a == null) {
            int t = begin(bx, yb, bw, "Edytor umiejętności");
            t = rInfo(t, "Wybierz lub dodaj umiejętność.");
            yb = end(t);
            return Math.max(ya, yb);
        }
        yb = begin(bx, yb, bw, "Podstawy");
        yb = rStr(yb, "Nazwa", () -> a.name, v -> a.name = v);
        yb = rVals(yb, "Wyzwalacz", new String[]{"0", "1", "2", "3", "4"}, TRIG_PL, () -> String.valueOf(a.trigger),
                v -> a.trigger = Integer.parseInt(v));
        yb = rVals(yb, "Typ", TYPES, TYPE_PL, () -> a.type, v -> a.type = v);
        yb = rStep(yb, a.trigger == 4 ? "Co ile s" : "Odnowienie (s)", () -> a.cooldown, v -> a.cooldown = Math.max(0, v), 0.5, false);
        yb = rDrop(yb, "Dźwięk", () -> a.sound.isEmpty() ? "(brak)" : a.sound.replace("minecraft:", ""),
                () -> shortList(SOUNDS), i -> a.sound = SOUNDS[i]);
        yb = end(yb);
        yb = begin(bx, yb, bw, "Koszt użycia");
        yb = rStep(yb, "Głód (wyczerpanie)", () -> a.hunger, v -> a.hunger = Math.max(0, v), 0.5, false);
        yb = rTog(yb, "Zużywa przedmiot (-1 szt.)", () -> a.consume, v -> a.consume = v);
        yb = end(yb);
        yb = typeCards(bx, yb, bw, a);
        return Math.max(ya, yb);
    }

    int particleRow(int y, Ability a) {
        return rDrop(y, "Cząstka", () -> a.particle, () -> Arrays.asList(PARTS), i -> a.particle = PARTS[i]);
    }

    int effectRow(int y, String lab, Supplier<String> g, Consumer<String> s, boolean allowNone) {
        List<String> opts = new ArrayList<>();
        if (allowNone) opts.add("(brak)");
        opts.addAll(Arrays.asList(EFFECTS));
        return rDrop(y, lab, () -> g.get().isEmpty() ? "(brak)" : g.get(), () -> opts, i -> {
            if (allowNone) s.accept(i == 0 ? "" : EFFECTS[i - 1]);
            else s.accept(EFFECTS[i]);
        });
    }

    int typeCards(int x, int y, int w, Ability a) {
        switch (a.type) {
            case "PROJECTILE":
                y = begin(x, y, w, "Pocisk: start i cel");
                y = rVals(y, "Początek", ORIG, ORIG_PL, () -> a.origin, v -> a.origin = v);
                y = rVals(y, "Cel", TARG, TARG_PL, () -> a.target, v -> a.target = v);
                y = particleRow(y, a);
                y = end(y);
                y = begin(x, y, w, "Pocisk: statystyki");
                y = rStep(y, "Obrażenia", () -> a.damage, v -> a.damage = v, 0.5, false);
                y = rStep(y, "Prędkość", () -> a.speed, v -> a.speed = Math.max(0.05, v), 0.1, false);
                y = rStep(y, "Zasięg (bloki)", () -> a.range, v -> a.range = Math.max(1, v), 1, false);
                y = rStep(y, "Promień trafienia", () -> a.hitRadius, v -> a.hitRadius = Math.max(0.2, v), 0.1, false);
                y = rStep(y, "Grawitacja", () -> a.gravity, v -> a.gravity = v, 0.01, false);
                y = rStep(y, "Cząstek na tick", () -> a.count, v -> a.count = (int) clampD(v, 1, 30), 1, true);
                y = rStep(y, "Liczba pocisków", () -> a.shots, v -> a.shots = (int) clampD(v, 1, 16), 1, true);
                y = rStep(y, "Rozrzut (stopnie)", () -> a.spread, v -> a.spread = Math.max(0, v), 1, false);
                y = end(y);
                y = begin(x, y, w, "Po trafieniu");
                y = rStep(y, "Wybuch (moc, 0 = brak)", () -> a.explosion, v -> a.explosion = Math.max(0, v), 0.5, false);
                y = effectRow(y, "Efekt na celu", () -> a.hitEffect, v -> a.hitEffect = v, true);
                y = rStep(y, "Czas efektu (s)", () -> a.hitEffectSec, v -> a.hitEffectSec = (int) Math.max(1, v), 1, true);
                y = rStep(y, "Poziom efektu", () -> a.amplifier, v -> a.amplifier = (int) Math.max(0, v), 1, true);
                y = rStep(y, "Podpalenie (s)", () -> a.hitFire, v -> a.hitFire = (int) Math.max(0, v), 1, true);
                y = rStep(y, "Plama: czas (s)", () -> a.puddleSec, v -> a.puddleSec = Math.max(0, v), 0.5, false);
                y = rStep(y, "Plama: promień", () -> a.puddleRadius, v -> a.puddleRadius = Math.max(0.5, v), 0.5, false);
                y = rStep(y, "Plama: obrażenia/s", () -> a.puddleDmg, v -> a.puddleDmg = Math.max(0, v), 0.5, false);
                y = rInfo(y, "Plama wsiąka: promień maleje do zera.");
                return end(y);
            case "DASH":
                y = begin(x, y, w, "Doskok");
                y = rStep(y, "Siła", () -> a.power, v -> a.power = v, 0.1, false);
                y = particleRow(y, a);
                return end(y);
            case "TELEPORT":
                y = begin(x, y, w, "Teleport");
                y = rStep(y, "Zasięg (bloki)", () -> a.range, v -> a.range = Math.max(2, v), 1, false);
                y = particleRow(y, a);
                return end(y);
            case "HEAL":
            case "LIFESTEAL":
                y = begin(x, y, w, a.type.equals("HEAL") ? "Leczenie" : "Kradzież życia");
                y = rStep(y, "Ilość HP", () -> a.amount, v -> a.amount = v, 0.5, false);
                return end(y);
            case "POTION":
                y = begin(x, y, w, "Efekt mikstury");
                y = rVals(y, "Cel", TARG, TARG_PL, () -> a.target, v -> a.target = v);
                y = effectRow(y, "Efekt", () -> a.effect, v -> a.effect = v, false);
                y = rStep(y, "Czas (s)", () -> a.seconds, v -> a.seconds = (int) Math.max(1, v), 1, true);
                y = rStep(y, "Poziom", () -> a.amplifier, v -> a.amplifier = (int) Math.max(0, v), 1, true);
                y = rStep(y, "Zasięg celu", () -> a.range, v -> a.range = Math.max(1, v), 1, false);
                return end(y);
            case "AOE":
                y = begin(x, y, w, "Obszar (AOE)");
                y = rStep(y, "Obrażenia", () -> a.damage, v -> a.damage = v, 0.5, false);
                y = rStep(y, "Zasięg", () -> a.range, v -> a.range = Math.max(1, v), 0.5, false);
                y = rStep(y, "Odrzut", () -> a.power, v -> a.power = v, 0.1, false);
                y = particleRow(y, a);
                return end(y);
            case "IGNITE":
                y = begin(x, y, w, "Podpalenie celu");
                y = rVals(y, "Cel", TARG, TARG_PL, () -> a.target, v -> a.target = v);
                y = rStep(y, "Czas (s)", () -> a.seconds, v -> a.seconds = (int) Math.max(1, v), 1, true);
                y = rStep(y, "Zasięg celu", () -> a.range, v -> a.range = Math.max(1, v), 1, false);
                return end(y);
            case "LAUNCH":
                y = begin(x, y, w, "Podrzut celu");
                y = rVals(y, "Cel", TARG, TARG_PL, () -> a.target, v -> a.target = v);
                y = rStep(y, "Siła", () -> a.power, v -> a.power = v, 0.1, false);
                y = rStep(y, "Zasięg celu", () -> a.range, v -> a.range = Math.max(1, v), 1, false);
                return end(y);
            case "LIGHTNING":
                y = begin(x, y, w, "Piorun");
                y = rVals(y, "Cel", TARG, TARG_PL, () -> a.target, v -> a.target = v);
                y = rStep(y, "Zasięg", () -> a.range, v -> a.range = Math.max(2, v), 1, false);
                return end(y);
            case "SUMMON":
                y = begin(x, y, w, "Przywołanie mobów");
                y = rStr(y, "Mob (id)", () -> a.entity, v -> a.entity = v.contains(":") ? v : "minecraft:" + v);
                y = rStep(y, "Liczba", () -> a.count, v -> a.count = (int) clampD(v, 1, 20), 1, true);
                y = rStep(y, "Zasięg", () -> a.range, v -> a.range = Math.max(2, v), 1, false);
                return end(y);
            case "MESSAGE":
                y = begin(x, y, w, "Wiadomość (nad paskiem)");
                y = rStr(y, "Tekst", () -> a.text, v -> a.text = v);
                return end(y);
            default:
                y = begin(x, y, w, "Komenda");
                y = rStr(y, "Komenda", () -> a.command, v -> a.command = v);
                y = rInfo(y, "Działa jak komenda gracza (@s, ~ ~ ~), np. summon.");
                return end(y);
        }
    }

    // ===================== zakładka: Komendy =====================
    int cmdRow(int y, String lab, Supplier<String> cmd) {
        add(new Lbl(cx + 10, y + 1, () -> lab, Ui.SUB));
        y += 12;
        int bw = 70;
        add(new CmdText(cx + 10, y, cw - 20 - bw - 4, cmd));
        add(new Btn(cx + cw - 10 - bw, y, bw, 16, () -> "Kopiuj", () -> copy(cmd.get()), null).style(2));
        return y + 24;
    }

    int tabCommands(int x, int y, int w, ItemDef d) {
        y = begin(x, y, w, "Komendy do skopiowania");
        y = cmdRow(y, "Daj przedmiot (z modem)", () -> "/bbgive " + d.id);
        y = cmdRow(y, "Daj przedmiot (czysta komenda /give)", () -> ItemStore.giveCmd(d));
        y = cmdRow(y, "Połóż model w świecie (item_display)", () -> ItemStore.displayCmd(d));
        y = cmdRow(y, "Połóż przedmiot na ziemi (do podniesienia)", () -> ItemStore.groundItemCmd(d));
        y = end(y);
        y = begin(x, y, w, "Paczka zasobów");
        add(new Btn(cx + 10, y, cw - 20, 20, () -> "Eksport + włącz paczkę (odśwież modele)", () -> exportAndEnable(false), null).style(2));
        y += 26;
        add(new Btn(cx + 10, y, cw - 20, 20, () -> "Diagnoza paczki (co nie działa?)", this::diagnose, null));
        y += 26;
        y = rInfo(y, "Eksport sam zapisuje aktualny model z edytora.");
        y = rInfo(y, "Folder: resourcepacks/BB_models (w folderze gry).");
        return end(y);
    }

    // ===================== zakładka: One Piece =====================
    void addDef(ItemDef d) {
        d.id = uniqueId(strip(d.name), null);
        d.cmd = ItemStore.nextCmd();
        ItemStore.defs.add(d);
        selDef = ItemStore.defs.size() - 1;
        selAb = 0;
    }

    void addAnimPreset(int kind) {
        Project.Bone b = selBone != null ? selBone : (!P.bones.isEmpty() ? P.bones.get(0) : null);
        if (b == null) {
            toast("Model nie ma kości - dodaj kość w edytorze (Edit)");
            return;
        }
        Project.Anim a = new Project.Anim();
        Project.BoneAnim ba = a.get(b.name, true);
        if (kind == 0) {
            a.name = "obrót";
            a.length = 4;
            ba.rot.add(key(0, 0, 0, 0, false));
            ba.rot.add(key(4, 0, 360, 0, false));
        } else if (kind == 1) {
            a.name = "unoszenie";
            a.length = 2;
            ba.pos.add(key(0, 0, 0, 0, true));
            ba.pos.add(key(1, 0, 2, 0, true));
            ba.pos.add(key(2, 0, 0, 0, true));
        } else {
            a.name = "pulsowanie";
            a.length = 1.2;
            ba.scl.add(key(0, 1, 1, 1, true));
            ba.scl.add(key(0.6, 1.15, 1.15, 1.15, true));
            ba.scl.add(key(1.2, 1, 1, 1, true));
        }
        a.name = P.anims.stream().anyMatch(x -> x.name.equals(a.name)) ? a.name + P.anims.size() : a.name;
        P.anims.add(a);
        toast("Dodano animację \"" + a.name + "\" (kość: " + b.name + "). Zobacz w trybie Animate.");
    }

    static Project.Key key(double t, double x, double y, double z, boolean smooth) {
        Project.Key k = new Project.Key();
        k.time = t;
        k.v = new double[]{x, y, z};
        k.smooth = smooth;
        return k;
    }

    int tabOnePiece(int x, int y, int w) {
        y = begin(x, y, w, "Owoce Diabła (dodają gotowy przedmiot z mocami)");
        for (int i = 0; i < OnePiece.FRUITS.length; i++) {
            final int ii = i;
            add(new Lbl(cx + 10, y + 4, () -> OnePiece.FRUITS[ii], Ui.TEXT));
            add(new Btn(cx + cw - 90, y, 80, 16, () -> "+ Dodaj", () -> {
                addDef(OnePiece.fruit(ii));
                toast("Dodano: " + strip(OnePiece.fruit(ii).name) + " (edytuj w Ogólne / Moce)");
                needRebuild = true;
            }, null).style(2));
            y += 22;
        }
        add(new Btn(cx + 10, y, cw - 20, 18, () -> "Dodaj wszystkie owoce", () -> {
            for (int i = 0; i < OnePiece.FRUITS.length; i++) addDef(OnePiece.fruit(i));
            toast("Dodano " + OnePiece.FRUITS.length + " owoców");
            needRebuild = true;
        }, null));
        y += 24;
        y = end(y);
        y = begin(x, y, w, "Moce (Haki, Rokushiki) - dodaj do zaznaczonego przedmiotu");
        y = rDrop(y, "Dodaj moc", () -> "wybierz...", () -> Arrays.asList(OnePiece.POWERS), i -> {
            ItemDef d = def();
            if (d == null) {
                toast("Najpierw zaznacz lub dodaj przedmiot");
                return;
            }
            d.abilities.add(OnePiece.power(i));
            selAb = d.abilities.size() - 1;
            toast("Dodano moc: " + OnePiece.POWERS[i] + " (zakładka Moce)");
        });
        y = end(y);
        y = begin(x, y, w, "Animacje modelu (szablony)");
        int bw = (cw - 28) / 3;
        String[] an = {"Obrót", "Unoszenie", "Pulsowanie"};
        for (int i = 0; i < 3; i++) {
            final int ii = i;
            add(new Btn(cx + 10 + i * (bw + 4), y, bw, 18, () -> an[ii], () -> addAnimPreset(ii), null));
        }
        y += 24;
        y = rInfo(y, "Animacje widać w edytorze (Animate). W grze modele przedmiotów się nie animują.");
        return end(y);
    }

    // ===================== zakładka: Generator =====================
    void generate(int n) {
        List<String> models = genModels ? models() : new ArrayList<>();
        for (int i = 0; i < n; i++) addDef(ItemGenerator.generate(genPrompt, genPower, genStyle, models, RND));
        toast("Wygenerowano " + n + " przedmiotów. Razem w bibliotece: " + ItemStore.defs.size());
        needRebuild = true;
    }

    int tabGenerator(int x, int y, int w) {
        y = begin(x, y, w, "Generator przedmiotów (bez limitu, działa lokalnie)");
        y = rStr(y, "Opis (np. ognisty miecz)", () -> genPrompt, v -> genPrompt = v);
        y = rStep(y, "Poziom mocy (1-5)", () -> genPower, v -> genPower = (int) clampD(v, 1, 5), 1, true);
        y = rDrop(y, "Żywioł / styl", () -> genStyle, () -> Arrays.asList(ItemGenerator.STYLES), i -> genStyle = ItemGenerator.STYLES[i]);
        y = rTog(y, "Losowy model z zapisanych", () -> genModels, v -> genModels = v);
        int bw = (cw - 32) / 4;
        int[] counts = {1, 5, 20, 50};
        for (int i = 0; i < 4; i++) {
            final int n = counts[i];
            add(new Btn(cx + 10 + i * (bw + 4), y, bw, 20, () -> "Generuj " + n, () -> generate(n), null).style(2));
        }
        y += 26;
        y = rInfo(y, "Rozpoznaje słowa: ogień, woda, lód, piorun, ciemność, światło, natura, krew, miecz, owoc...");
        y = rInfo(y, "Używa gotowych umiejętności moda i Twoich zapisanych modeli. Wynik edytujesz w zakładkach.");
        y = rInfo(y, "To generator oparty na regułach (nie jest połączony z zewnętrznym AI).");
        return end(y);
    }

    // ===================== zakładka: Serwer =====================
    int tabServer(int x, int y, int w) {
        y = begin(x, y, w, "Uprawnienia i dziennik (komendy w grze)");
        y = cmdRow(y, "Daj graczowi prawo do /bbgive", () -> "/bbperm give Nick bb.give");
        y = cmdRow(y, "Zabierz graczowi używanie przedmiotów", () -> "/bbperm deny Nick bb.use");
        y = cmdRow(y, "Prawo dla wszystkich (domyślne)", () -> "/bbperm default add bb.use");
        y = cmdRow(y, "Zobacz co robią gracze (ostatnie 20)", () -> "/bblog 20");
        y = rInfo(y, "Node'y: bb.use (moce, domyślnie dla wszystkich), bb.give, bb.log, bb.admin, bb.*");
        y = rInfo(y, "Operatorzy (poziom 3+) mają wszystko. Własna permisja per przedmiot: zakładka Ogólne.");
        y = end(y);
        y = begin(x, y, w, "Paczka zasobów dla serwera (gracze pobiorą ją sami)");
        add(new Btn(cx + 10, y, cw - 20, 20, () -> "Eksport ZIP dla serwera + SHA-1", () -> {
            try {
                ProjectIO.saveModel(P);
                ItemStore.save();
                ProjectIO.exportAll(ItemStore.defs);
                lastSha = ProjectIO.exportServerZip();
                toast("Zapisano resourcepacks/BB_models_server.zip\nSHA-1: " + lastSha, 15000);
            } catch (Exception e) {
                toast("Błąd ZIP: " + e, 10000);
            }
        }, null).style(2));
        y += 26;
        add(new Btn(cx + 10, y, cw - 20, 20, () -> "Kopiuj linie do server.properties", () -> {
            if (lastSha.isEmpty()) {
                toast("Najpierw zrób Eksport ZIP");
                return;
            }
            copy("resource-pack=WKLEJ_LINK_DO_ZIP\nresource-pack-sha1=" + lastSha + "\nrequire-resource-pack=true");
        }, null));
        y += 26;
        y = rInfo(y, "1) Wgraj ZIP na hosting z linkiem bezpośrednim. 2) Wklej link w server.properties.");
        y = rInfo(y, "Na serwer: ten sam jar w mods + blockbench/items.json (+ permissions.json).");
        return end(y);
    }

    // ===================== render =====================
    @Override
    public void render(DrawContext c, int mx, int my, float delta) {
        if (needRebuild) rebuild();
        c.fill(0, 0, width, height, Ui.BG);
        c.fill(0, TOP, sideX() + sideW() + 6, height, Ui.PANEL);
        c.fill(sideX() + sideW() + 5, TOP, sideX() + sideW() + 6, height, Ui.LINE);
        Ui.header(c, width, TOP);

        for (int i = 0; i < sideFrom; i++) ws.get(i).draw(c, mx, my);

        drawRegion(c, mx, my, sideFrom, contentFrom, sideX() - 2, sideW() + 4, sideScroll);
        drawRegion(c, mx, my, contentFrom, ws.size(), contX() - 2, contW() + 4, contScroll);

        drawToast(c);
        drawLayers(c, mx, my);
    }

    void drawRegion(DrawContext c, int mx, int my, int from, int to, int rx, int rw, int scroll) {
        c.enableScissor(rx, regTop(), rx + rw, regBottom());
        c.getMatrices().push();
        c.getMatrices().translate(0f, (float) -scroll, 0f);
        boolean inside = mx >= rx && mx < rx + rw && my >= regTop() && my < regBottom();
        for (int i = from; i < to; i++) ws.get(i).draw(c, inside ? mx : -9999, inside ? my + scroll : -9999);
        c.getMatrices().pop();
        c.disableScissor();
    }

    // ===================== wejście =====================
    int regionAt(int mx, int my) {
        if (my < regTop() || my >= regBottom()) return 0;
        if (mx >= sideX() - 2 && mx < sideX() + sideW() + 2) return 1;
        if (mx >= contX() - 2 && mx < contX() + contW() + 2) return 2;
        return 0;
    }

    @Override
    public boolean mouseClicked(double dmx, double dmy, int btn) {
        int mx = (int) dmx, my = (int) dmy;
        if (layerClick(mx, my)) return true;
        W prev = focus, hit = null;
        int hitRegion = 0;
        for (int i = ws.size() - 1; i >= 0 && hit == null; i--) {
            W w = ws.get(i);
            int reg = i >= contentFrom ? 2 : i >= sideFrom ? 1 : 0;
            int sc = reg == 2 ? contScroll : reg == 1 ? sideScroll : 0;
            if (reg != 0 && regionAt(mx, my) != reg) continue;
            if (w.in(mx, my + sc) && w.click(mx, my + sc, btn)) {
                hit = w;
                hitRegion = reg;
            }
        }
        if (prev != null && prev != hit) {
            prev.blur();
            if (focus == prev) focus = null;
        }
        if (hit != null) {
            active = hit;
            activeRegion = hitRegion;
            scrollRegion = 0;
            return true;
        }
        scrollRegion = regionAt(mx, my);
        lastDragY = my;
        return true;
    }

    @Override
    public boolean mouseDragged(double dmx, double dmy, int btn, double ddx, double ddy) {
        int my = (int) dmy;
        if (active != null) {
            int sc = activeRegion == 2 ? contScroll : activeRegion == 1 ? sideScroll : 0;
            active.drag((int) dmx, my + sc);
            return true;
        }
        if (scrollRegion == 1) sideScroll -= my - lastDragY;
        else if (scrollRegion == 2) contScroll -= my - lastDragY;
        lastDragY = my;
        clampScroll();
        return true;
    }

    @Override
    public boolean mouseReleased(double dmx, double dmy, int btn) {
        if (active != null) {
            active.release();
            active = null;
        }
        scrollRegion = 0;
        return true;
    }

    @Override
    public boolean mouseScrolled(double dmx, double dmy, double hAmount, double vAmount) {
        int mx = (int) dmx, my = (int) dmy;
        if (popL != null) {
            popScroll = clampI(popScroll - (int) Math.signum(vAmount), 0, Math.max(0, popL.size() - popRows()));
            return true;
        }
        int r = regionAt(mx, my);
        if (r == 1) sideScroll -= (int) (vAmount * 24);
        else if (r == 2) contScroll -= (int) (vAmount * 24);
        clampScroll();
        return true;
    }

    @Override
    public boolean keyPressed(int key, int sc, int mod) {
        if (popL != null) {
            if (key == GLFW.GLFW_KEY_ESCAPE) popL = null;
            return true;
        }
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
