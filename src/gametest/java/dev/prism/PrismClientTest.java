package dev.prism;

import com.mojang.blaze3d.platform.InputConstants;
import dev.prism.bridge.Clicks;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;

/** Runs only in Loom's isolated client test directory, never in the distributed mod. */
public final class PrismClientTest implements FabricClientGameTest {

    @Override
    public void runTest(ClientGameTestContext context) {
        try (var world = context.worldBuilder().create()) {
            world.getConnection().waitForChunksDownload();
            context.waitForScreen(null);
            context.runOnClient(mc -> {
                if (!Clicks.class.isInstance(mc)) throw new AssertionError("Missing interaction mixin");
                var lock = Arrays.stream(mc.options.keyMappings)
                    .filter(key -> key.getName().equals("key.prism.lock"))
                    .findFirst()
                    .orElseThrow();
                var bindings = Bindings.scan(mc.options, lock);
                if (bindings.conflict() != null) throw new AssertionError(bindings.conflict());
            });
            context.getInput().pressKey(InputConstants.KEY_RBRACKET);
            context.waitFor(mc -> mc.gui.screen() instanceof Panel, 20);
            context.waitTicks(3);
            context.runOnClient(mc -> {
                if (!Prism.emergencyStop(mc)) throw new AssertionError("Stop not handled");
                var file = Path.of("config", "prism.properties");
                var saved = new Profile(file);
                if (!Files.exists(file) || saved.auto || saved.walk || saved.combo || !saved.enabled.isEmpty()) {
                    throw new AssertionError("Stop did not persist");
                }
            });
            context.waitForScreen(null);
        }
        System.out.println("Prism client smoke test passed");
    }
}
