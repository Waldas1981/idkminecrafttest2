# Prism — Sword, Mace and Minecart PvP for Fabric 26.3

Prism is a client-side Fabric mod that chains melee attack sequences against the player you aim at, with shield, potion, apple, cobweb, sprint, crit and movement techniques. This independent project is not an official Minecraft product and is not endorsed by Mojang or Microsoft. Only use automation where the server permits it.

## Install Prism 2.6

1. Use **Minecraft Java Edition 26.3**, Java 25 and Fabric Loader 0.20.1.
2. Download the **JAR asset** from [Releases](https://github.com/Waldas1981/idkminecrafttest2/releases) and install Fabric API 0.169.0+26.3. Place both JARs in your instance’s `mods` folder. Remove previous Prism versions first.
3. Test in a private world first. Settings are stored in `config/prism.properties`.

## HUD

A small readout in the top-left shows the current state (Scanning, Chasing, Fighting, Recovering), the target's name, health and distance, the active move, and your own health. It hides while a screen is open.

## Quick start

Open **`]` → Match kit**, close the panel, then **either hold Attack while aiming at a player, or turn on Hands ON and just look at them once**. Press **`@`** for all off. New profiles have no moves enabled.

## How targeting works

* A fight starts when your crosshair is on another living player. Nothing is chosen for you and no other player is acquired automatically.
* **Hearts are scanned continuously.** **Eat <60%** in the panel sets the health threshold (50/60/70/80%). Below it Prism prefers a golden apple, healing potion, Turtle Master, shield or back off before attacking, and it still uses those moves while out of reach. At 35% health or after a totem pop only recovery counts. You must carry the items and have the moves enabled.
* **Fast: ON** swings again as soon as the attack cooldown allows instead of waiting on the action delay. The cooldown is still a hard limit, so this is the true fastest swing rate the game permits.
* Once started, Prism keeps that same player for **5 seconds** after they break line of sight, leave reach or you look away. It attacks again as soon as they are back within **8 blocks**. After that grace it stops and waits for a new crosshair pick.
* Looking at a different player switches immediately. `@` stops at once.
* **Hands ON** (the default for a fresh install) needs no keyboard at all. Prism scans up to **100 blocks** for the **lowest-health visible player**, aims, walks, sprints, circles, jumps obstacles and attacks, and keeps chasing up to 64 blocks before giving up. **Hands OFF** needs Attack held, as before.
* **Reach is the game's, not ours.** Prism can detect a player 100 blocks away and chase, but every hit still lands only inside vanilla attack reach (about 3 blocks), because the server validates it. Nothing here can legally extend that.
* **Assist ON** eases the view onto the engaged player, so hits keep landing while hands-free. **Assist OFF** leaves the camera to you; retention still works, but hits only land when you aim.

## Moves

**Sword**
* **Sword combo** — three hits with a sprint reset.
* **Knockback** — sprint hit, then a follow-up.
* **Jump crit** — jump and swing while falling, without sprinting.
* **Crit chain** — crit opener, knockback, then another hit.
* **W-tap** — sprint into a charged hit.
* **Backstep** — hit, step back, sprint in and hit.
* **Strafe** — circle sideways while hitting.
* **Shield break** — axe hit, then a sword follow-up.
* **Totem tap** — hold a totem, then hit.

**Mace**
* **Mace smash** — switch to a mace, jump and strike while falling.
* **Mace > sword** — mace smash, then a sword follow-up.

**Carts**
* **TNT minecart** — rail on clear ground beside the player, TNT minecart, then strike the cart.
* **Cart > sword** — the same, then a sword hit on the player.

**Traps**
* **Cobweb** — place a cobweb on clear ground beside the player.
* **Web > hit** — the same, then hit the player.

**Defence**
* **Shield** — raise a shield and hold it.
* **Guard** — shield, crouch, then strike.
* **Crouch tap** — crouch, then hit.
* **Back off** — walk backwards until out of reach.
* **Golden apple** — eat the whole apple, then continue.
* **Healing potion** — drink or throw a healing or regeneration potion.
* **Turtle Master** — use a Turtle Master potion.
* **Escape pearl** — turn away from the player, look down and throw an ender pearl when in danger.
* **Auto shield** (background) — holds a shield between moves while the player is close.
* **Break cobweb** (background) — mines the cobweb you are standing in.
* **Totem of Undying** (background) — moves a totem into your offhand.

**Combo: ON** picks enabled moves that are ready and least recently tried. It prefers a shield break against a raised shield, a golden apple or back-off at half health, guard when hurt, a mace against a low-health player, and crouch or strafe for variety. **Combo: OFF** cycles enabled moves in fixed order. Nothing runs while the items it needs are missing.

## Movement and timing

* **Match kit** scans your whole inventory and enables every move it can run, plus Auto shield and Break cobweb. **All moves** enables everything.
* Prism takes items from storage slots 9–35 into an empty hotbar slot, and if the bar is full it swaps into the currently held slot instead of giving up. Auto shield uses a shield already in your hand or pulls one from storage.
* **Keybinds are scanned, not assumed:** Prism presses your own Use, Attack, Jump, Sneak and movement keys, and the panel footer shows the scanned Use/Attack/Jump/Sneak binds. Equip and placement use direct slot selection and game interactions rather than simulated number keys.
* **Walk: ON** drives movement: it sprints into range, circles the player instead of standing still, jumps when blocked or when the player is above, and backs away at low health. It ignores short ledges only when the ground is solid and free of lava, fire, magma, cactus, powder snow, campfires and berry bushes. You do not need to press movement keys.
* Prism also backs out of range when a **TNT minecart** is within four blocks of you.
* **Delay** is 1–10 client ticks plus 0–5 random ticks per action. Jumps and shield holds use short fixed holds. This changes pacing only; it is not an anti-cheat guarantee.

## Limits

* Every hit still needs your own crosshair on the player at that tick, so a server-side reach difference can cancel a swing.
* Shields only block when actually used, potions take time to drink, and eating holds you still. A pearl can throw you into worse terrain. Nothing here makes you invulnerable or guarantees survival, and automated play can be detected or punished by a server.
* TNT minecart placement needs clear ground near the player and reachable rails and minecarts.
* Local prediction is not a server acknowledgement. Plugins can reject placement or change reach.
* No damage, combo or survival outcome is guaranteed.
