package podium;

import io.papermc.paper.math.BlockPosition;
import io.papermc.paper.math.FinePosition;
import io.papermc.paper.math.Position;
import org.bukkit.block.BlockFace;

import java.util.ArrayList;
import java.util.List;

/**
 * Where everything goes. The origin is the corner between blocks at the bottom of the front face,
 * right in the middle. Each step is two blocks wide and two deep.
 *
 * @param facing where the statues look, towards the public
 */
record Layout(int x, int y, int z, BlockFace facing) {

    /** Seen from the front: second on the left, third on the right. */
    private static final int[] SIDE = {0, -2, 2};
    private static final int[] HEIGHT = {3, 2, 1};
    private static final int STATUE = 2;

    static final double PLAQUE_SCALE = 0.75;
    static final double TITLE_SCALE = 1.5;
    /** Height of a line of text of scale 1, in blocks. */
    private static final double LINE = 0.25;

    float yaw() {
        return switch (facing) {
            case WEST -> 90;
            case NORTH -> 180;
            case EAST -> -90;
            default -> 0;
        };
    }

    private FinePosition at(double right, double up, double back) {
        int fx = facing.getModX(), fz = facing.getModZ();
        return Position.fine(x + right * fz - back * fx, y + up, z - right * fx - back * fz);
    }

    /** Blocks of a step from the bottom up. Place 0 is the winner. */
    List<BlockPosition> step(int place) {
        return column(place, HEIGHT[place]);
    }

    /** What has to be empty before building: the step and the statue on top of it. */
    List<BlockPosition> room(int place) {
        return column(place, HEIGHT[place] + STATUE);
    }

    boolean isTop(int place, BlockPosition block) {
        return block.blockY() == y + HEIGHT[place] - 1;
    }

    private List<BlockPosition> column(int place, int height) {
        List<BlockPosition> blocks = new ArrayList<>();
        for (int up = 0; up < height; up++)
            for (int side = -1; side <= 0; side++)
                for (int back = 0; back <= 1; back++) {
                    FinePosition p = at(SIDE[place] + side + 0.5, up, back + 0.5);
                    blocks.add(Position.block((int) Math.floor(p.x()), y + up, (int) Math.floor(p.z())));
                }
        return blocks;
    }

    FinePosition statue(int place) {
        return at(SIDE[place], HEIGHT[place], 1);
    }

    /** Two lines of text in the middle of the top block of the step, just in front of it. */
    FinePosition plaque(int place) {
        return at(SIDE[place], HEIGHT[place] - 0.5 - LINE * PLAQUE_SCALE, -0.01);
    }

    FinePosition title() {
        return at(0, HEIGHT[0] + STATUE + 0.35, 1);
    }
}
