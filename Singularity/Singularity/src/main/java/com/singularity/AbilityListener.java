package com.singularity;

import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.concurrent.ThreadLocalRandom;

/**
 * Controls:
 *   Left click            Cosmic Slash
 *   Right click           Black Hole
 *   Sneak + Right click   Starfall
 *   Sneak + Left click    Gravity Shift
 *   Swap hands (F)        Universal Collapse
 */
public final class AbilityListener implements Listener {
    private final SingularityPlugin plugin;

    AbilityListener(SingularityPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) {
            return;
        }
        Player p = e.getPlayer();
        if (!plugin.item().isSingularity(p.getInventory().getItemInMainHand())) {
            return;
        }
        if (!p.hasPermission("singularity.use")) {
            return;
        }
        // A protection plugin (claims, spawn protection ...) denied item use here.
        if (e.useItemInHand() == Event.Result.DENY) {
            return;
        }

        Action action = e.getAction();
        boolean sneaking = p.isSneaking();

        switch (action) {
            case LEFT_CLICK_AIR, LEFT_CLICK_BLOCK -> plugin.tryCast(p,
                    sneaking ? Cooldowns.Ability.GRAVITY_SHIFT : Cooldowns.Ability.COSMIC_SLASH);
            case RIGHT_CLICK_AIR, RIGHT_CLICK_BLOCK -> {
                // Let players still open chests, doors, etc. with the sword in hand.
                if (action == Action.RIGHT_CLICK_BLOCK && !sneaking && e.getClickedBlock() != null
                        && e.getClickedBlock().getType().isInteractable()) {
                    return;
                }
                plugin.tryCast(p, sneaking ? Cooldowns.Ability.STARFALL : Cooldowns.Ability.BLACK_HOLE);
            }
            default -> {
            }
        }
    }

    @EventHandler
    public void onSwapHands(PlayerSwapHandItemsEvent e) {
        // The sword is currently in the main hand and is about to move to the off hand.
        if (!plugin.item().isSingularity(e.getOffHandItem())) {
            return;
        }
        e.setCancelled(true);
        Player p = e.getPlayer();
        if (p.hasPermission("singularity.use")) {
            plugin.tryCast(p, Cooldowns.Ability.UNIVERSAL_COLLAPSE);
        }
    }

    /** While charging the ultimate the caster is rooted (they can still look around). */
    @EventHandler(ignoreCancelled = true)
    public void onMove(PlayerMoveEvent e) {
        if (!plugin.collapse().isChanneling(e.getPlayer().getUniqueId())) {
            return;
        }
        Location from = e.getFrom();
        Location to = e.getTo();
        if (to == null) {
            return;
        }
        boolean movedSideways = from.getX() != to.getX() || from.getZ() != to.getZ();
        boolean movedUp = to.getY() > from.getY();
        if (movedSideways || movedUp) {
            Location locked = from.clone();
            locked.setYaw(to.getYaw());
            locked.setPitch(to.getPitch());
            e.setTo(locked);
        }
    }

    /** Passive: Gravitational Force - melee hits have a small chance to briefly slow the target. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMeleeHit(EntityDamageByEntityEvent e) {
        if (plugin.isInternalDamage() || e.getCause() != DamageCause.ENTITY_ATTACK) {
            return;
        }
        if (!(e.getDamager() instanceof Player p) || !(e.getEntity() instanceof LivingEntity target)) {
            return;
        }
        if (!plugin.item().isSingularity(p.getInventory().getItemInMainHand())) {
            return;
        }
        double chance = plugin.cfg("passive.gravitational-force.chance", 0.15);
        if (ThreadLocalRandom.current().nextDouble() >= chance) {
            return;
        }
        int ticks = (int) (plugin.cfg("passive.gravitational-force.slow-seconds", 2.0) * 20);
        int amplifier = plugin.cfgInt("passive.gravitational-force.slow-amplifier", 1);
        target.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, ticks, amplifier, false, true, true));

        Location at = target.getLocation().add(0, target.getHeight() / 2.0, 0);
        Fx.spawn(target.getWorld(), Particle.REVERSE_PORTAL, at, 25, 0.3, 0.5, 0.3, 0.15);
        Fx.sound(target.getWorld(), at, "block.respawn_anchor.charge", 0.7f, 0.6f);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        plugin.forget(e.getPlayer().getUniqueId());
    }
}
