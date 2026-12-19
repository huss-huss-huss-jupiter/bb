package pl.fortnitemc.data;

import java.util.UUID;

public final class PlayerData {
    public final UUID id;
    public String name;
    public int hype;
    public int wins;
    public int eliminations;
    public int matches;
    public String skin;
    public String pickaxe;
    public String glider;
    public String appliedSkin;

    public PlayerData(UUID id, String name) {
        this.id = id;
        this.name = name;
    }
}
