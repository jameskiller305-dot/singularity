package com.singularity;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Ultimate - Universal Collapse.
 *
 * Timeline (all values configurable):
 *   slam        the sword hits the ground, the caster is rooted
 *   formation   a miniature spiral galaxy rises above the caster and grows, enemies are dragged to the centre
 *   collapse    the galaxy spins up, shrinks and plunges to the impact point
 *   detonation  massive damage, survivors are launched away, shockwave rings + dome + light pillar
 */
public final class UniversalCollapse {
    private final SingularityPlugin plugin;
    private final Set<UUID> channeling = new HashSet<>();

    UniversalCollapse(SingularityPlugin plugin) {
        this.plugin = plugin;
    }

    public boolean isChanneling(UUID id) {
        return channeling.contains(id);
    }

    public boolean cast(Player p) {
        if (channeling.contains(p.getUniqueId())) {
            return false;
        }
        final World w = p.getWorld();
        RayTraceResult down = w.rayTraceBlocks(p.getLocation().add(0, 0.5, 0), new Vector(0, -1, 0), 6.0,
                FluidCollisionMode.NEVER, true);
        if (down == null || down.getHitPosition() == null) {
            plugin.notice(p, Component.text("Universal Collapse needs solid ground beneath you.", NamedTextColor.RED));
            return false;
        }
        final Location ground = down.getHitPosition().toLocation(w);
        final BlockData groundData = down.getHitBlock() != null
                ? down.getHitBlock().getBlockData() : Material.STONE.createBlockData();

        final int charge = Math.max(40, plugin.cfgInt("ultimate.charge-ticks", 120));
        final int collapse = Math.max(10, Math.min(plugin.cfgInt("ultimate.collapse-ticks", 25), charge - 20));
        final int detail = Math.max(1, Math.min(3, plugin.cfgInt("ultimate.particle-detail", 2)));

        channeling.add(p.getUniqueId());
        if (plugin.cfgBool("ultimate.channel-resistance", true)) {
            p.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, charge + 40, 3, false, false, true));
        }

        // The slam.
        p.swingMainHand();
        Fx.sound(w, ground, "entity.generic.explode", 3f, 0.5f);
        Fx.sound(w, ground, "entity.ender_dragon.growl", 3f, 0.7f);
        Fx.sound(w, ground, "block.end_portal.spawn", 2f, 1.2f);
        w.spawnParticle(Particle.BLOCK, ground.clone().add(0, 0.2, 0), 120, 1.8, 0.1, 1.8, 0.2, groundData);
        Fx.ring(ground.clone().add(0, 0.3, 0), 3.5, 36, 0, l -> Fx.transition(w, l, 1, 0, Fx.PURPLE, Fx.CYAN, 2.0f));

        new Channel(p, w, ground, groundData, charge, collapse, detail).runTaskTimer(plugin, 1L, 1L);
        return true;
    }

    private final class Channel extends BukkitRunnable {
        private final Player caster;
        private final UUID id;
        private final World w;
        private final Location ground;
        private final BlockData groundData;
        private final int charge;
        private final int collapse;
        private final int detail;

        private final double galaxyRadius = plugin.cfg("ultimate.galaxy-radius", 13.0);
        private final double galaxyHeight = plugin.cfg("ultimate.galaxy-height", 14.0);
        private final double pullRadius = plugin.cfg("ultimate.pull-radius", 30.0);
        private final double blastRadius = plugin.cfg("ultimate.blast-radius", 22.0);
        private final double damage = plugin.cfg("ultimate.damage", 40.0);
        private final double launch = plugin.cfg("ultimate.launch-strength", 3.0);

        private int t = 0;
        private double spin = 0;

        Channel(Player caster, World w, Location ground, BlockData groundData, int charge, int collapse, int detail) {
            this.caster = caster;
            this.id = caster.getUniqueId();
            this.w = w;
            this.ground = ground;
            this.groundData = groundData;
            this.charge = charge;
            this.collapse = collapse;
            this.detail = detail;
        }

        @Override
        public void run() {
            if (!caster.isOnline() || caster.isDead() || !caster.getWorld().equals(w)) {
                channeling.remove(id);
                cancel();
                return;
            }
            t++;
            if (t <= charge) {
                chargeTick();
                if (t == charge) {
                    detonate();
                    channeling.remove(id);   // the caster is free to move again
                }
            } else {
                int k = t - charge;
                if (k > 30) {
                    cancel();
                    return;
                }
                aftershock(k);
            }
        }

        // ------------------------------------------------------------ charging phase

        private void chargeTick() {
            final double formEnd = charge - collapse;
            final double prog = Math.min(1.0, t / formEnd);
            final double c = t > formEnd ? (t - formEnd) / collapse : 0.0;

            final double rad = galaxyRadius * Fx.easeOutCubic(prog) * Math.pow(1.0 - c, 2.0);
            final double rise = Fx.easeOutCubic(Math.min(1.0, t / 40.0));
            double cy = ground.getY() + 2.5 + (galaxyHeight - 2.5) * rise;
            cy = Fx.lerp(cy, ground.getY() + 1.5, c * c);          // the galaxy plunges as it collapses
            spin += 0.05 + 0.06 * prog + 0.5 * c * c;
            final Location center = new Location(w, ground.getX(), cy, ground.getZ());

            drawGalaxy(center, rad, c);
            drawGround(center, prog, c);
            pullTargets(prog, c);

            // Audio build-up.
            if (t % 20 == 0 && t < formEnd) {
                Fx.sound(w, ground, "block.beacon.ambient", 3f, (float) (0.5 + 0.5 * prog));
            }
            if (t > formEnd && (t - (int) formEnd) % 3 == 0) {
                Fx.sound(w, ground, "block.amethyst_block.chime", 3f, (float) (0.5 + 1.5 * c));
            }
        }

        /** The miniature galaxy: spiral arms, a glowing core and scattered stars, slightly tilted. */
        private void drawGalaxy(Location center, double rad, double c) {
            if (rad < 0.05) {
                rad = 0.05;
            }
            final int arms = 4;
            final int perArm = 14 * detail;
            final double tilt = Math.toRadians(16);
            final double cosT = Math.cos(tilt);
            final double sinT = Math.sin(tilt);
            final double thickness = Math.max(0.3, rad / galaxyRadius);
            ThreadLocalRandom rnd = ThreadLocalRandom.current();

            for (int arm = 0; arm < arms; arm++) {
                for (int i = 0; i < perArm; i++) {
                    double s = (i + 0.5) / perArm;
                    double r = rad * (0.06 + 0.94 * s);
                    double a = spin + arm * (Math.PI * 2 / arms) + s * 3.6;
                    double x = Math.cos(a) * r;
                    double z = Math.sin(a) * r;
                    double y = (rnd.nextDouble() - 0.5) * 1.2 * (1.0 - s) * thickness;
                    double y2 = y * cosT - z * sinT;
                    double z2 = y * sinT + z * cosT;

                    Color col = s < 0.25 ? Fx.lerp(Fx.WHITE, Fx.GOLD, s / 0.25)
                            : s < 0.6 ? Fx.lerp(Fx.GOLD, Fx.MAGENTA, (s - 0.25) / 0.35)
                            : Fx.lerp(Fx.MAGENTA, Fx.CYAN, (s - 0.6) / 0.4);
                    Fx.forceDust(w, center.clone().add(x, y2, z2), col, (float) (1.5 + 1.2 * (1.0 - s)));
                }
            }

            // Stars scattered through the disc.
            for (int i = 0; i < 6 * detail; i++) {
                double r = rad * Math.sqrt(rnd.nextDouble());
                double a = rnd.nextDouble() * Math.PI * 2;
                double x = Math.cos(a) * r;
                double z = Math.sin(a) * r;
                double y = (rnd.nextDouble() - 0.5) * 0.8 * thickness;
                Fx.forceSpawn(w, Particle.END_ROD, center.clone().add(x, y * cosT - z * sinT, y * sinT + z * cosT), 1, 0, 0, 0, 0);
            }

            // Glowing core that gets hotter as the collapse nears.
            for (int i = 0; i < 4; i++) {
                Fx.forceDust(w, center.clone().add(rnd.nextDouble(-0.3, 0.3), rnd.nextDouble(-0.3, 0.3), rnd.nextDouble(-0.3, 0.3)),
                        Fx.WHITE, 3.5f);
            }
            Fx.forceSpawn(w, Particle.END_ROD, center, 2 + (int) (28 * c), 0.25 + rad * 0.04, 0.25 + rad * 0.04, 0.25 + rad * 0.04, 0.02);
        }

        /** Ground sigil, inward-streaming matter and the gravity beam that appears during the collapse. */
        private void drawGround(Location center, double prog, double c) {
            Location base = ground.clone().add(0, 0.15, 0);
            double phase = spin * 1.5;
            int pts = 20 + 8 * detail;
            Fx.ring(base, 5.0, pts, phase, l -> Fx.transition(w, l, 1, 0, Fx.PURPLE, Fx.CYAN, 1.3f));
            Fx.ring(base, 8.5, pts + 12, -phase * 0.7, l -> Fx.transition(w, l, 1, 0, Fx.MAGENTA, Fx.DEEP, 1.3f));
            if (t % 3 == 0) {
                Fx.ring(base, blastRadius, 60, 0, l -> Fx.dust(w, l, 1, 0, Fx.DEEP, 1.4f));
            }

            Fx.spawn(w, Particle.PORTAL, ground.clone().add(0, 1.0, 0), 20 + (int) (40 * prog), 5, 3, 5, 0.9);

            if (c > 0.3 && t % 2 == 0) {
                for (double y = ground.getY(); y < center.getY(); y += 1.0) {
                    Fx.forceSpawn(w, Particle.END_ROD, new Location(w, ground.getX(), y, ground.getZ()), 1, 0.15, 0.15, 0.15, 0.01);
                }
            }
        }

        /** Drags every valid target towards the impact point, harder as time passes. */
        private void pullTargets(double prog, double c) {
            double strength = c > 0 ? 0.5 + 0.4 * c : 0.10 + 0.40 * prog;
            Vector point = ground.toVector().add(new Vector(0, 1.0, 0));

            for (Entity e : w.getNearbyEntities(ground, pullRadius, pullRadius, pullRadius)) {
                if (!plugin.isValidTarget(caster, e)) {
                    continue;
                }
                LivingEntity target = (LivingEntity) e;
                Vector to = point.clone().subtract(target.getBoundingBox().getCenter());
                double dist = to.length();
                if (dist > pullRadius || dist < 0.001) {
                    continue;
                }
                Vector v;
                if (dist < 2.0) {
                    v = to.multiply(0.25);                         // hold them near the centre
                } else {
                    v = target.getVelocity().multiply(0.5).add(to.normalize().multiply(strength));
                }
                target.setVelocity(Fx.clamp(v, 1.6));
                target.setFallDistance(0f);
            }
        }

        // ------------------------------------------------------------ detonation

        private void detonate() {
            final Location core = ground.clone().add(0, 1.0, 0);
            ThreadLocalRandom rnd = ThreadLocalRandom.current();

            Fx.sound(w, ground, "entity.generic.explode", 6f, 0.5f);
            Fx.sound(w, ground, "entity.generic.explode", 6f, 0.8f);
            Fx.sound(w, ground, "entity.lightning_bolt.thunder", 8f, 0.6f);
            Fx.sound(w, ground, "entity.warden.sonic_boom", 5f, 0.6f);
            Fx.sound(w, ground, "entity.ender_dragon.growl", 5f, 0.5f);
            w.strikeLightningEffect(ground);

            // The burst of cosmic energy.
            Fx.forceSpawn(w, Particle.END_ROD, core.clone().add(0, 1.5, 0), 150 * detail, 0.2, 0.2, 0.2, 1.0);
            Fx.forceSpawn(w, Particle.EXPLOSION_EMITTER, core, 1, 0, 0, 0, 0);
            for (int i = 0; i < 10; i++) {
                Location l = core.clone().add(rnd.nextDouble(-6, 6), rnd.nextDouble(0, 6), rnd.nextDouble(-6, 6));
                Fx.forceSpawn(w, Particle.EXPLOSION_EMITTER, l, 1, 0, 0, 0, 0);
            }
            w.spawnParticle(Particle.BLOCK, core, 300, 6, 0.6, 6, 0.15, groundData, true);

            // Damage and launch.
            for (Entity e : w.getNearbyEntities(ground, blastRadius, blastRadius, blastRadius)) {
                if (!plugin.isValidTarget(caster, e)) {
                    continue;
                }
                LivingEntity target = (LivingEntity) e;
                Vector rel = target.getBoundingBox().getCenter().subtract(ground.toVector());
                double dist = rel.length();
                if (dist > blastRadius) {
                    continue;
                }
                plugin.damage(caster, target, damage * (1.0 - 0.3 * (dist / blastRadius)), true);
                if (target.isDead()) {
                    continue;
                }
                Vector away = new Vector(rel.getX(), 0, rel.getZ());
                if (away.lengthSquared() < 1.0E-4) {
                    double a = rnd.nextDouble() * Math.PI * 2;
                    away = new Vector(Math.cos(a), 0, Math.sin(a));
                }
                away.normalize().multiply(launch);
                away.setY(1.1);
                target.setVelocity(Fx.clamp(away, 4.0));
            }
        }

        /** 30 ticks of expanding shockwave: ground ring, energy dome and a pillar of light. */
        private void aftershock(int k) {
            final ThreadLocalRandom rnd = ThreadLocalRandom.current();
            final double r = blastRadius * Fx.easeOutCubic(k / 30.0);

            // Ground ring.
            Fx.ring(ground.clone().add(0, 0.4, 0), r, 70 * detail, 0, l -> Fx.transition(w, l, 1, 0, Fx.PURPLE, Fx.CYAN, 2.2f));

            // Energy dome (fibonacci hemisphere).
            final int n = 80 * detail;
            for (int i = 0; i < n; i++) {
                double y = (i + 0.5) / n;
                double ring = Math.sqrt(1.0 - y * y);
                double phi = i * 2.399963;
                Location l = ground.clone().add(Math.cos(phi) * ring * r, y * r, Math.sin(phi) * ring * r);
                if (i % 3 == 0) {
                    Fx.forceSpawn(w, Particle.END_ROD, l, 1, 0, 0, 0, 0);
                } else {
                    Fx.forceDust(w, l, Fx.lerp(Fx.MAGENTA, Fx.CYAN, y), 2.0f);
                }
            }

            // Pillar of light.
            if (k <= 12) {
                for (double h = 0; h < 45; h += 1.5) {
                    Location l = ground.clone().add(0, h, 0);
                    Fx.forceSpawn(w, Particle.END_ROD, l, 3, 0.6, 0.2, 0.6, 0.02);
                    Fx.forceDust(w, l, Fx.WHITE, 3.0f);
                }
            }

            // Secondary blasts.
            if (k == 3 || k == 6 || k == 9) {
                for (int i = 0; i < 6; i++) {
                    Location l = ground.clone().add(rnd.nextDouble(-8, 8), rnd.nextDouble(0, 5), rnd.nextDouble(-8, 8));
                    Fx.forceSpawn(w, Particle.EXPLOSION_EMITTER, l, 1, 0, 0, 0, 0);
                }
                Fx.sound(w, ground, "entity.generic.explode", 4f, 0.7f + k * 0.05f);
            }
        }
    }
}
