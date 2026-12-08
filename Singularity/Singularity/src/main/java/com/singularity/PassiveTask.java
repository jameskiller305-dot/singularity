package com.singularity;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.concurrent.ThreadLocalRandom;

/** Passive: Cosmic Presence (particles around the wielder) plus the cooldown action-bar HUD. Runs every 2 ticks. */
public final class PassiveTask extends BukkitRunnable {
    private final SingularityPlugin plugin;
    private int tick = 0;

    PassiveTask(SingularityPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public void run() {
        tick++;
        boolean presence = plugin.cfgBool("passive.cosmic-presence", true);
        boolean hud = plugin.cfgBool("hud.enabled", true);

        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.getGameMode() == GameMode.SPECTATOR || !plugin.item().isSingularity(p.getInventory().getItemInMainHand())) {
                continue;
            }
            if (presence) {
                cosmicPresence(p);
            }
            if (hud && tick % 5 == 0 && !plugin.recentlyNotified(p) && !plugin.collapse().isChanneling(p.getUniqueId())) {
                p.sendActionBar(buildHud(p));
            }
        }
    }

    private void cosmicPresence(Player p) {
        World w = p.getWorld();
        Location base = p.getLocation();
        double time = tick * 0.25;

        // Three small stars orbiting the wielder.
        for (int i = 0; i < 3; i++) {
            double a = time + i * (Math.PI * 2 / 3);
            double y = 1.0 + 0.55 * Math.sin(time * 0.8 + i * 2.0);
            Location l = base.clone().add(Math.cos(a) * 0.95, y, Math.sin(a) * 0.95);
            Fx.transition(w, l, 1, 0, Fx.PURPLE, Fx.CYAN, 0.9f);
        }

        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        if (rnd.nextDouble() < 0.5) {
            Fx.spawn(w, Particle.END_ROD, base.clone().add(0, 1.0, 0), 1, 0.7, 0.9, 0.7, 0.0);
        }
        if (rnd.nextDouble() < 0.2) {
            Fx.spawn(w, Particle.PORTAL, base.clone().add(0, 1.0, 0), 4, 0.5, 0.6, 0.5, 0.4);
        }
    }

    private Component buildHud(Player p) {
        Component bar = Component.empty();
        Cooldowns.Ability[] all = Cooldowns.Ability.values();
        for (int i = 0; i < all.length; i++) {
            Cooldowns.Ability ability = all[i];
            long remaining = plugin.cooldowns().remainingMillis(p, ability);
            if (remaining <= 0) {
                bar = bar.append(Component.text(ability.shortName + " ✔", NamedTextColor.GREEN));
            } else {
                bar = bar.append(Component.text(ability.shortName + " " + (int) Math.ceil(remaining / 1000.0) + "s",
                        NamedTextColor.RED));
            }
            if (i < all.length - 1) {
                bar = bar.append(Component.text("  |  ", NamedTextColor.DARK_GRAY));
            }
        }
        return bar;
    }
}
