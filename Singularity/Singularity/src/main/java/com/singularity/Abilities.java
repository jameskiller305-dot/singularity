package com.singularity;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/** Cosmic Slash, Black Hole, Starfall and Gravity Shift. */
public final class Abilities {
    private final SingularityPlugin plugin;

    Abilities(SingularityPlugin plugin) {
        this.plugin = plugin;
    }

    // =====================================================================
    //  1. COSMIC SLASH - a crescent wave of cosmic energy
    // =====================================================================

    public boolean cosmicSlash(Player p) {
        final World w = p.getWorld();
        final Location eye = p.getEyeLocation();
        final Vector dir = eye.getDirection().normalize();
        final Vector side = Fx.sideAxis(dir, -30);
        final double speed = plugin.cfg("cosmic-slash.speed", 1.2);
        final double halfSpan = plugin.cfg("cosmic-slash.half-span", 2.4);
        final int maxTicks = Math.max(1, (int) Math.round(plugin.cfg("cosmic-slash.range", 18.0) / speed));
        final double damage = plugin.cfg("cosmic-slash.damage", 8.0);
        final double knockback = plugin.cfg("cosmic-slash.knockback", 0.7);
        final Location pos = eye.clone().add(dir.clone().multiply(1.0)).subtract(0, 0.2, 0);

        p.swingMainHand();
        Fx.sound(w, pos, "entity.player.attack.sweep", 1.3f, 0.6f);
        Fx.sound(w, pos, "entity.wither.shoot", 0.6f, 1.7f);

        final Set<UUID> alreadyHit = new HashSet<>();
        new BukkitRunnable() {
            int ticks = 0;

            @Override
            public void run() {
                if (ticks++ >= maxTicks) {
                    cancel();
                    return;
                }
                pos.add(dir.clone().multiply(speed));

                if (!w.isChunkLoaded(pos.getBlockX() >> 4, pos.getBlockZ() >> 4) || !pos.getBlock().isPassable()) {
                    slashImpact(w, pos);
                    cancel();
                    return;
                }

                renderCrescent(w, pos, dir, side, halfSpan);

                double reach = halfSpan + 1.5;
                for (Entity e : w.getNearbyEntities(pos, reach, reach, reach)) {
                    if (alreadyHit.contains(e.getUniqueId()) || !plugin.isValidTarget(p, e)) {
                        continue;
                    }
                    LivingEntity target = (LivingEntity) e;
                    Vector rel = target.getBoundingBox().getCenter().subtract(pos.toVector());
                    double along = rel.dot(dir);
                    if (Math.abs(along) > speed + 1.0) {
                        continue;
                    }
                    double planar = Math.sqrt(Math.max(0.0, rel.lengthSquared() - along * along));
                    if (planar > halfSpan + 0.4) {
                        continue;
                    }

                    alreadyHit.add(e.getUniqueId());
                    plugin.damage(p, target, damage, true);
                    slashImpact(w, target.getLocation().add(0, target.getHeight() / 2.0, 0));
                    if (!target.isDead()) {
                        Vector kb = dir.clone().multiply(knockback);
                        kb.setY(Math.max(kb.getY(), 0.0) + 0.25);
                        target.setVelocity(Fx.clamp(kb, 2.0));
                    }
                }
            }
        }.runTaskTimer(plugin, 0L, 1L);
        return true;
    }

    private void renderCrescent(World w, Location pos, Vector dir, Vector side, double halfSpan) {
        for (int i = -10; i <= 10; i++) {
            double s = i / 10.0;
            double forward = 0.9 * (1.0 - s * s);          // tips trail behind, the middle leads
            Vector lateral = side.clone().multiply(s * halfSpan);

            Location outer = pos.clone().add(lateral).add(dir.clone().multiply(forward));
            Location inner = pos.clone().add(lateral).add(dir.clone().multiply(forward * 0.45));
            Fx.spawn(w, Particle.END_ROD, outer, 1, 0, 0, 0, 0);
            Fx.transition(w, inner, 1, 0, Fx.CYAN, Fx.PURPLE, 1.4f);

            if (i % 4 == 0) {
                Location trail = pos.clone().add(lateral).subtract(dir.clone().multiply(0.6 + Math.abs(s) * 0.6));
                Fx.dust(w, trail, 1, 0.05, Fx.DEEP, 1.0f);
            }
        }
    }

    private void slashImpact(World w, Location at) {
        Fx.spawn(w, Particle.END_ROD, at, 12, 0.3, 0.3, 0.3, 0.12);
        Fx.transition(w, at, 10, 0.3, Fx.CYAN, Fx.MAGENTA, 1.5f);
        Fx.sound(w, at, "entity.player.attack.crit", 0.8f, 0.7f);
    }

    // =====================================================================
    //  2. BLACK HOLE - pulls enemies in and hurts them
    // =====================================================================

    public boolean blackHole(Player p) {
        final World w = p.getWorld();
        final Location center = pointAtCrosshair(p, plugin.cfg("black-hole.range", 30.0));
        final int duration = Math.max(20, plugin.cfgInt("black-hole.duration-ticks", 100));
        final double radius = plugin.cfg("black-hole.radius", 9.0);
        final double pullStrength = plugin.cfg("black-hole.pull-strength", 0.35);
        final double damage = plugin.cfg("black-hole.damage", 1.5);
        final int interval = Math.max(1, plugin.cfgInt("black-hole.damage-interval-ticks", 10));

        p.swingMainHand();
        Fx.sound(w, center, "entity.wither.spawn", 0.7f, 1.8f);
        Fx.sound(w, center, "block.end_portal.spawn", 0.6f, 1.6f);

        new BukkitRunnable() {
            int t = 0;

            @Override
            public void run() {
                if (t >= duration) {
                    implode();
                    cancel();
                    return;
                }
                t++;
                render();
                pull();
                if (t % 20 == 0) {
                    Fx.sound(w, center, "block.respawn_anchor.ambient", 1.0f, 0.5f);
                }
            }

            private void render() {
                double spin = t * 0.45;
                Fx.dust(w, center, 5, 0.12, Fx.VOID, 3.0f);
                Fx.spawn(w, Particle.SQUID_INK, center, 1, 0.15, 0.15, 0.15, 0.01);

                double tilt = Math.toRadians(22);
                for (int arm = 0; arm < 3; arm++) {
                    for (int i = 0; i < 14; i++) {
                        double s = (i + 0.5) / 14.0;
                        double r = 0.7 + s * 2.8;
                        double a = spin * (1.6 - s) + arm * (Math.PI * 2 / 3) + s * 2.4;
                        double x = Math.cos(a) * r;
                        double z = Math.sin(a) * r;
                        Location l = center.clone().add(x, z * Math.sin(tilt), z * Math.cos(tilt));
                        Color col = s < 0.5 ? Fx.lerp(Fx.WHITE, Fx.MAGENTA, s * 2.0)
                                : Fx.lerp(Fx.MAGENTA, Fx.DEEP, (s - 0.5) * 2.0);
                        Fx.dust(w, l, 1, 0, col, 1.3f);
                    }
                }
                // Matter streaming into the hole.
                Fx.spawn(w, Particle.PORTAL, center, 20, radius * 0.45, radius * 0.45, radius * 0.45, 0.8);
            }

            private void pull() {
                for (Entity e : w.getNearbyEntities(center, radius, radius, radius)) {
                    if (!plugin.isValidTarget(p, e)) {
                        continue;
                    }
                    LivingEntity target = (LivingEntity) e;
                    Vector to = center.toVector().subtract(target.getBoundingBox().getCenter());
                    double dist = to.length();
                    if (dist > radius || dist < 0.01) {
                        continue;
                    }
                    double strength = 0.10 + pullStrength * (1.0 - dist / radius);
                    Vector v = target.getVelocity().multiply(0.6).add(to.normalize().multiply(strength));
                    target.setVelocity(Fx.clamp(v, 1.3));
                    target.setFallDistance(0f);

                    if (t % interval == 0) {
                        plugin.damage(p, target, damage, false);
                        Fx.spawn(w, Particle.REVERSE_PORTAL, target.getLocation().add(0, 1, 0), 8, 0.2, 0.4, 0.2, 0.05);
                    }
                }
            }

            private void implode() {
                Fx.spawn(w, Particle.REVERSE_PORTAL, center, 80, 0.2, 0.2, 0.2, 0.6);
                Fx.spawn(w, Particle.END_ROD, center, 40, 0.1, 0.1, 0.1, 0.5);
                Fx.spawn(w, Particle.EXPLOSION, center, 1, 0, 0, 0, 0);
                Fx.sound(w, center, "entity.enderman.teleport", 1.2f, 0.4f);
                Fx.sound(w, center, "entity.generic.explode", 0.8f, 1.4f);
            }
        }.runTaskTimer(plugin, 0L, 1L);
        return true;
    }

    /** The point the player is looking at (lifted off the surface), or a point in mid-air at max range. */
    private Location pointAtCrosshair(Player p, double range) {
        World w = p.getWorld();
        Location eye = p.getEyeLocation();
        RayTraceResult hit = p.rayTraceBlocks(range);
        if (hit != null && hit.getHitPosition() != null) {
            Vector normal = hit.getHitBlockFace() != null ? hit.getHitBlockFace().getDirection() : new Vector(0, 1, 0);
            return hit.getHitPosition().clone().add(normal.multiply(2.0)).toLocation(w);
        }
        return eye.clone().add(eye.getDirection().normalize().multiply(range));
    }

    // =====================================================================
    //  3. STARFALL - marked area, meteors rain down
    // =====================================================================

    private static final class Meteor {
        final Location pos;
        final Location target;
        final Vector step;
        int remaining;

        Meteor(Location start, Location target, int ticks) {
            this.pos = start.clone();
            this.target = target;
            this.remaining = ticks;
            this.step = target.toVector().subtract(start.toVector()).multiply(1.0 / ticks);
        }
    }

    public boolean starfall(Player p) {
        final World w = p.getWorld();
        final Location center = groundTarget(p, plugin.cfg("starfall.range", 40.0));
        if (center == null) {
            plugin.notice(p, Component.text("No ground in range for Starfall.", NamedTextColor.RED));
            return false;
        }
        final double radius = plugin.cfg("starfall.radius", 7.0);
        final int markTicks = Math.max(0, plugin.cfgInt("starfall.mark-ticks", 30));
        final int duration = Math.max(10, plugin.cfgInt("starfall.duration-ticks", 100));
        final int spawnEvery = Math.max(1, plugin.cfgInt("starfall.spawn-interval-ticks", 4));
        final int fallTicks = Math.max(5, plugin.cfgInt("starfall.fall-ticks", 18));
        final double impactRadius = plugin.cfg("starfall.impact-radius", 4.0);
        final double damage = plugin.cfg("starfall.damage", 9.0);

        p.swingMainHand();
        Fx.sound(w, center, "block.beacon.activate", 1.4f, 1.6f);
        Fx.sound(w, center, "entity.evoker.cast_spell", 1.2f, 0.7f);

        new BukkitRunnable() {
            int t = 0;
            final List<Meteor> meteors = new ArrayList<>();

            @Override
            public void run() {
                t++;
                if (t <= markTicks + duration) {
                    drawMarker();
                }
                if (t > markTicks && t <= markTicks + duration && (t - markTicks) % spawnEvery == 0) {
                    spawnMeteor();
                }

                Iterator<Meteor> it = meteors.iterator();
                while (it.hasNext()) {
                    Meteor m = it.next();
                    m.pos.add(m.step);
                    drawMeteor(m.pos);
                    if (--m.remaining <= 0) {
                        impact(m.target);
                        it.remove();
                    }
                }

                if (t > markTicks + duration && meteors.isEmpty()) {
                    cancel();
                }
            }

            private void drawMarker() {
                float size = t <= markTicks ? 1.5f + (float) Math.abs(Math.sin(t * 0.35)) : 1.2f;
                double phase = t * 0.12;
                Location ground = center.clone().add(0, 0.2, 0);
                Fx.ring(ground, radius, 40, phase, l -> Fx.dust(w, l, 1, 0, Fx.CYAN, size));
                Fx.ring(ground, radius * 0.55, 24, -phase * 1.4, l -> Fx.dust(w, l, 1, 0, Fx.PURPLE, 1.2f));
                for (int i = 0; i < 4; i++) {
                    double a = phase * 2 + i * Math.PI / 2;
                    Fx.dust(w, ground.clone().add(Math.cos(a) * radius * 0.3, 0.1, Math.sin(a) * radius * 0.3), 1, 0, Fx.MAGENTA, 1.1f);
                }
                if (t % 4 == 0) {
                    Fx.spawn(w, Particle.END_ROD, center.clone().add(0, 1.0, 0), 2, 0.2, 1.2, 0.2, 0.02);
                }
            }

            private void spawnMeteor() {
                ThreadLocalRandom rnd = ThreadLocalRandom.current();
                double a = rnd.nextDouble() * Math.PI * 2;
                double r = radius * Math.sqrt(rnd.nextDouble());
                double tx = center.getX() + Math.cos(a) * r;
                double tz = center.getZ() + Math.sin(a) * r;
                double ty = groundY(w, tx, tz, center.getY());
                Location target = new Location(w, tx, ty, tz);
                Location start = target.clone().add(rnd.nextDouble(-8, 8), 34, rnd.nextDouble(-8, 8));
                meteors.add(new Meteor(start, target, fallTicks));
                Fx.sound(w, target, "entity.blaze.shoot", 0.7f, 0.5f);
            }

            private void drawMeteor(Location pos) {
                Fx.transition(w, pos, 6, 0.35, Fx.PURPLE, Fx.CYAN, 2.4f);
                Fx.dust(w, pos, 4, 0.2, Fx.DEEP, 3.0f);
                Fx.spawn(w, Particle.END_ROD, pos, 2, 0.15, 0.15, 0.15, 0.02);
                Fx.spawn(w, Particle.SOUL_FIRE_FLAME, pos, 3, 0.25, 0.25, 0.25, 0.02);
            }

            private void impact(Location at) {
                Location core = at.clone().add(0, 0.4, 0);
                Fx.spawn(w, Particle.EXPLOSION, core, 1, 0, 0, 0, 0);
                Fx.spawn(w, Particle.END_ROD, core, 30, 0.4, 0.4, 0.4, 0.25);
                Fx.transition(w, core, 40, 0.6, Fx.MAGENTA, Fx.CYAN, 1.8f);
                Fx.ring(at.clone().add(0, 0.25, 0), impactRadius, 30, 0, l -> Fx.dust(w, l, 1, 0, Fx.CYAN, 1.6f));
                Fx.sound(w, at, "entity.generic.explode", 1.1f, 1.3f);
                Fx.sound(w, at, "block.amethyst_block.break", 1.2f, 0.6f);

                for (Entity e : w.getNearbyEntities(at, impactRadius, impactRadius, impactRadius)) {
                    if (!plugin.isValidTarget(p, e)) {
                        continue;
                    }
                    LivingEntity target = (LivingEntity) e;
                    Vector rel = target.getBoundingBox().getCenter().subtract(at.toVector());
                    if (rel.length() > impactRadius) {
                        continue;
                    }
                    plugin.damage(p, target, damage, true);
                    if (!target.isDead()) {
                        Vector away = new Vector(rel.getX(), 0, rel.getZ());
                        if (away.lengthSquared() > 1.0E-4) {
                            away.normalize().multiply(0.5);
                        }
                        away.setY(0.5);
                        target.setVelocity(Fx.clamp(away, 1.5));
                    }
                }
            }
        }.runTaskTimer(plugin, 0L, 1L);
        return true;
    }

    /** Ground position the player is aiming at: where the crosshair hits, or the floor under the aimed point. */
    private Location groundTarget(Player p, double range) {
        World w = p.getWorld();
        Location eye = p.getEyeLocation();
        Vector dir = eye.getDirection().normalize();
        RayTraceResult hit = w.rayTraceBlocks(eye, dir, range, FluidCollisionMode.NEVER, true);

        Vector from;
        if (hit != null && hit.getHitPosition() != null) {
            BlockFace face = hit.getHitBlockFace();
            if (face == BlockFace.UP) {
                return hit.getHitPosition().toLocation(w);
            }
            Vector normal = face != null ? face.getDirection() : new Vector(0, 0, 0);
            from = hit.getHitPosition().clone().add(normal.multiply(0.3));
        } else {
            from = eye.toVector().add(dir.multiply(range));
        }
        RayTraceResult down = w.rayTraceBlocks(from.toLocation(w), new Vector(0, -1, 0), 40.0,
                FluidCollisionMode.NEVER, true);
        if (down == null || down.getHitPosition() == null) {
            return null;
        }
        return down.getHitPosition().toLocation(w);
    }

    private double groundY(World w, double x, double z, double fallback) {
        if (!w.isChunkLoaded((int) Math.floor(x) >> 4, (int) Math.floor(z) >> 4)) {
            return fallback;
        }
        RayTraceResult r = w.rayTraceBlocks(new Location(w, x, fallback + 8, z), new Vector(0, -1, 0), 24.0,
                FluidCollisionMode.NEVER, true);
        return r != null && r.getHitPosition() != null ? r.getHitPosition().getY() : fallback;
    }

    // =====================================================================
    //  4. GRAVITY SHIFT - launch nearby enemies, caster gets Slow Falling
    // =====================================================================

    public boolean gravityShift(Player p) {
        final World w = p.getWorld();
        final Location origin = p.getLocation();
        final double radius = plugin.cfg("gravity-shift.radius", 7.0);
        final double launch = plugin.cfg("gravity-shift.launch-velocity", 1.2);
        final int fieldTicks = Math.max(20, (int) (plugin.cfg("gravity-shift.slow-falling-seconds", 8.0) * 20));

        p.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_FALLING, fieldTicks, 0, false, true, true));
        p.swingMainHand();
        Fx.sound(w, origin, "entity.ender_dragon.flap", 1.5f, 0.6f);
        Fx.sound(w, origin, "block.beacon.power_select", 1.2f, 0.5f);
        Fx.sound(w, origin, "entity.warden.sonic_boom", 0.5f, 1.8f);

        for (Entity e : w.getNearbyEntities(origin, radius, radius, radius)) {
            if (!plugin.isValidTarget(p, e)) {
                continue;
            }
            LivingEntity target = (LivingEntity) e;
            if (target.getLocation().distance(origin) > radius) {
                continue;
            }
            Vector v = target.getVelocity();
            target.setVelocity(Fx.clamp(new Vector(v.getX() * 0.3, launch, v.getZ() * 0.3), 3.0));
            Fx.spawn(w, Particle.REVERSE_PORTAL, target.getLocation().add(0, 0.5, 0), 20, 0.3, 0.2, 0.3, 0.3);
        }

        new BukkitRunnable() {
            int t = 0;

            @Override
            public void run() {
                t++;
                if (!p.isOnline() || p.isDead() || !p.getWorld().equals(w) || t > fieldTicks) {
                    cancel();
                    return;
                }
                // Expanding anti-gravity shockwave, rising as it spreads.
                if (t <= 12) {
                    double r = radius * Fx.easeOutCubic(t / 12.0);
                    Location ringCenter = origin.clone().add(0, 0.2 + t * 0.12, 0);
                    Fx.ring(ringCenter, r, 48, 0, l -> Fx.transition(w, l, 1, 0, Fx.MAGENTA, Fx.CYAN, 1.6f));
                }
                // Field around the caster: motes drifting upward while Slow Falling lasts.
                if (t % 2 == 0) {
                    Location pl = p.getLocation();
                    double a = t * 0.3;
                    Fx.spawn(w, Particle.END_ROD, pl.clone().add(Math.cos(a) * 1.3, 0.2, Math.sin(a) * 1.3), 0, 0, 0.12, 0, 1.0);
                    Fx.spawn(w, Particle.END_ROD, pl.clone().add(-Math.cos(a) * 1.3, 0.2, -Math.sin(a) * 1.3), 0, 0, 0.12, 0, 1.0);
                }
            }
        }.runTaskTimer(plugin, 0L, 1L);
        return true;
    }
}
