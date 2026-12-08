package com.singularity;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.util.Vector;

import java.util.function.Consumer;

/** Small particle / sound / math helpers shared by every ability. */
final class Fx {
    static final Color VOID = Color.fromRGB(12, 0, 24);
    static final Color DEEP = Color.fromRGB(58, 12, 120);
    static final Color PURPLE = Color.fromRGB(155, 93, 229);
    static final Color MAGENTA = Color.fromRGB(241, 91, 181);
    static final Color CYAN = Color.fromRGB(0, 187, 249);
    static final Color GOLD = Color.fromRGB(255, 209, 102);
    static final Color WHITE = Color.fromRGB(255, 255, 255);

    private Fx() {
    }

    /** Plays a sound by its namespaced key (string keys avoid breakage when enum constants are renamed). */
    static void sound(World w, Location l, String key, float volume, float pitch) {
        w.playSound(l, key, SoundCategory.PLAYERS, volume, pitch);
    }

    static void spawn(World w, Particle p, Location l, int count, double dx, double dy, double dz, double speed) {
        w.spawnParticle(p, l, count, dx, dy, dz, speed);
    }

    /** Same as spawn() but visible from far away (used for the big ultimate effects). */
    static void forceSpawn(World w, Particle p, Location l, int count, double dx, double dy, double dz, double speed) {
        w.spawnParticle(p, l, count, dx, dy, dz, speed, null, true);
    }

    static void dust(World w, Location l, int count, double spread, Color c, float size) {
        w.spawnParticle(Particle.DUST, l, count, spread, spread, spread, 0, new Particle.DustOptions(c, size));
    }

    static void forceDust(World w, Location l, Color c, float size) {
        w.spawnParticle(Particle.DUST, l, 1, 0, 0, 0, 0, new Particle.DustOptions(c, size), true);
    }

    static void transition(World w, Location l, int count, double spread, Color from, Color to, float size) {
        w.spawnParticle(Particle.DUST_COLOR_TRANSITION, l, count, spread, spread, spread, 0,
                new Particle.DustTransition(from, to, size));
    }

    /** Calls {@code each} for evenly spaced points on a horizontal circle. */
    static void ring(Location center, double radius, int points, double phase, Consumer<Location> each) {
        for (int i = 0; i < points; i++) {
            double a = phase + (Math.PI * 2 * i) / points;
            each.accept(center.clone().add(Math.cos(a) * radius, 0, Math.sin(a) * radius));
        }
    }

    static Color lerp(Color a, Color b, double t) {
        t = Math.max(0.0, Math.min(1.0, t));
        return Color.fromRGB(
                (int) Math.round(a.getRed() + (b.getRed() - a.getRed()) * t),
                (int) Math.round(a.getGreen() + (b.getGreen() - a.getGreen()) * t),
                (int) Math.round(a.getBlue() + (b.getBlue() - a.getBlue()) * t));
    }

    static double lerp(double a, double b, double t) {
        return a + (b - a) * t;
    }

    static double easeOutCubic(double t) {
        t = Math.max(0.0, Math.min(1.0, t));
        return 1.0 - Math.pow(1.0 - t, 3);
    }

    /** A unit vector perpendicular to {@code dir}, rotated around it by {@code tiltDegrees}. */
    static Vector sideAxis(Vector dir, double tiltDegrees) {
        Vector right = dir.clone().crossProduct(new Vector(0, 1, 0));
        if (right.lengthSquared() < 1.0E-6) {
            right = new Vector(1, 0, 0);
        }
        right.normalize();
        return right.rotateAroundAxis(dir.clone().normalize(), Math.toRadians(tiltDegrees));
    }

    /** Caps a velocity so the client / anti-cheat never sees absurd speeds. */
    static Vector clamp(Vector v, double max) {
        double len = v.length();
        if (Double.isNaN(len) || Double.isInfinite(len)) {
            return new Vector(0, 0, 0);
        }
        if (len > max) {
            v.multiply(max / len);
        }
        return v;
    }
}
