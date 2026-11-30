package feralmod.spawnproof;

import feralmod.compat.InvUtils;
import feralmod.compat.Rotations;
import net.minecraft.block.*;
import net.minecraft.block.enums.SlabType;
import net.minecraft.client.MinecraftClient;
import net.minecraft.item.*;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.*;
import net.minecraft.world.RaycastContext;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/** Small printer interaction adapter. Phonkware supplies rotation-before-interaction ordering;
 * vanilla supplies sequenced interactions, hand selection and prediction. No forced movement inputs. */
public final class PlacementEngine {
    private static final MinecraftClient MC = MinecraftClient.getInstance();
    public record Supply(Block block, Hand hand, int slot) {}
    public record Candidate(BlockPos support, Supply supply, BlockHitResult hit, BlockState desired, float yaw, float pitch) {}
    public enum Outcome { CANCELLED, INVALID, AIM_MISMATCH, STATE_REJECTED, INTERACTION_ACCEPTED, INTERACTION_OTHER }
    private int queued;
    private int generation;
    public int queued() { return queued; }
    public void cancel() { generation++; queued = 0; Rotations.cancel(); }

    public Supply supply(List<Block> blocks) {
        for (Block block : blocks) {
            for (int i = 0; i < 9; i++) {
                ItemStack stack = MC.player.getInventory().getStack(i);
                if (stack.getItem() instanceof BlockItem item && item.getBlock() == block) return new Supply(block, Hand.MAIN_HAND, i);
            }
            if (MC.player.getOffHandStack().getItem() instanceof BlockItem item && item.getBlock() == block)
                return new Supply(block, Hand.OFF_HAND, -1);
        }
        return null;
    }

    public Candidate simulate(BlockPos support, Supply supply, double reach) {
        if (supply == null || MC.player == null || MC.world == null) return null;
        // Preserve the real pose. Unconditionally forcing sneak caused eye-height/input bugs.
        BlockHitResult hit = hitFrom(support, MC.player.getEyePos(), reach);
        if (hit == null) return null;
        Vec3d delta = hit.getPos().subtract(MC.player.getEyePos());
        float yaw = (float) Math.toDegrees(Math.atan2(delta.z, delta.x)) - 90;
        float pitch = (float) -Math.toDegrees(Math.atan2(delta.y, Math.hypot(delta.x, delta.z)));
        BlockState state = state(support, supply, hit, yaw, pitch);
        return state == null ? null : new Candidate(support.toImmutable(), supply, hit, state, yaw, pitch);
    }

    public Candidate simulate(BlockPos support, List<Block> blocks, double reach) {
        for (Block block : blocks) {
            Supply supplied = supply(List.of(block));
            Candidate candidate = simulate(support, supplied, reach);
            if (candidate != null) return candidate;
        }
        return null;
    }

    private BlockState state(BlockPos support, Supply supply, BlockHitResult hit, float yaw, float pitch) {
        ItemStack stack = supply.hand == Hand.OFF_HAND ? MC.player.getOffHandStack() : MC.player.getInventory().getStack(supply.slot);
        if (!(stack.getItem() instanceof BlockItem item) || item.getBlock() != supply.block) return null;
        float oldYaw = MC.player.getYaw(), oldPitch = MC.player.getPitch();
        try {
            MC.player.setYaw(yaw); MC.player.setPitch(pitch);
            ItemPlacementContext context = item.getPlacementContext(new ItemPlacementContext(MC.player, supply.hand, stack, hit));
            if (context == null || !context.getBlockPos().equals(support.up()) || !context.canPlace()) return null;
            BlockState desired = supply.block.getPlacementState(context);
            if (desired == null || !desired.canPlaceAt(MC.world, support.up())
                || desired.getBlock() instanceof SlabBlock && desired.get(SlabBlock.TYPE) != SlabType.BOTTOM
                || desired.getBlock() instanceof ButtonBlock && desired.get(net.minecraft.state.property.Properties.BLOCK_FACE) != net.minecraft.block.enums.BlockFace.FLOOR
                || !MC.world.canPlace(desired, support.up(), ShapeContext.of(MC.player))) return null;
            return desired;
        } finally { MC.player.setYaw(oldYaw); MC.player.setPitch(oldPitch); }
    }

    public static BlockHitResult hitFrom(BlockPos support, Vec3d eye, double reach) {
        if (MC.world == null) return null;
        var shape = MC.world.getBlockState(support).getOutlineShape(MC.world, support);
        if (shape.isEmpty()) return null;
        for (Box box : shape.getBoundingBoxes()) {
            // Shape-aware centre and inset grid points on the top surface.
            for (double x : new double[] {.5, .2, .8}) for (double z : new double[] {.5, .2, .8}) {
                Vec3d point = new Vec3d(support.getX() + MathHelper.lerp(x, box.minX, box.maxX),
                    support.getY() + box.maxY, support.getZ() + MathHelper.lerp(z, box.minZ, box.maxZ));
                if (eye.squaredDistanceTo(point) > reach * reach) continue;
                Vec3d direction = point.subtract(eye).normalize();
                BlockHitResult hit = MC.world.raycast(new RaycastContext(eye, point.add(direction.multiply(.002)),
                    RaycastContext.ShapeType.OUTLINE, RaycastContext.FluidHandling.NONE, MC.player));
                if (hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(support) && hit.getSide() == Direction.UP) return hit;
            }
        }
        return null;
    }

    public void submit(Candidate candidate, boolean rotate, BooleanSupplier valid, Consumer<Candidate> before,
                        Consumer<Outcome> done, DebugReport debug, int tick, double reach) {
        if (!dev.phonk.Phonk.packetBudget.allowAutomation(6, 1, 0, 0)) { done.accept(Outcome.CANCELLED); return; }
        if (queued != 0) { done.accept(Outcome.CANCELLED); return; }
        int token = generation;
        queued++;
        Runnable action = () -> {
             if (token != generation) return;
            try {
                if (!valid.getAsBoolean() || MC.player == null || MC.world == null || MC.interactionManager == null) { done.accept(Outcome.INVALID); return; }
                float yaw = rotate ? Rotations.serverYaw : MC.player.getYaw();
                float pitch = rotate ? Rotations.serverPitch : MC.player.getPitch();
                if (!Float.isFinite(yaw) || !Float.isFinite(pitch)) { done.accept(Outcome.CANCELLED); return; }
                Vec3d eye = MC.player.getEyePos();
                BlockHitResult actual = MC.world.raycast(new RaycastContext(eye,
                    eye.add(Vec3d.fromPolar(pitch, yaw).multiply(MC.player.getBlockInteractionRange())),
                    RaycastContext.ShapeType.OUTLINE, RaycastContext.FluidHandling.NONE, MC.player));
                if (debug != null) debug.event(tick, "aim support=" + candidate.support.toShortString() + ", actual="
                    + actual.getBlockPos().toShortString() + "/" + actual.getSide() + ", requested=" + candidate.yaw + "/" + candidate.pitch
                    + ", effective=" + yaw + "/" + pitch + ", pose=" + MC.player.getPose());
                if (actual.getType() != HitResult.Type.BLOCK || !actual.getBlockPos().equals(candidate.support) || actual.getSide() != Direction.UP
                    || actual.getPos().squaredDistanceTo(eye) > Math.pow(Math.min(reach, MC.player.getBlockInteractionRange()), 2)) { done.accept(Outcome.AIM_MISMATCH); return; }
                BlockState desired = state(candidate.support, candidate.supply, actual, yaw, pitch);
                if (desired == null) { done.accept(Outcome.STATE_REJECTED); return; }
                if (!dev.phonk.Phonk.packetBudget.allowAutomation(5, 1, 0, 0)) { done.accept(Outcome.CANCELLED); return; }
                var lease = dev.phonk.Phonk.swapManager.acquireLease("FeralmodPlacement", 50);
                if (lease == null) { done.accept(Outcome.CANCELLED); return; }
                int oldSlot = MC.player.getInventory().getSelectedSlot();
                try {
                    if (candidate.supply.hand == Hand.MAIN_HAND) InvUtils.swap(candidate.supply.slot, false);
                    Candidate refreshed = new Candidate(candidate.support, candidate.supply, actual, desired, yaw, pitch);
                    before.accept(refreshed); // register before prediction/send; never miss a fast server update
                    var result = MC.interactionManager.interactBlock(MC.player, candidate.supply.hand, actual);
                    if (result.isAccepted()) MC.player.swingHand(candidate.supply.hand);
                    if (debug != null) debug.event(tick, "Local interaction result=" + result + "; awaiting server observation, not proof of send/acceptance");
                    done.accept(result.isAccepted() ? Outcome.INTERACTION_ACCEPTED : Outcome.INTERACTION_OTHER);
                } finally { try { if (candidate.supply.hand == Hand.MAIN_HAND) InvUtils.swap(oldSlot, false); } finally { dev.phonk.Phonk.swapManager.release(lease); } }
            } finally { queued--; }
        };
        if (rotate) Rotations.rotate(candidate.yaw, candidate.pitch, 50, action); else action.run();
    }
}
