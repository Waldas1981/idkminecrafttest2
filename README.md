# Prism — Sword, Mace and Minecart PvP for Fabric 26.3

Prism is a client-side Fabric mod that runs short melee attack sequences while you hold **Attack** with your crosshair on another player. It has no lock-on and never picks a target for you. This independent project is not an official Minecraft product and is not endorsed by Mojang or Microsoft. Only use automation where the server permits it.

## Install Prism 2.0

1. Use **Minecraft Java Edition 26.3**, Java 25 and Fabric Loader 0.20.1.
2. Download the **JAR asset** from [Releases](https://github.com/Waldas1981/idkminecrafttest2/releases) and install Fabric API 0.169.0+26.3. Place both JARs in your instance’s `mods` folder. Remove previous Prism versions first.
3. Test in a private world first. Settings are stored in `config/prism.properties`.

## Quick start

Open **`]` → Enable Attacks**, close the panel, then **hold Attack while your crosshair is on a player**. Press **`@`** for all off. New profiles have no moves enabled.

## Controls

* In a world, press **[** or **]** to open the panel. Press either bracket or Esc to close. The game does not pause.
* **Hold Attack** to fight. The crosshair must stay on another living player within normal attack reach. Look away or release Attack and Prism stops immediately. There is no target memory and no lock key.
* **`@`** (usually Shift + apostrophe on UK keyboards, Shift + 2 on US keyboards) turns everything off and saves the off state. It also works while typing `@` in chat.
* **Assist: ON** centres the view on the hitbox of the player you are already looking at, with eased turns. It never turns toward a player you are not aiming at. Turn Assist off to leave the camera entirely to you.
* **Walk: ON** steps toward the player in front of you on clear level ground when they are out of reach.
* **Delay** is 1–10 client ticks plus 0–5 random ticks. It changes pacing only; it is not an anti-cheat guarantee.

## Moves

**Sword**
* **Sword combo** — sword out, charged hit, sprint reset, charged hit.
* **Jump crit** — jump and swing while falling, without sprinting.
* **W-tap** — sprint into a charged hit.
* **Shield break** — switch to an axe and hit a raised shield.
* **Totem tap** — equip a totem, then hit with the sword.

**Mace**
* **Mace smash** — switch to a mace, jump and strike while falling.
* **Mace > sword** — mace smash, then a sword follow-up.

**Carts**
* **TNT minecart** — place a rail on clear ground beside the player, place a TNT minecart, then strike the cart.
* **Cart > sword** — the same, then a sword hit on the player.

**Defence**
* **Totem of Undying** (background) — moves a totem into your offhand from your inventory.
* **Shield** — raises a hotbar shield.
* **Golden apple** — eats a golden apple.

**Combo: ON** picks enabled moves that are ready and least recently tried, preferring a shield break against a raised shield, a golden apple at half health, a mace against a low-health player, and sword swings in normal reach. **Combo: OFF** cycles enabled moves in fixed order. Nothing runs while a move’s items are missing.

## Limits

* Attacks only happen when your own crosshair is on that player, so a bad aim or a server-side reach difference can cancel a step.
* TNT minecart placement needs clear ground near the player and reachable rails and minecarts.
* Local prediction is not a server acknowledgement. Plugins can reject placement, change reach or cancel damage.
* No damage, combo or survival outcome is guaranteed.
