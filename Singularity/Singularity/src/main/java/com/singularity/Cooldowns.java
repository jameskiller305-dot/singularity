package com.singularity;

import org.bukkit.entity.Player;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Per-player ability cooldown tracking. */
public final class Cooldowns {

    public enum Ability {
        COSMIC_SLASH("Cosmic Slash", "Slash", "cosmic-slash", 8),
        BLACK_HOLE("Black Hole", "Hole", "black-hole", 35),
        STARFALL("Starfall", "Starfall", "starfall", 45),
        GRAVITY_SHIFT("Gravity Shift", "Gravity", "gravity-shift", 25),
        UNIVERSAL_COLLAPSE("Universal Collapse", "ULT", "universal-collapse", 120);

        public final String display;
        public final String shortName;
        public final String key;
        public final double defaultSeconds;

        Ability(String display, String shortName, String key, double defaultSeconds) {
            this.display = display;
            this.shortName = shortName;
            this.key = key;
            this.defaultSeconds = defaultSeconds;
        }
    }

    private final SingularityPlugin plugin;
    private final Map<UUID, EnumMap<Ability, Long>> readyAt = new HashMap<>();

    Cooldowns(SingularityPlugin plugin) {
        this.plugin = plugin;
    }

    public long remainingMillis(Player p, Ability a) {
        if (p.hasPermission("singularity.nocooldown")) {
            return 0L;
        }
        EnumMap<Ability, Long> map = readyAt.get(p.getUniqueId());
        if (map == null) {
            return 0L;
        }
        Long t = map.get(a);
        if (t == null) {
            return 0L;
        }
        return Math.max(0L, t - System.currentTimeMillis());
    }

    public void start(Player p, Ability a) {
        double seconds = plugin.cfg("cooldowns." + a.key, a.defaultSeconds);
        readyAt.computeIfAbsent(p.getUniqueId(), k -> new EnumMap<>(Ability.class))
                .put(a, System.currentTimeMillis() + (long) (seconds * 1000.0));
    }

    public void reset(UUID id) {
        readyAt.remove(id);
    }

    /** Drops expired entries so the map does not grow forever. */
    public void prune(UUID id) {
        EnumMap<Ability, Long> map = readyAt.get(id);
        if (map == null) {
            return;
        }
        long now = System.currentTimeMillis();
        map.values().removeIf(t -> t <= now);
        if (map.isEmpty()) {
            readyAt.remove(id);
        }
    }
}
