package feralmod;

import dev.phonk.api.addon.AddonContext;
import dev.phonk.api.addon.PhonkwareAddon;
import dev.phonk.features.modules.Module.Category;
import feralmod.modules.*;

public final class Feralmod implements PhonkwareAddon {
    public static final Category CATEGORY = Category.FERALMOD;
    @Override public void initialize(AddonContext context) {
        context.register(new ShulkerEview());
        context.register(new AdvancedSpawnProofer());
        context.register(new UnfocusedInputGuard());
        context.register(new SmartAutolog());
        context.register(new SmartInv());
        PacketLogger logger = new PacketLogger();
        context.register(logger);
        logger.enable();
        context.subscribe(new PositionHotkeys());
        context.subscribe(new SessionGuard());
    }
}
