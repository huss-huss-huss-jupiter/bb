package pl.fortnitemc.locker;

public enum LockerCategory {
    SKINS("skins"),
    PICKAXES("pickaxes"),
    GLIDERS("gliders");

    private final String configKey;

    LockerCategory(String configKey) {
        this.configKey = configKey;
    }

    public String configKey() {
        return configKey;
    }

    public LockerCategory next() {
        LockerCategory[] v = values();
        return v[(ordinal() + 1) % v.length];
    }
}
