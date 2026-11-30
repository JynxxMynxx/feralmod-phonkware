package feralmod.verification;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import dev.phonk.Phonk;
import feralmod.modules.*;

public final class AddonSmoke implements ClientModInitializer {
    @Override public void onInitializeClient() {
        ClientLifecycleEvents.CLIENT_STARTED.register(client -> {
            for (var type : java.util.List.of(ShulkerEview.class, AdvancedSpawnProofer.class,
                    UnfocusedInputGuard.class, SmartAutolog.class, SmartInv.class, PacketLogger.class)) {
                if (Phonk.moduleManager.getModuleByClass(type) == null) throw new AssertionError("Missing addon module " + type);
            }
            long count = Phonk.moduleManager.stream().filter(m -> m.getCategory() == dev.phonk.features.modules.Module.Category.FERALMOD).count();
            if (count != 6) throw new AssertionError("Expected six addon modules, got " + count);
            if (Phonk.moduleManager.stream().filter(m -> m.getName().equalsIgnoreCase("Limiter")).count() != 1)
                throw new AssertionError("Expected one shared Limiter");
            try {
                for (String name : java.util.List.of("net.minecraft.client.network.ClientPlayerInteractionManager",
                        "net.minecraft.client.network.ClientPlayerEntity", "baritone.api.BaritoneAPI")) Class.forName(name);
            } catch (ClassNotFoundException error) { throw new AssertionError(error); }
            var smart = Phonk.moduleManager.getModuleByClass(SmartInv.class);
            var lock = (dev.phonk.features.settings.Setting<Boolean>)smart.getSettingByName("lock-slot-1");
            lock.setValue(true);
            var saved = smart.toJson(); lock.setValue(false); smart.fromJson(saved);
            if (!lock.getValue()) throw new AssertionError("Smart Inv lock profile round trip failed");
            lock.setValue(false);
            var spawn = Phonk.moduleManager.getModuleByClass(AdvancedSpawnProofer.class);
            spawn.fromJson(spawn.toJson());
            Phonk.LOGGER.info("FERALMOD_ADDON_SMOKE_PASSED: six modules, one Limiter, startup complete");
            client.scheduleStop();
        });
    }
}
