package pl.bbingame;

import com.google.gson.*;
import net.fabricmc.loader.api.FabricLoader;
import pl.bbingame.Project.*;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.security.MessageDigest;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Zapis/odczyt .bbmodel (kompatybilny z Blockbench), PNG i eksport paczki zasobów 1.21.4. */
public final class ProjectIO {
    static final Gson GSON = new Gson();
    static final String[] FACE = {"north", "east", "south", "west", "up", "down"};
    static final String[] CH = {"rotation", "position", "scale"};

    private ProjectIO() {}

    // ===================== ścieżki =====================

    public static Path dir() {
        Path d = FabricLoader.getInstance().getGameDir().resolve("blockbench");
        try {
            Files.createDirectories(d);
        } catch (IOException ignored) {
        }
        return d;
    }

    public static Path packDir() {
        return FabricLoader.getInstance().getGameDir().resolve("resourcepacks").resolve("BB_models");
    }

    /** Nazwy modeli faktycznie zapisanych w paczce (assets/bb/models/item/*.json). */
    public static List<String> exportedIds() {
        List<String> r = new ArrayList<>();
        try (Stream<Path> st = Files.list(packDir().resolve("assets/bb/models/item"))) {
            st.forEach(f -> {
                String n = f.getFileName().toString();
                if (n.endsWith(".json")) r.add(n.substring(0, n.length() - 5));
            });
        } catch (Exception ignored) {
        }
        Collections.sort(r);
        return r;
    }

    public static String safe(String s) {
        String r = s == null ? "" : s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_]", "_");
        return r.isEmpty() ? "model" : r;
    }

    public static List<Path> list(String ext) {
        List<Path> r = new ArrayList<>();
        try (Stream<Path> st = Files.list(dir())) {
            st.filter(p -> p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(ext)).sorted().forEach(r::add);
        } catch (IOException ignored) {
        }
        return r;
    }

    // ===================== pomocnicze JSON =====================

    static JsonArray arr(double... v) {
        JsonArray a = new JsonArray();
        for (double d : v) a.add(d);
        return a;
    }

    static double num(JsonElement e, double def) {
        try {
            if (e == null || e.isJsonNull()) return def;
            if (e.isJsonPrimitive()) {
                JsonPrimitive p = e.getAsJsonPrimitive();
                if (p.isNumber()) return p.getAsDouble();
                String s = p.getAsString().trim();
                if (s.isEmpty()) return def;
                return Double.parseDouble(s);
            }
        } catch (Exception ignored) {
        }
        return def;
    }

    static double[] readArr(JsonElement e, int n, double def) {
        double[] r = new double[n];
        Arrays.fill(r, def);
        if (e != null && e.isJsonArray()) {
            JsonArray a = e.getAsJsonArray();
            for (int i = 0; i < Math.min(n, a.size()); i++) r[i] = num(a.get(i), def);
        }
        return r;
    }

    static String str(JsonElement e, String d) {
        try {
            if (e != null && !e.isJsonNull()) return e.getAsString();
        } catch (Exception ignored) {
        }
        return d;
    }

    static String uid(String s) {
        return UUID.nameUUIDFromBytes(s.getBytes(StandardCharsets.UTF_8)).toString();
    }

    static String cuid(Cube c) {
        return uid("c:" + c.name);
    }

    static String buid(Bone b) {
        return uid("b:" + b.name);
    }

    // ===================== PNG =====================

    public static byte[] png(Project p) {
        try {
            BufferedImage img = new BufferedImage(p.tw, p.th, BufferedImage.TYPE_INT_ARGB);
            img.setRGB(0, 0, p.tw, p.th, p.px, 0, p.tw);
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            ImageIO.write(img, "png", bo);
            return bo.toByteArray();
        } catch (IOException e) {
            return new byte[0];
        }
    }

    /** Eksport do gry: pusta (przezroczysta) tekstura dostaje kolor, żeby model nie był niewidoczny. */
    public static byte[] pngExport(Project p) {
        Project q = new Project();
        q.tw = p.tw;
        q.th = p.th;
        q.px = p.px.clone();
        boolean any = false;
        for (int v : q.px) {
            if ((v >>> 24) != 0) {
                any = true;
                break;
            }
        }
        if (!any) {
            for (Cube c : p.cubes) {
                for (int f = 0; f < 6; f++) {
                    double[] uv = c.faceUv(f);
                    int x0 = (int) Math.floor(Math.min(uv[0], uv[2])), x1 = (int) Math.ceil(Math.max(uv[0], uv[2]));
                    int y0 = (int) Math.floor(Math.min(uv[1], uv[3])), y1 = (int) Math.ceil(Math.max(uv[1], uv[3]));
                    for (int y = y0; y < y1; y++)
                        for (int x = x0; x < x1; x++)
                            if (x >= 0 && y >= 0 && x < q.tw && y < q.th && q.get(x, y) == 0) q.set(x, y, Project.EMPTY);
                }
            }
        }
        return png(q);
    }

    static void setImage(Project p, BufferedImage img) {
        p.tw = img.getWidth();
        p.th = img.getHeight();
        p.px = new int[p.tw * p.th];
        img.getRGB(0, 0, p.tw, p.th, p.px, 0, p.tw);
    }

    public static void loadPng(Project p, Path f) throws IOException {
        BufferedImage img = ImageIO.read(f.toFile());
        if (img == null) throw new IOException("To nie jest obraz PNG");
        setImage(p, img);
    }

    public static Path savePng(Project p) throws IOException {
        Path f = dir().resolve(safe(p.name) + ".png");
        Files.write(f, png(p));
        return f;
    }

    // ===================== .bbmodel: zapis =====================

    public static String toJson(Project p) {
        return GSON.toJson(tree(p));
    }

    public static Path saveModel(Project p) throws IOException {
        Path f = dir().resolve(safe(p.name) + ".bbmodel");
        Files.writeString(f, toJson(p));
        return f;
    }

    public static void autosave(Project p) {
        try {
            Files.writeString(dir().resolve("autosave.bbmodel"), toJson(p));
        } catch (Exception ignored) {
        }
    }

    public static Project loadAutosave() {
        try {
            Path f = dir().resolve("autosave.bbmodel");
            if (Files.exists(f)) return fromJson(Files.readString(f));
        } catch (Exception ignored) {
        }
        return null;
    }

    static JsonObject tree(Project p) {
        JsonObject o = new JsonObject();
        JsonObject meta = new JsonObject();
        meta.addProperty("format_version", "4.10");
        meta.addProperty("model_format", "free");
        meta.addProperty("box_uv", false);
        o.add("meta", meta);
        o.addProperty("name", p.name);
        JsonObject res = new JsonObject();
        res.addProperty("width", p.tw);
        res.addProperty("height", p.th);
        o.add("resolution", res);

        JsonArray els = new JsonArray();
        for (Cube c : p.cubes) els.add(cubeJson(c));
        o.add("elements", els);

        JsonArray out = new JsonArray();
        for (Cube c : p.cubes) if (c.bone == null || p.bone(c.bone) == null) out.add(cuid(c));
        for (Bone b : p.bones) if (b.parent == null || p.bone(b.parent) == null) out.add(boneJson(p, b, 0));
        o.add("outliner", out);

        JsonArray texs = new JsonArray();
        JsonObject t = new JsonObject();
        t.addProperty("name", "texture.png");
        t.addProperty("id", "0");
        t.addProperty("mode", "bitmap");
        t.addProperty("visible", true);
        t.addProperty("saved", true);
        t.addProperty("uuid", uid("tex"));
        t.addProperty("source", "data:image/png;base64," + Base64.getEncoder().encodeToString(png(p)));
        texs.add(t);
        o.add("textures", texs);

        JsonObject disp = new JsonObject();
        for (String s : Project.SLOTS) {
            Disp d = p.disp.get(s);
            if (d == null) continue;
            JsonObject e = new JsonObject();
            e.add("rotation", arr(d.rot));
            e.add("translation", arr(d.tr));
            e.add("scale", arr(d.sc));
            disp.add(s, e);
        }
        o.add("display", disp);

        JsonArray anims = new JsonArray();
        for (Anim a : p.anims) {
            JsonObject ao = new JsonObject();
            ao.addProperty("uuid", uid("a:" + a.name));
            ao.addProperty("name", a.name);
            ao.addProperty("loop", a.loop ? "loop" : "once");
            ao.addProperty("override", false);
            ao.addProperty("length", a.length);
            ao.addProperty("snapping", 20);
            JsonObject animators = new JsonObject();
            for (Map.Entry<String, BoneAnim> en : a.bones.entrySet()) {
                Bone b = p.bone(en.getKey());
                if (b == null) continue;
                JsonObject an = new JsonObject();
                an.addProperty("name", b.name);
                an.addProperty("type", "bone");
                JsonArray kfs = new JsonArray();
                for (int ch = 0; ch < 3; ch++) {
                    for (Key k : en.getValue().ch(ch)) {
                        JsonObject ko = new JsonObject();
                        ko.addProperty("channel", CH[ch]);
                        JsonArray dps = new JsonArray();
                        JsonObject dp = new JsonObject();
                        dp.addProperty("x", k.v[0]);
                        dp.addProperty("y", k.v[1]);
                        dp.addProperty("z", k.v[2]);
                        dps.add(dp);
                        ko.add("data_points", dps);
                        ko.addProperty("uuid", uid("k:" + a.name + b.name + ch + k.time));
                        ko.addProperty("time", k.time);
                        ko.addProperty("color", -1);
                        ko.addProperty("interpolation", k.smooth ? "catmullrom" : "linear");
                        kfs.add(ko);
                    }
                }
                an.add("keyframes", kfs);
                animators.add(buid(b), an);
            }
            ao.add("animators", animators);
            anims.add(ao);
        }
        o.add("animations", anims);
        return o;
    }

    static JsonObject cubeJson(Cube c) {
        JsonObject e = new JsonObject();
        e.addProperty("name", c.name);
        e.addProperty("box_uv", c.boxUv);
        e.addProperty("rescale", false);
        e.addProperty("locked", false);
        e.addProperty("visibility", c.visible);
        e.add("from", arr(c.from));
        e.add("to", arr(c.to));
        e.addProperty("autouv", 0);
        e.addProperty("color", 0);
        e.addProperty("inflate", c.inflate);
        e.add("origin", arr(c.origin));
        e.add("rotation", arr(c.rot));
        e.add("uv_offset", arr(c.uv));
        JsonObject faces = new JsonObject();
        for (int f = 0; f < 6; f++) {
            double[] uv = c.faceUv(f);
            JsonObject fo = new JsonObject();
            fo.add("uv", arr(uv));
            fo.addProperty("texture", 0);
            faces.add(FACE[f], fo);
        }
        e.add("faces", faces);
        e.addProperty("type", "cube");
        e.addProperty("uuid", cuid(c));
        return e;
    }

    static JsonObject boneJson(Project p, Bone b, int depth) {
        JsonObject g = new JsonObject();
        g.addProperty("name", b.name);
        g.add("origin", arr(b.origin));
        g.add("rotation", arr(b.rot));
        g.addProperty("color", 0);
        g.addProperty("uuid", buid(b));
        g.addProperty("export", true);
        g.addProperty("isOpen", true);
        g.addProperty("visibility", b.visible);
        JsonArray ch = new JsonArray();
        if (depth < 32) for (Bone c : p.children(b)) ch.add(boneJson(p, c, depth + 1));
        for (Cube c : p.cubes) if (b.name.equals(c.bone)) ch.add(cuid(c));
        g.add("children", ch);
        return g;
    }

    // ===================== .bbmodel: odczyt =====================

    public static Project fromJson(String s) {
        JsonObject o = JsonParser.parseString(s).getAsJsonObject();
        Project p = new Project();
        p.name = str(o.get("name"), "model");

        if (o.has("resolution") && o.get("resolution").isJsonObject()) {
            JsonObject r = o.getAsJsonObject("resolution");
            p.tw = Math.max(1, (int) num(r.get("width"), 64));
            p.th = Math.max(1, (int) num(r.get("height"), 64));
            p.px = new int[p.tw * p.th];
            Arrays.fill(p.px, Project.EMPTY);
        }
        if (o.has("textures") && o.get("textures").isJsonArray()) {
            for (JsonElement te : o.getAsJsonArray("textures")) {
                if (!te.isJsonObject()) continue;
                String src = str(te.getAsJsonObject().get("source"), null);
                if (src == null) continue;
                int i = src.indexOf("base64,");
                if (i < 0) continue;
                try {
                    byte[] data = Base64.getDecoder().decode(src.substring(i + 7));
                    BufferedImage img = ImageIO.read(new ByteArrayInputStream(data));
                    if (img != null) {
                        setImage(p, img);
                        break;
                    }
                } catch (Exception ignored) {
                }
            }
        }

        Map<String, Cube> byUuid = new HashMap<>();
        if (o.has("elements")) {
            for (JsonElement el : o.getAsJsonArray("elements")) {
                if (!el.isJsonObject()) continue;
                JsonObject e = el.getAsJsonObject();
                if (!str(e.get("type"), "cube").equals("cube")) continue;
                Cube c = new Cube();
                c.name = p.unique(str(e.get("name"), "kostka"), null);
                c.from = readArr(e.get("from"), 3, 0);
                c.to = readArr(e.get("to"), 3, 0);
                c.origin = readArr(e.get("origin"), 3, 0);
                c.rot = readArr(e.get("rotation"), 3, 0);
                c.inflate = num(e.get("inflate"), 0);
                c.boxUv = e.has("box_uv") && e.get("box_uv").isJsonPrimitive() && e.get("box_uv").getAsBoolean();
                c.uv = readArr(e.get("uv_offset"), 2, 0);
                if (e.has("faces") && e.get("faces").isJsonObject()) {
                    JsonObject fs = e.getAsJsonObject("faces");
                    for (int f = 0; f < 6; f++) {
                        if (fs.has(FACE[f]) && fs.get(FACE[f]).isJsonObject()) {
                            JsonObject fo = fs.getAsJsonObject(FACE[f]);
                            if (fo.has("uv")) c.fuv[f] = readArr(fo.get("uv"), 4, 0);
                        }
                    }
                }
                c.visible = !e.has("visibility") || !e.get("visibility").isJsonPrimitive() || e.get("visibility").getAsBoolean();
                p.cubes.add(c);
                if (e.has("uuid")) byUuid.put(str(e.get("uuid"), ""), c);
            }
        }

        Map<String, String> boneByUuid = new HashMap<>();
        if (o.has("outliner") && o.get("outliner").isJsonArray())
            readOutliner(o.getAsJsonArray("outliner"), null, p, byUuid, boneByUuid, 0);

        if (o.has("display") && o.get("display").isJsonObject()) {
            JsonObject d = o.getAsJsonObject("display");
            for (String slot : Project.SLOTS) {
                if (d.has(slot) && d.get(slot).isJsonObject()) {
                    JsonObject e = d.getAsJsonObject(slot);
                    Disp x = new Disp();
                    x.rot = readArr(e.get("rotation"), 3, 0);
                    x.tr = readArr(e.get("translation"), 3, 0);
                    x.sc = readArr(e.get("scale"), 3, 1);
                    p.disp.put(slot, x);
                }
            }
        }

        if (o.has("animations") && o.get("animations").isJsonArray()) {
            for (JsonElement ae : o.getAsJsonArray("animations")) {
                if (!ae.isJsonObject()) continue;
                JsonObject ao = ae.getAsJsonObject();
                Anim a = new Anim();
                a.name = str(ao.get("name"), "animacja");
                a.length = Math.max(0.05, num(ao.get("length"), 1));
                a.loop = !str(ao.get("loop"), "loop").equals("once");
                if (ao.has("animators") && ao.get("animators").isJsonObject()) {
                    for (Map.Entry<String, JsonElement> en : ao.getAsJsonObject("animators").entrySet()) {
                        if (!en.getValue().isJsonObject()) continue;
                        JsonObject an = en.getValue().getAsJsonObject();
                        String bn = boneByUuid.getOrDefault(en.getKey(), str(an.get("name"), ""));
                        if (p.bone(bn) == null) continue;
                        if (!an.has("keyframes") || !an.get("keyframes").isJsonArray()) continue;
                        BoneAnim ba = a.get(bn, true);
                        for (JsonElement ke : an.getAsJsonArray("keyframes")) {
                            if (!ke.isJsonObject()) continue;
                            JsonObject ko = ke.getAsJsonObject();
                            String chn = str(ko.get("channel"), "");
                            int ch = chn.equals("rotation") ? 0 : chn.equals("position") ? 1 : chn.equals("scale") ? 2 : -1;
                            if (ch < 0) continue;
                            Key k = new Key();
                            k.time = num(ko.get("time"), 0);
                            double def = ch == 2 ? 1 : 0;
                            if (ko.has("data_points") && ko.get("data_points").isJsonArray() && ko.getAsJsonArray("data_points").size() > 0
                                    && ko.getAsJsonArray("data_points").get(0).isJsonObject()) {
                                JsonObject dp = ko.getAsJsonArray("data_points").get(0).getAsJsonObject();
                                k.v = new double[]{num(dp.get("x"), def), num(dp.get("y"), def), num(dp.get("z"), def)};
                            } else {
                                k.v = new double[]{def, def, def};
                            }
                            k.smooth = str(ko.get("interpolation"), "linear").equals("catmullrom");
                            ba.ch(ch).add(k);
                        }
                        for (int ch = 0; ch < 3; ch++) ba.ch(ch).sort(Comparator.comparingDouble(q -> q.time));
                    }
                }
                p.anims.add(a);
            }
        }
        return p;
    }

    static void readOutliner(JsonArray arr, String parent, Project p, Map<String, Cube> byUuid,
                             Map<String, String> boneByUuid, int depth) {
        if (depth > 32) return;
        for (JsonElement e : arr) {
            if (e.isJsonPrimitive()) {
                Cube c = byUuid.get(e.getAsString());
                if (c != null) c.bone = parent;
            } else if (e.isJsonObject()) {
                JsonObject g = e.getAsJsonObject();
                Bone b = new Bone();
                b.name = p.unique(str(g.get("name"), "kość"), null);
                b.parent = parent;
                b.origin = readArr(g.get("origin"), 3, 0);
                b.rot = readArr(g.get("rotation"), 3, 0);
                b.visible = !g.has("visibility") || !g.get("visibility").isJsonPrimitive() || g.get("visibility").getAsBoolean();
                p.bones.add(b);
                if (g.has("uuid")) boneByUuid.put(str(g.get("uuid"), ""), b.name);
                if (g.has("children") && g.get("children").isJsonArray())
                    readOutliner(g.getAsJsonArray("children"), b.name, p, byUuid, boneByUuid, depth + 1);
            }
        }
    }

    // ===================== eksport: paczka zasobów 1.21.4 =====================

    /**
     * Tworzy resourcepacks/BB_models: każdy zapisany .bbmodel jako model "bb:<nazwa>" (item_model),
     * a dla przedmiotów z biblioteki nadpisuje assets/minecraft/items/<baza>.json (custom_model_data).
     */
    public static List<String> exportAll(List<ItemStore.ItemDef> defs) throws IOException {
        Path root = packDir();
        Path models = root.resolve("assets/bb/models/item");
        Path items = root.resolve("assets/bb/items");
        Path tex = root.resolve("assets/bb/textures/item");
        Path mcItems = root.resolve("assets/minecraft/items");
        Files.createDirectories(models);
        Files.createDirectories(items);
        Files.createDirectories(tex);
        Files.createDirectories(mcItems);
        Files.writeString(root.resolve("pack.mcmeta"),
                "{\"pack\":{\"pack_format\":46,\"description\":\"Blockbench In-Game\"}}");
        List<String> ids = new ArrayList<>();
        for (Path f : list(".bbmodel")) {
            String stem = f.getFileName().toString();
            stem = stem.substring(0, stem.length() - 8);
            if (stem.equals("autosave")) continue;
            Project p;
            try {
                p = fromJson(Files.readString(f));
            } catch (Exception e) {
                continue;
            }
            String id = safe(stem);
            Files.write(tex.resolve(id + ".png"), pngExport(p));
            Files.writeString(models.resolve(id + ".json"), GSON.toJson(javaModel(p, id)));
            Files.writeString(items.resolve(id + ".json"),
                    "{\"model\":{\"type\":\"minecraft:model\",\"model\":\"bb:item/" + id + "\"}}");
            ids.add(id);
        }
        Map<String, List<ItemStore.ItemDef>> byBase = new LinkedHashMap<>();
        for (ItemStore.ItemDef d : defs) {
            if (d.base != null && d.base.startsWith("minecraft:")) byBase.computeIfAbsent(d.base.substring(10), k -> new ArrayList<>()).add(d);
        }
        for (Map.Entry<String, List<ItemStore.ItemDef>> en : byBase.entrySet()) {
            String name = en.getKey();
            List<ItemStore.ItemDef> l = new ArrayList<>(en.getValue());
            l.sort(Comparator.comparingInt(d -> d.cmd));
            JsonObject model = new JsonObject();
            model.addProperty("type", "minecraft:range_dispatch");
            model.addProperty("property", "minecraft:custom_model_data");
            model.addProperty("index", 0);
            JsonArray entries = new JsonArray();
            for (ItemStore.ItemDef d : l) {
                JsonObject e = new JsonObject();
                e.addProperty("threshold", d.cmd);
                JsonObject m = new JsonObject();
                m.addProperty("type", "minecraft:model");
                m.addProperty("model", (d.model == null || d.model.isEmpty()) ? "minecraft:item/" + name : "bb:item/" + d.model);
                e.add("model", m);
                entries.add(e);
            }
            model.add("entries", entries);
            JsonObject fb = new JsonObject();
            fb.addProperty("type", "minecraft:model");
            fb.addProperty("model", "minecraft:item/" + name);
            model.add("fallback", fb);
            JsonObject top = new JsonObject();
            top.add("model", model);
            Files.writeString(mcItems.resolve(name + ".json"), GSON.toJson(top));
        }
        return ids;
    }

    /** Pakuje paczkę do resourcepacks/BB_models_server.zip i zwraca SHA-1 (do server.properties). */
    public static String exportServerZip() throws Exception {
        Path root = packDir();
        Path zip = root.getParent().resolve("BB_models_server.zip");
        List<Path> files;
        try (Stream<Path> st = Files.walk(root)) {
            files = st.filter(Files::isRegularFile).sorted().collect(Collectors.toList());
        }
        try (ZipOutputStream zo = new ZipOutputStream(Files.newOutputStream(zip))) {
            for (Path f : files) {
                zo.putNextEntry(new ZipEntry(root.relativize(f).toString().replace('\\', '/')));
                Files.copy(f, zo);
                zo.closeEntry();
            }
        }
        byte[] h = MessageDigest.getInstance("SHA-1").digest(Files.readAllBytes(zip));
        StringBuilder sb = new StringBuilder();
        for (byte b : h) sb.append(String.format("%02x", b));
        return sb.toString();
    }

    static double cl(double v) {
        return Math.max(-16, Math.min(32, v));
    }

    static JsonObject javaModel(Project p, String id) {
        JsonObject m = new JsonObject();
        m.addProperty("credit", "Blockbench In-Game");
        JsonObject tx = new JsonObject();
        tx.addProperty("0", "bb:item/" + id);
        tx.addProperty("particle", "bb:item/" + id);
        m.add("textures", tx);
        JsonArray els = new JsonArray();
        for (Cube c : p.cubes) {
            if (!p.visible(c)) continue;
            JsonObject e = new JsonObject();
            e.addProperty("name", c.name);
            double[] lo = c.lo(), hi = c.hi();
            e.add("from", arr(cl(lo[0] - c.inflate), cl(lo[1] - c.inflate), cl(lo[2] - c.inflate)));
            e.add("to", arr(cl(hi[0] + c.inflate), cl(hi[1] + c.inflate), cl(hi[2] + c.inflate)));
            int ax = -1;
            double ang = 0;
            for (int i = 0; i < 3; i++) {
                if (Math.abs(c.rot[i]) > Math.abs(ang)) {
                    ax = i;
                    ang = c.rot[i];
                }
            }
            ang = Math.max(-45, Math.min(45, Math.round(ang / 22.5) * 22.5));
            if (ax >= 0 && Math.abs(ang) > 1e-6) {
                JsonObject r = new JsonObject();
                r.addProperty("angle", ang);
                r.addProperty("axis", ax == 0 ? "x" : ax == 1 ? "y" : "z");
                r.add("origin", arr(c.origin));
                e.add("rotation", r);
            }
            JsonObject faces = new JsonObject();
            for (int f = 0; f < 6; f++) {
                double[] uv = c.faceUv(f);
                JsonObject fo = new JsonObject();
                fo.add("uv", arr(uv[0] * 16 / p.tw, uv[1] * 16 / p.th, uv[2] * 16 / p.tw, uv[3] * 16 / p.th));
                fo.addProperty("texture", "#0");
                faces.add(FACE[f], fo);
            }
            e.add("faces", faces);
            els.add(e);
        }
        m.add("elements", els);
        JsonObject disp = new JsonObject();
        for (String s : Project.SLOTS) {
            Disp d = p.disp.get(s);
            if (d == null) continue;
            double[] tr = d.tr.clone(), sc = d.sc.clone();
            for (int i = 0; i < 3; i++) {
                tr[i] = Math.max(-80, Math.min(80, tr[i]));
                sc[i] = Math.max(-4, Math.min(4, sc[i]));
            }
            JsonObject e = new JsonObject();
            e.add("rotation", arr(d.rot));
            e.add("translation", arr(tr));
            e.add("scale", arr(sc));
            disp.add(s, e);
        }
        m.add("display", disp);
        return m;
    }
}
