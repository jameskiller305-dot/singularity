package com.singularity;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Tameable;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

public final class SingularityPlugin extends JavaPlugin {

    private SingularityItem item;
    private Cooldowns cooldowns;
    private Abilities abilities;
    private UniversalCollapse collapse;

    /** True while the plugin itself is damaging something, so the passive does not trigger on ability hits. */
    private boolean internalDamage;
    private final Map<UUID, Long> lastNotice = new HashMap<>();

    @Override
    public void onEnable() {
        saveDefaultConfig();
        item = new SingularityItem(this);
        cooldowns = new Cooldowns(this);
        abilities = new Abilities(this);
        collapse = new UniversalCollapse(this);

        getServer().getPluginManager().registerEvents(new AbilityListener(this), this);
        new PassiveTask(this).runTaskTimer(this, 20L, 2L);
        getLogger().info("Singularity enabled. Use /singularity give to get the sword.");
    }

    // ------------------------------------------------------------------ accessors

    public SingularityItem item() {
        return item;
    }

    public Cooldowns cooldowns() {
        return cooldowns;
    }

    public UniversalCollapse collapse() {
        return collapse;
    }

    public boolean isInternalDamage() {
        return internalDamage;
    }

    // ------------------------------------------------------------------ config helpers

    public double cfg(String path, double def) {
        return getConfig().getDouble(path, def);
    }

    public int cfgInt(String path, int def) {
        return getConfig().getInt(path, def);
    }

    public boolean cfgBool(String path, boolean def) {
        return getConfig().getBoolean(path, def);
    }

    // ------------------------------------------------------------------ gameplay helpers

    /** Casts an ability if it is off cooldown and starts the cooldown when it actually fired. */
    public void tryCast(Player p, Cooldowns.Ability ability) {
        if (collapse.isChanneling(p.getUniqueId())) {
            return;
        }
        long remaining = cooldowns.remainingMillis(p, ability);
        if (remaining > 0) {
            notice(p, Component.text(ability.display + " ready in "
                    + String.format(Locale.ROOT, "%.1f", remaining / 1000.0) + "s", NamedTextColor.RED));
            return;
        }
        boolean fired = switch (ability) {
            case COSMIC_SLASH -> abilities.cosmicSlash(p);
            case BLACK_HOLE -> abilities.blackHole(p);
            case STARFALL -> abilities.starfall(p);
            case GRAVITY_SHIFT -> abilities.gravityShift(p);
            case UNIVERSAL_COLLAPSE -> collapse.cast(p);
        };
        if (fired) {
            cooldowns.start(p, ability);
        }
    }

    /** Whether the caster's abilities are allowed to affect this entity. */
    public boolean isValidTarget(Player caster, Entity e) {
        if (e.equals(caster) || e instanceof ArmorStand) {
            return false;
        }
        if (!(e instanceof LivingEntity living)) {
            return false;
        }
        if (living.isDead() || !living.isValid()) {
            return false;
        }
        if (e instanceof Player target) {
            if (!getConfig().getBoolean("targets.players", true)) {
                return false;
            }
            if (target.getGameMode() == GameMode.SPECTATOR || target.hasMetadata("NPC")) {
                return false;
            }
        } else if (!getConfig().getBoolean("targets.mobs", true)) {
            return false;
        }
        if (e instanceof Tameable pet && pet.isTamed() && pet.getOwner() != null
                && pet.getOwner().getUniqueId().equals(caster.getUniqueId())) {
            return false;
        }
        return true;
    }

    /** Damages {@code target} on behalf of {@code caster}. */
    public void damage(Player caster, LivingEntity target, double amount, boolean ignoreInvulnerabilityFrames) {
        if (ignoreInvulnerabilityFrames) {
            target.setNoDamageTicks(0);
        }
        internalDamage = true;
        try {
            target.damage(amount, caster);
        } finally {
            internalDamage = false;
        }
    }

    /** Sends an action-bar message and pauses the cooldown HUD for a moment so the message stays readable. */
    public void notice(Player p, Component message) {
        p.sendActionBar(message);
        lastNotice.put(p.getUniqueId(), System.currentTimeMillis());
    }

    public boolean recentlyNotified(Player p) {
        Long t = lastNotice.get(p.getUniqueId());
        return t != null && System.currentTimeMillis() - t < 2000L;
    }

    public void forget(UUID id) {
        lastNotice.remove(id);
        cooldowns.prune(id);
    }

    // ------------------------------------------------------------------ command

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            sender.sendMessage(Component.text("Usage: /" + label + " <give|reload|reset> [player]", NamedTextColor.GRAY));
            return true;
        }
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "give" -> {
                Player target = resolveTarget(sender, args);
                if (target == null) {
                    return true;
                }
                ItemStack sword = item.create();
                target.getInventory().addItem(sword).values()
                        .forEach(left -> target.getWorld().dropItemNaturally(target.getLocation(), left));
                sender.sendMessage(Component.text("Gave the Singularity to " + target.getName() + ".", NamedTextColor.LIGHT_PURPLE));
            }
            case "reload" -> {
                reloadConfig();
                sender.sendMessage(Component.text("Singularity config reloaded.", NamedTextColor.GREEN));
            }
            case "reset" -> {
                Player target = resolveTarget(sender, args);
                if (target == null) {
                    return true;
                }
                cooldowns.reset(target.getUniqueId());
                sender.sendMessage(Component.text("Reset Singularity cooldowns for " + target.getName() + ".", NamedTextColor.GREEN));
            }
            default -> sender.sendMessage(Component.text("Unknown subcommand.", NamedTextColor.RED));
        }
        return true;
    }

    private Player resolveTarget(CommandSender sender, String[] args) {
        if (args.length >= 2) {
            Player target = Bukkit.getPlayerExact(args[1]);
            if (target == null) {
                sender.sendMessage(Component.text("Player not found: " + args[1], NamedTextColor.RED));
            }
            return target;
        }
        if (sender instanceof Player self) {
            return self;
        }
        sender.sendMessage(Component.text("Console must name a player.", NamedTextColor.RED));
        return null;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        if (args.length == 1) {
            for (String s : List.of("give", "reload", "reset")) {
                if (s.startsWith(args[0].toLowerCase(Locale.ROOT))) {
                    out.add(s);
                }
            }
        } else if (args.length == 2 && !args[0].equalsIgnoreCase("reload")) {
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (p.getName().toLowerCase(Locale.ROOT).startsWith(args[1].toLowerCase(Locale.ROOT))) {
                    out.add(p.getName());
                }
            }
        }
        return out;
    }
}
