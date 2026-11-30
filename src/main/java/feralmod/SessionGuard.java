package feralmod;
import dev.phonk.event.impl.ClientTickEvent;
import dev.phonk.event.system.Subscribe;
import feralmod.compat.Modules;
import feralmod.modules.*;
/** Input/automation from the local viewer must not act on a worker-owned session. */
public final class SessionGuard {
    @Subscribe public void tick(ClientTickEvent event) {
        if (!dev.phonk.pingbypass.PingBypassModules.isViewer()) return;
        for (var type : java.util.List.of(AdvancedSpawnProofer.class, SmartInv.class, SmartAutolog.class, PacketLogger.class)) {
            var module = Modules.get().get(type);
            if (module != null && module.isToggled()) module.disable();
        }
    }
}
