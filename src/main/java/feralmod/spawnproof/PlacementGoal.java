package feralmod.spawnproof;

import baritone.api.pathing.goals.Goal;
import baritone.api.pathing.goals.GoalBlock;
import net.minecraft.util.math.BlockPos;
import java.util.List;

/** Lambda-style build goal over an immutable, client-thread simulated set of viable viewpoints.
 * The pathfinding worker never reads the live world or mutates the player. */
public final class PlacementGoal implements Goal {
    private final List<GoalBlock> viewpoints;
    public PlacementGoal(List<BlockPos> positions) {
        if (positions.isEmpty()) throw new IllegalArgumentException("No valid placement viewpoints");
        viewpoints = positions.stream().map(GoalBlock::new).toList();
    }
    @Override public boolean isInGoal(int x, int y, int z) { return viewpoints.stream().anyMatch(g -> g.isInGoal(x, y, z)); }
    @Override public double heuristic(int x, int y, int z) { return viewpoints.stream().mapToDouble(g -> g.heuristic(x, y, z)).min().orElseThrow(); }
    @Override public String toString() { return "PlacementGoal[validatedViewpoints=" + viewpoints.size() + "]"; }
}
