# Prism — Crystal PvP for Fabric 26.3

**Experimental client preview.** The preview JAR was compiled with Java 25 against local API signatures, not the Minecraft client or the real Fabric classpath. It has not been launched in game. It may fail to load. The repository includes a Fabric Loom build for verification with the official dependencies.

## Install and controls

Use Minecraft Java Edition **26.3**, Java 25, Fabric Loader 0.20.1 and Fabric API 0.169.0+26.3. Put Fabric API and the Prism JAR in the instance's `mods` folder. Test in a disposable local world first. Only use automation on servers that permit it.

* In a world, press **[** or **]** to open the panel. Press either bracket or Esc to close. The game does not pause.
* Click a switch in **Chrystal**, **Utility**, **Advanced** or **Defense**. Hover for instructions. Everything starts off. Enabling a sequence selects it; **V** cycles enabled sequences. You can remap keys in Controls (panel hints show defaults).
* **Hold C** to run the selected sequence. Aim each step yourself and watch the action bar. Release C to stop or reset. **All off** clears the sequence and background options. Settings are stored in `config/prism.properties`.
* Delay is 1–10 client ticks, plus 0–5 optional random ticks. At 20 ticks per second that is 50–500 ms plus up to 250 ms. Aim checks, item use, cooldowns, latency and server rules can increase this. Timing variation is not an anti-cheat guarantee.

## What to expect

- **26 guided sequences.** Put required items in your hotbar. The mod changes your selected slot, triggers normal Minecraft input and waits for relevant crosshair targets. It does not steer, find opponents, calculate blast safety or confirm every placement. Release and retry if a step is refused. Switched slots stay selected.
- For **Hitcrystaling**, start on a player with a sword available, track the ground as they lift, then point at the obsidian and the resulting crystal. D-tap reuses the base; Butterfly needs another placement. Chainpopping repeats until released, not until a verified totem count. Th3bes requires **V** while holding **C** to confirm the pop yourself.
- Anchor sequences need a respawn anchor, glowstone and a non-glowstone slot. Use a dimension where anchors explode. Air Placing uses a solid support, not unsupported placement. For Safe Anchor, aim at a leg-height cover site between yourself and the anchor, then back at the anchor. Cover uses cobblestone, dirt or stone. No protection or damage outcome is guaranteed.
- Release forward for the tapping backstep. Jump Timing needs a targeted crystal. Dig down uses your current tool. Hold C throughout eating, drinking or shielding. Weakness uses splash potions. Pearl & reset uses half health or a recent occupied-to-empty offhand totem transition as a cue; manual removal can also trigger it.
- **Five background options.** Low ground, Firetick and Blast Protection IV are warnings only. Retoteming fills an empty offhand. Totem of Undying can replace another offhand item. Both use inventory swaps and can remain active between worlds until disabled. Double Handing also requires a hotbar totem after the offhand is filled.

## Build and verify

With a JDK 25 and network access to Gradle, Fabric and Minecraft repositories, run `./gradlew build` (`gradlew.bat build` on Windows), then `./gradlew runClient`. Output goes to `build/libs/`. `./gradlew profileTest` checks the option inventory, selection, delay bounds and persistence. Verify opening/closing, key release, inventory swaps and individual sequences in a private test world before relying on any build.
