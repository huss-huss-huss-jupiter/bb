package pl.bbingame;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/** Uprawnienia moda (plik blockbench/permissions.json). Operatorzy (poziom 3+) mają wszystko. */
public final class PermStore {
    private PermStore() {}

    static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public static final class Entry {
        public String name = "";
        public List<String> allow = new ArrayList<>();
        public List<String> deny = new ArrayList<>();
    }

    public static final class Data {
        public List<String> defaults = new ArrayList<>(List.of("bb.use"));
        public Map<String, Entry> players = new LinkedHashMap<>();
    }

    static Data data = new Data();
    static boolean loaded;

    static Path file() {
        return ProjectIO.dir().resolve("permissions.json");
    }

    public static synchronized void ensure() {
        if (loaded) return;
        loaded = true;
        load();
    }

    public static synchronized void load() {
        try {
            Path f = file();
            if (Files.exists(f)) {
                Data d = GSON.fromJson(Files.readString(f), Data.class);
                if (d != null) data = d;
            } else {
                save();
            }
        } catch (Exception ignored) {
        }
        if (data.defaults == null) data.defaults = new ArrayList<>();
        if (data.players == null) data.players = new LinkedHashMap<>();
        for (Entry e : data.players.values()) {
            if (e.allow == null) e.allow = new ArrayList<>();
            if (e.deny == null) e.deny = new ArrayList<>();
        }
    }

    public static synchronized void save() {
        try {
            Files.writeString(file(), GSON.toJson(data));
        } catch (Exception ignored) {
        }
    }

    static boolean match(List<String> nodes, String node) {
        for (String n : nodes) {
            if (n.equals(node) || n.equals("*")) return true;
            if (n.endsWith(".*") && node.startsWith(n.substring(0, n.length() - 1))) return true;
        }
        return false;
    }

    public static synchronized boolean has(UUID id, boolean admin, String node) {
        ensure();
        if (admin) return true;
        Entry e = data.players.get(id.toString());
        if (e != null && match(e.deny, node)) return false;
        if (e != null && match(e.allow, node)) return true;
        return match(data.defaults, node);
    }

    static synchronized Entry entry(UUID id, String name) {
        ensure();
        Entry e = data.players.computeIfAbsent(id.toString(), k -> new Entry());
        e.name = name;
        return e;
    }

    public static synchronized void allow(UUID id, String name, String node) {
        Entry e = entry(id, name);
        e.deny.remove(node);
        if (!e.allow.contains(node)) e.allow.add(node);
        save();
    }

    public static synchronized void deny(UUID id, String name, String node) {
        Entry e = entry(id, name);
        e.allow.remove(node);
        if (!e.deny.contains(node)) e.deny.add(node);
        save();
    }

    public static synchronized void remove(UUID id, String name, String node) {
        Entry e = entry(id, name);
        e.allow.remove(node);
        e.deny.remove(node);
        save();
    }

    public static synchronized void defaultAdd(String node) {
        ensure();
        if (!data.defaults.contains(node)) data.defaults.add(node);
        save();
    }

    public static synchronized void defaultRemove(String node) {
        ensure();
        data.defaults.remove(node);
        save();
    }

    public static synchronized List<String> describe(UUID id) {
        ensure();
        List<String> out = new ArrayList<>();
        Entry e = data.players.get(id.toString());
        out.add("allow: " + (e == null ? "[]" : e.allow));
        out.add("deny: " + (e == null ? "[]" : e.deny));
        return out;
    }

    public static synchronized List<String> defaults() {
        ensure();
        return new ArrayList<>(data.defaults);
    }
}
