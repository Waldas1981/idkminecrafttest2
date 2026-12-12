# Prism — Crystal PvP for Fabric 26.3

**Experimental client preview.** The preview JAR was compiled with Java 25 against local API signatures, not the Minecraft client or the real Fabric classpath. It has not been launched in game. It may fail to load. The repository includes a Fabric Loom build for verification with the official dependencies.

## Install and controls

Use Minecraft Java Edition **26.3**, Java 25, Fabric Loader 0.20.1 and Fabric API 0.169.0+26.3. Put Fabric API and the Prism JAR in the instance's `mods` folder. Test in a disposable local world first. Only use automation on servers that permit it.

* In a world, press **[** or **]** to open the panel. Press either bracket or Esc to close. The game does not pause.
* **Advanced → Retoteming** opens the inventory, swaps a totem into your **physical right hand**, then closes it after a tick. In left-handed settings this is the offhand. It refills when that hand loses its totem and becomes empty. Changing hotbar slots deliberately is not a pop. A free hotbar slot is preferred when taking a totem from storage. With a full bar, the held item swaps into the source slot. A lone offhand totem can move to the right hand. Keep two or more to use both hands.
* **Auto: ON** runs enabled sequences without C. It is on for new profiles, with all moves initially off. **Upgrading from 0.1?** Turn Auto on in the panel once: older profiles start in manual mode. Changes persist in `config/prism.properties`. Use **All off** to disable all moves and Auto.
* Auto starts with your selected sequence and cycles enabled sequences while a visible opponent is within 4.5 blocks. It rotates your view, waits for crosshair matches, and skips stalled steps. The target is rechecked every tick. Only standard scoreboard teams count: **unassigned players count as opponents**, even if they are friends or in a plugin party. Creative players and spectators are excluded. Auto checks for nearby teammates before detonating a crystal or anchor; this cannot guarantee blast safety. Only enable moves you want to run repeatedly, particularly those that spend items or change terrain.
* With Auto off, **hold C** to run the selected sequence and aim each step yourself. With Auto on, C temporarily overrides it. **V** cycles manual selections. Controls can be remapped (panel hints show defaults).
* Delay is 1–10 client ticks, plus 0–5 optional random ticks. At 20 ticks per second that is 50–500 ms plus up to 250 ms. Aim checks, item use, cooldowns, latency and server rules can increase this. Timing variation is not an anti-cheat guarantee.

## What to expect

- **26 sequences.** Put required items in your hotbar. The mod changes your selected slot, triggers normal Minecraft input and waits for relevant crosshair targets. It cannot calculate blast safety or confirm every placement. Release and retry if a step is refused. Retoteming reselects the reserved totem slot after an automatic move when possible.
- For **Hitcrystaling**, start on a player with a sword available, track the ground as they lift, then point at the obsidian and the resulting crystal. D-tap reuses the base; Butterfly needs another placement. Chainpopping repeats until released, not until a verified totem count. Th3bes in manual mode uses **V** while holding **C** to confirm a pop. Auto uses visible totem disappearance as an approximation.
- Anchor sequences need a respawn anchor, glowstone and a non-glowstone slot. Use a dimension where anchors explode. Air Placing uses a solid support, not unsupported placement. For Safe Anchor, aim at a leg-height cover site between yourself and the anchor, then back at the anchor. Cover uses cobblestone, dirt or stone. No protection or damage outcome is guaranteed.
- In manual mode release forward for the tapping backstep. Jump Timing needs a targeted crystal. Dig down uses your current tool. Hold C throughout eating, drinking or shielding. Weakness uses splash potions. Pearl & reset uses half health or a recent occupied-to-empty offhand totem transition as a cue; manual removal can also trigger it.
- **Five background options.** Low ground, Firetick and Blast Protection IV are warnings only. Retoteming manages the right hand. Defense → Totem of Undying manages the offhand and can replace another offhand item. Both use inventory swaps and can remain active between worlds until disabled. Double Handing also requires a hotbar totem after the offhand is filled.

## Build and verify

With a JDK 25 and network access to Gradle, Fabric and Minecraft repositories, run `./gradlew build` (`gradlew.bat build` on Windows), then `./gradlew runClient`. Output goes to `build/libs/`. `./gradlew profileTest` checks the option inventory, selection, delay bounds and persistence. Verify opening/closing, key release, inventory swaps and individual sequences in a private test world before relying on any build.
