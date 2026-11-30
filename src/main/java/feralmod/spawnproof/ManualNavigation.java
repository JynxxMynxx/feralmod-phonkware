package feralmod.spawnproof;

import net.minecraft.block.BlockState;
import net.minecraft.util.math.BlockPos;
import java.util.List;
import java.util.Set;

/** No Baritone linkage or input ownership in walking-printer mode. */
public final class ManualNavigation implements Navigation {
    public void moveTo(BlockPos p) { throw new IllegalStateException("Manual mode cannot navigate"); }
    public void moveToPlacement(List<BlockPos> p) { throw new IllegalStateException("Manual mode cannot navigate"); }
    public void tick() {}
    public boolean busy() { return false; }
    public boolean failed() { return false; }
    public boolean consumeRouteFailure() { return false; }
    public boolean safeToPlace() { return true; }
    public void requestPlacementPause(boolean requested) {}
    public void debug(DebugReport report) {}
    public String snapshot() { return "manual=true, forcedInputs=none"; }
    public boolean protects(BlockPos p) { return false; }
    public Set<BlockPos> drainChanges() { return Set.of(); }
    public Set<BlockPos> drainPlaced() { return Set.of(); }
    public void onServerUpdate(BlockPos p, BlockState state) {}
    public void onInteraction(BlockPos p, boolean placement) {}
    public String status() { return "Walking printer"; }
    public void close() {}
}
