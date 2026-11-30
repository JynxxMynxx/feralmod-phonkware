package feralmod.spawnproof;

import net.minecraft.util.math.BlockPos;
import net.minecraft.block.BlockState;
import java.util.Set;
import java.util.function.BooleanSupplier;
import net.minecraft.util.hit.BlockHitResult;

/** Keeps Baritone linkage out of module loading when Baritone is not installed. */
public interface Navigation {
    default void configureTerrain(boolean breaking, boolean building, boolean dry, java.util.List<net.minecraft.item.Item> items) {}
    void moveTo(BlockPos feet);
    void moveToPlacement(java.util.List<BlockPos> feet);
    default boolean travelling() { return busy(); }
    default void retireRoute() {}
    default BlockPos feet() { return net.minecraft.client.MinecraftClient.getInstance().player.getBlockPos(); }
    default BlockPos viewpointFeet(double x, double y, double z) { return BlockPos.ofFloored(x, y, z); }
    void tick();
    boolean busy();
    boolean failed();
    boolean consumeRouteFailure();
    boolean safeToPlace();
    void requestPlacementPause(boolean requested);
    void debug(DebugReport report);
    String snapshot();
    boolean protects(BlockPos support);
    Set<BlockPos> drainChanges();
    Set<BlockPos> drainPlaced();
    void onServerUpdate(BlockPos pos, BlockState state);
    void onInteraction(BlockPos pos, boolean placement);
    String status();
    void close();
}
