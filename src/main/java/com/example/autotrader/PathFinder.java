package com.example.autotrader;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.registry.Registries;
import net.minecraft.world.World;

import java.util.*;
import java.util.function.Predicate;

/**
 * A* over the blocks the client has loaded. Every node is a "feet" block position.
 * Handles flat walking, 1-block step-ups, drops up to 3 blocks, and 1-high crawl
 * spaces (1x1 tunnels). Avoids fluids, fire, lava, cactus, cobwebs, magma etc.
 */
public final class PathFinder {
    private static final int MAX_NODES = 40000;
    private static final int MAX_FALL = 3;

    private static final Set<Block> HAZARDS = Set.of(
            Blocks.LAVA, Blocks.FIRE, Blocks.SOUL_FIRE, Blocks.CAMPFIRE, Blocks.SOUL_CAMPFIRE,
            Blocks.MAGMA_BLOCK, Blocks.CACTUS, Blocks.COBWEB, Blocks.SWEET_BERRY_BUSH,
            Blocks.POWDER_SNOW, Blocks.WITHER_ROSE, Blocks.POINTED_DRIPSTONE);

    private static final Direction[] DIRS =
            {Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST};

    private PathFinder() {}

    /** Can the player's body occupy this block (no collision, no fluid, no hazard)? */
    public static boolean passable(World w, BlockPos p) {
        if (!w.isChunkLoaded(p)) return false;
        BlockState s = w.getBlockState(p);
        if (HAZARDS.contains(s.getBlock())) return false;
        if (!s.getFluidState().isEmpty()) return false;
        VoxelShape shape = s.getCollisionShape(w, p);
        if (shape.isEmpty()) return true;
        // Carpets, moss carpet, snow layers, bottom slabs... are low enough to simply walk over (step height 0.6).
        return shape.getMax(Direction.Axis.Y) <= 0.6;
    }

    /** Approximate eye height above a feet block: standing, crouching or crawling. */
    public static double eyeHeight(World w, BlockPos n) {
        if (passable(w, n.up()) && passable(w, n.up(2))) return 1.62;
        if (passable(w, n.up())) return 1.27;
        return 0.4;
    }

    /** For debugging: what the bot thinks it is standing in / on. */
    public static String describe(World w, BlockPos feet) {
        return "feet=" + name(w, feet) + ", floor=" + name(w, feet.down()) + ", head=" + name(w, feet.up());
    }

    private static String name(World w, BlockPos p) {
        return Registries.BLOCK.getId(w.getBlockState(p).getBlock()).getPath();
    }

    private static boolean solidFloor(World w, BlockPos p) {
        if (!w.isChunkLoaded(p)) return false;
        BlockState s = w.getBlockState(p);
        return !HAZARDS.contains(s.getBlock()) && s.isSideSolidFullSquare(w, p, Direction.UP);
    }

    /** Feet block is free and there is solid ground below (head room NOT required: crawling is allowed). */
    public static boolean standable(World w, BlockPos p) {
        return passable(w, p) && solidFloor(w, p.down());
    }

    private record Node(BlockPos pos, double g, double f, Node parent) {}

    /**
     * @return list of feet positions to walk through (start excluded), an empty list if
     *         already within reach, or null if no path exists.
     */
    public static List<BlockPos> find(World w, BlockPos start, Vec3d goalPoint, double reach,
                                      Predicate<BlockPos> extraGoal) {
        PriorityQueue<Node> open = new PriorityQueue<>(Comparator.comparingDouble(Node::f));
        Map<BlockPos, Double> best = new HashMap<>();
        Set<BlockPos> closed = new HashSet<>();

        open.add(new Node(start, 0, h(start, goalPoint, reach), null));
        best.put(start, 0.0);
        int expanded = 0;

        while (!open.isEmpty() && expanded < MAX_NODES) {
            Node n = open.poll();
            if (!closed.add(n.pos)) continue;
            expanded++;

            if (isGoal(n.pos, goalPoint, reach) && extraGoal.test(n.pos)) return rebuild(n);

            for (Move m : neighbours(w, n.pos)) {
                if (closed.contains(m.to)) continue;
                double g = n.g + m.cost;
                Double old = best.get(m.to);
                if (old != null && old <= g) continue;
                best.put(m.to, g);
                open.add(new Node(m.to, g, g + h(m.to, goalPoint, reach), n));
            }
        }
        return null;
    }

    private static boolean isGoal(BlockPos p, Vec3d goal, double reach) {
        double dx = p.getX() + 0.5 - goal.x, dy = p.getY() + 1.0 - goal.y, dz = p.getZ() + 0.5 - goal.z;
        return dx * dx + dy * dy + dz * dz <= reach * reach;
    }

    private static double h(BlockPos p, Vec3d goal, double reach) {
        double dx = p.getX() + 0.5 - goal.x, dy = p.getY() + 1.0 - goal.y, dz = p.getZ() + 0.5 - goal.z;
        return Math.max(0, Math.sqrt(dx * dx + dy * dy + dz * dz) - reach);
    }

    private static List<BlockPos> rebuild(Node end) {
        LinkedList<BlockPos> out = new LinkedList<>();
        for (Node n = end; n.parent != null; n = n.parent) out.addFirst(n.pos);
        return out;
    }

    private record Move(BlockPos to, double cost) {}

    private static List<Move> neighbours(World w, BlockPos a) {
        List<Move> out = new ArrayList<>(8);
        boolean aTall = passable(w, a.up());

        for (Direction d : DIRS) {
            BlockPos b = a.offset(d);

            // flat walk (crawl if there is no head room at b)
            if (standable(w, b)) {
                out.add(new Move(b, passable(w, b.up()) ? 1.0 : 1.6));
                continue;
            }

            // step up one block (needs full head room, no crawling while jumping)
            BlockPos u = b.up();
            if (aTall && passable(w, a.up(2)) && standable(w, u) && passable(w, u.up())) {
                out.add(new Move(u, 2.0));
                continue;
            }

            // drop down up to MAX_FALL blocks
            if (passable(w, b) && passable(w, b.up())) {
                for (int i = 1; i <= MAX_FALL; i++) {
                    BlockPos p = b.down(i);
                    if (!passable(w, p)) break;
                    if (standable(w, p)) {
                        out.add(new Move(p, 1.0 + i * 0.7));
                        break;
                    }
                }
            }
        }
        return out;
    }
}
