# Prism — a PvP brain for Fabric 26.3

Prism is a client-side Fabric mod that chains melee attack sequences against the player you aim at, with shield, potion, apple, cobweb, sprint, crit and movement techniques. This independent project is not an official Minecraft product and is not endorsed by Mojang or Microsoft. Only use automation where the server permits it.

## Install Prism 2.9

1. Use **Minecraft Java Edition 26.3**, Java 25 and Fabric Loader 0.20.1.
2. Download the **JAR asset** from [Releases](https://github.com/Waldas1981/idkminecrafttest2/releases) and install Fabric API 0.169.0+26.3. Place both JARs in your instance’s `mods` folder. Remove previous Prism versions first.
3. Test in a private world first. Settings are stored in `config/prism.properties`.

## HUD

A small readout in the top-left shows the current state (Scanning, Chasing, Fighting, Healing, Dodging, Breaking out, Water clutch), the target's name, health and distance, the active move, your own health, kills, deaths, players within 100 blocks, the item in your hand and the reason for the current choice. It hides while a screen is open, and **Mind → HUD** turns it off.

## The mathematics inside

**Bayesian opponent model.** Every habit is a Beta(α, β) posterior, not a running average. Alpha and beta counts are discounted by 0.97 per observation, so roughly the last 30 windows (about six seconds of fighting) dominate. The posterior gives a mean *and* a spread; the spread is shown as `±` and makes the planner defensive until it has actually seen enough. Persistence stores α/β pairs, so a profile survives a restart.

**UCB1-Tuned learner.** Each (situation, move) arm keeps a reward mean, its sample variance and a Beta success rate. Selection maximises

    mean + sqrt( ln(N+1)/n · min(1/4, V) ),   V = variance + sqrt(2·ln(N+1)/n)

so it explores arms whose payoff is genuinely uncertain rather than adding a flat bonus. A Thompson sampler over the Beta success rate is available for variety. The table lives in `config/prism.learning`.

**Kill odds.** Hit chance comes from reach falloff, aim error and target speed. From that:

* `killProbability(p, n) = 1 − (1 − p)ⁿ`
* `swingsToKill = ceil(health / damage)`
* `survivalProbability` sums a binomial tail: the chance of taking fewer than the lethal number of hits in n enemy swings
* `trade` compares *our* time to kill against *their* time to kill, positive when we win the race

**Geometry.** Target lead solves the intercept quadratic `|P + Vt| = st` for the first positive root; circling direction is the cross product of their look vector and our relative position, so it flanks the side they are not facing, flipping every two seconds.

Open the **Math** tab to see these live: hit chance, aim error, both DPS estimates, the trade term, kill odds in three swings, swings needed, survival odds, the opponent's posteriors and the learner's arms. Every number there is recomputed each tick — the tests assert the formulas (`bayes`, `maths`, `learnerMath`, `planning`, `prediction`).

## The mind, in detail

Three layers feed the choice:

1. **Prediction.** `Predict` scores a swing from geometry: the cubic falloff at the edge of reach, the current aim error in degrees, and the target's speed. It then compares *time to kill them* against *time to die*, so a 20-heart trade at 2 blocks is not treated like a 4-heart one.
2. **Opponent model.** `Foe` keeps a per-player profile from what the client can actually see: how often they land hits, how much they shield, whether they crit, whether they retreat, and the range they prefer. Values are exponentially weighted, so the last few seconds dominate. A shielder above 35% pushes axe and mace up; a runner above 35% pushes web and carts up; a heavy swinger pushes backstep and shield up.
3. **Learning.** `Learner` is a contextual UCB1-Tuned bandit over (situation, move), with a Beta success estimate per arm. The situation is coarse on purpose — health band, reach, shield, runner — so it generalises instead of memorising one fight. Each finished sequence is rewarded by damage dealt minus damage taken, and the table is saved to `config/prism.learning`, so the bot arrives smarter next session. `config/prism.opponents` stores the posterior counts.

Everything ends in one readable line: the HUD and the **Mind** tab show **Why:**, for example `shield 80% - axe first` or `HP 25% - heal first`. Turn **Learn** off in the Mind tab to freeze the table.

## The mind

Prism is not a fixed list of moves any more. Every tick a **utility brain** scores what matters most and does that one thing:

| Score | Action | When |
| --- | --- | --- |
| 120 | **Break out** | a cobweb has you trapped |
| 110 | **Water clutch** | you are falling more than three blocks with a water bucket |
| 100 | **Dodge** | a minecart or TNT is within four blocks |
| 55–96 | **Heal** | below the eat threshold, rising as health drops |
| 60 | **Fight** | the player is inside reach |
| 30–40 | **Chase** | the player is known but out of reach |

The previous action gets a small bonus so it does not dither between two near-equal choices. Healing loses points while the player is in reach, so you keep trading hits at 50% health but disengage and eat below roughly a third.

## Quick start

Open **`]` → Match kit**, close the panel, then **either hold Attack while aiming at a player, or turn on Hands ON and just look at them once**. Press **`@`** for all off. New profiles have no moves enabled.

**Mind** is the fifth tab: it holds **Auto tool**, **Water clutch** and **Path clear**, the HUD switch, the current brain state and your kill/death counters.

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

**Mind**
* **Auto tool** (background) — before mining, swaps to the fastest hotbar tool for that block, computed from each item's destroy speed.
* **Water clutch** (background) — in a fall over three blocks, looks down and places water under your feet.
* **Path clear** (background) — when a chase is blocked by plants, snow layers or crops, mines them with the best tool instead of pushing into them.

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
* **Break cobweb** (background) — mines the cobweb you are standing in, **equipping the best tool first**. A golden apple in your hand cannot break a web, so the tool always comes before the heal, even at 2 hearts; eating resumes as soon as you are free.
* **Totem of Undying** (background) — moves a totem into your offhand.

**Combo: ON** picks enabled moves that are ready and least recently tried. It prefers a shield break against a raised shield, a golden apple or back-off at half health, guard when hurt, a mace against a low-health player, and crouch or strafe for variety. **Combo: OFF** cycles enabled moves in fixed order. Nothing runs while the items it needs are missing.

## Movement and timing

* **Match kit** scans your whole inventory and enables every move it can run, plus Auto shield and Break cobweb. **All moves** enables everything.
* Prism takes items from storage slots 9–35 into an empty hotbar slot, and if the bar is full it swaps into the currently held slot instead of giving up. Auto shield uses a shield already in your hand or pulls one from storage.
* **Keybinds are scanned, not assumed:** Prism presses your own Use, Attack, Jump, Sneak and movement keys, and the panel footer shows the scanned Use/Attack/Jump/Sneak binds. Equip and placement use direct slot selection and game interactions rather than simulated number keys.
* **Walk: ON** drives movement: it sprints into range, circles the player instead of standing still, jumps when blocked or when the player is above, and backs away at low health. It ignores short ledges only when the ground is solid and free of lava, fire, magma, cactus, powder snow, campfires and berry bushes. You do not need to press movement keys.
* Prism also backs out of range when a **TNT minecart** or primed TNT is within four blocks of you.
* Chasing is blocked-aware: it jumps obstacles, and with **Path clear** on it mines soft blocks in front instead of grinding against them.
* While healing (brain action **Heal**) it backs away instead of walking into the player.
* **Delay** is 1–10 client ticks plus 0–5 random ticks per action. Jumps and shield holds use short fixed holds. This changes pacing only; it is not an anti-cheat guarantee.

## Stability

* The client tick body runs inside a guard: a failure inside Prism stops the current sequence and is logged, instead of crashing the game.
* Key state is released on pause, screen open, world change and `@`; the panel never leaves movement or attack keys held.
* `config/prism.properties` is written atomically and a corrupt or partial file falls back to defaults instead of breaking startup.

## What it is not

The model is not omniscient: it infers their aggression from your health drops and their position changes, so a fight where you take no damage teaches it little. Learning needs a few fights per situation before it is worth anything, and a bad early sample can mislead it until UCB explores past it. All data stays in your `config` folder; nothing is uploaded.

## Limits

* The best tool is chosen by destroy speed, not by enchantments or durability; a nearly broken tool may still be picked.
* A water clutch needs a free block face below you; in caves or over a void it will not fire.
* Every hit still needs your own crosshair on the player at that tick, so a server-side reach difference can cancel a swing.
* Shields only block when actually used, potions take time to drink, and eating holds you still. A pearl can throw you into worse terrain. Nothing here makes you invulnerable or guarantees survival, and automated play can be detected or punished by a server.
* TNT minecart placement needs clear ground near the player and reachable rails and minecarts.
* Local prediction is not a server acknowledgement. Plugins can reject placement or change reach.
* No damage, combo or survival outcome is guaranteed.
