package podium;

import io.papermc.paper.math.BlockPosition;
import io.papermc.paper.math.FinePosition;
import org.bukkit.block.BlockFace;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class LayoutTest {

    @ParameterizedTest
    @EnumSource(value = BlockFace.class, names = {"NORTH", "EAST", "SOUTH", "WEST"})
    void stepsAreSideBySideAndStatuesStandInTheMiddle(BlockFace facing) {
        Layout l = new Layout(-10, 64, 25, facing);
        Set<BlockPosition> all = new HashSet<>();
        int[] heights = {3, 2, 1};
        for (int i = 0; i < 3; i++) {
            int place = i;
            List<BlockPosition> step = l.step(place);
            assertEquals(4 * heights[i], step.size());
            for (BlockPosition p : step) assertTrue(all.add(p), "steps overlap");
            assertEquals(4, step.stream().filter(p -> l.isTop(place, p)).count());

            FinePosition s = l.statue(i);
            assertEquals(64 + heights[i], s.y());
            assertEquals(step.stream().mapToInt(BlockPosition::blockX).average().orElseThrow() + 0.5, s.x(), 1e-9);
            assertEquals(step.stream().mapToInt(BlockPosition::blockZ).average().orElseThrow() + 0.5, s.z(), 1e-9);
        }
    }

    @ParameterizedTest
    @EnumSource(value = BlockFace.class, names = {"NORTH", "EAST", "SOUTH", "WEST"})
    void plaquesAreOnTheSideThePublicSees(BlockFace facing) {
        Layout l = new Layout(3, 70, 8, facing);
        for (int i = 0; i < 3; i++) {
            FinePosition plaque = l.plaque(i), statue = l.statue(i);
            double front = (plaque.x() - statue.x()) * facing.getModX() + (plaque.z() - statue.z()) * facing.getModZ();
            assertEquals(1.01, front, 1e-9);
        }
        // from the front, the second is on the left: the cross product with the view direction tells the side
        FinePosition first = l.statue(0), second = l.statue(1);
        double viewX = -facing.getModX(), viewZ = -facing.getModZ();
        double right = (second.x() - first.x()) * -viewZ + (second.z() - first.z()) * viewX;
        assertEquals(-2, right, 1e-9);
    }
}
