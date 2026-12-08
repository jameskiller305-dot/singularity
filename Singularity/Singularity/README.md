# Singularity - Paper 1.21.11 plugin

A cosmic netherite sword with five abilities, a galaxy-sized ultimate and two passives.

## Build

Requires JDK 21 and Maven.

```
mvn clean package
```

The jar ends up in `target/Singularity-1.0.0.jar`. Drop it into your server's `plugins/` folder (Paper 1.21.11).

## Get the sword

`/singularity give [player]` (permission `singularity.admin`, ops by default).
Other subcommands: `/singularity reload`, `/singularity reset [player]` (clears cooldowns).

## Controls (hold the sword in your main hand)

| Input                | Ability            | Cooldown |
|----------------------|--------------------|----------|
| Left click           | Cosmic Slash       | 8 s      |
| Right click          | Black Hole         | 35 s     |
| Sneak + Right click  | Starfall           | 45 s     |
| Sneak + Left click   | Gravity Shift      | 25 s     |
| Swap hands (F)       | Universal Collapse | 120 s    |

Right-clicking an interactable block (chest, door...) while not sneaking still opens it instead of casting.
An action-bar HUD shows every cooldown while you hold the sword (`hud.enabled` in the config).

## Abilities

- **Cosmic Slash** - a crescent wave of cosmic energy flies forward, pierces enemies, damages them and knocks them back slightly.
- **Black Hole** - a miniature black hole appears where you aim, drags nearby entities in, damages them while they are pulled, then collapses after a few seconds.
- **Starfall** - the aimed ground area is marked with a glowing rune ring, then cosmic meteors rain down; each explodes on impact and damages everything nearby.
- **Gravity Shift** - an anti-gravity shockwave launches nearby enemies into the air; you get Slow Falling while the field is active.
- **Universal Collapse** - you slam the sword into the ground and are rooted. A miniature spiral galaxy forms high above you while every enemy in range is dragged toward the impact point. The galaxy then spins up, shrinks and plunges down, detonating in a huge explosion (massive damage, survivors are launched away, followed by a shockwave ring, an energy dome and a pillar of light).

## Passives

- **Cosmic Presence** - stars and cosmic particles orbit the wielder.
- **Gravitational Force** - melee hits have a chance (15 % by default) to briefly slow the target.

## Configuration

Everything (cooldowns, damage, radii, durations, particle detail, who can be targeted) is in `plugins/Singularity/config.yml`.
If the ultimate is too heavy for your players' clients, set `ultimate.particle-detail` to `1`.

Abilities never break blocks. Mobs are affected too (`targets.mobs`); your own tamed pets never are.

## Optional: scythe look

The item is a normal netherite sword. If you make a resource pack with a scythe model, set `item.model` in the config to its key (for example `singularity:scythe`) and re-give the sword.

## Permissions

- `singularity.admin` - /singularity command (default: op)
- `singularity.use` - may use the abilities (default: everyone)
- `singularity.nocooldown` - ignore cooldowns (default: nobody; useful for testing)
