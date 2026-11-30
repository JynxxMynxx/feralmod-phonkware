package feralmod.compat;
import net.minecraft.client.MinecraftClient;
import net.minecraft.network.packet.c2s.play.UpdateSelectedSlotC2SPacket;
public final class InvUtils {
    public static void swap(int slot, boolean back) {
        var mc = MinecraftClient.getInstance();
        if (slot < 0 || slot > 8 || mc.player == null || mc.getNetworkHandler() == null) return;
        mc.player.getInventory().setSelectedSlot(slot);
        mc.getNetworkHandler().sendPacket(new UpdateSelectedSlotC2SPacket(slot));
    }
}
