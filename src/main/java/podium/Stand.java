package podium;

import io.papermc.paper.math.BlockPosition;
import io.papermc.paper.math.FinePosition;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.TextDisplay;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.time.ZonedDateTime;
import java.util.List;
import java.util.UUID;

/** A podium built in a world: three steps, three statues, three plaques and a title. Never saved with the chunk. */
final class Stand {

    /** Dark enough to be read on gold, iron and copper. */
    private static final TextColor INK = TextColor.color(0x24180C);

    private final World world;
    private final Layout layout;
    private final String board;
    private final Steps steps;
    private final Statue[] statues = new Statue[3];
    private final Text[] plaques = new Text[3];
    private final Text title;

    private final class Text {
        final FinePosition at;
        final double scale;
        TextDisplay display;
        Component shown;

        Text(FinePosition at, double scale) {
            this.at = at;
            this.scale = scale;
        }

        void show(Component text) {
            if (display == null || !display.isValid()) {
                display = world.spawn(at.toLocation(world).setRotation(layout.yaw(), 0), TextDisplay.class, d -> {
                    d.setPersistent(false);
                    d.setBillboard(Display.Billboard.FIXED);
                    d.setBackgroundColor(Color.fromARGB(0));
                    // the title is read against the sky, clouds included
                    d.setShadowed(this == title);
                    d.setLineWidth(1000);
                    d.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f((float) scale), new Quaternionf()));
                });
                shown = null;
            }
            if (text.equals(shown)) return;
            shown = text;
            // the server ignores a text it takes for the one already there, and it does not look at the arguments
            // of a translation: without the first line, "20 blocks" never becomes "21 blocks"
            display.text(Component.empty());
            display.text(text);
        }

        void remove() {
            if (display != null) display.remove();
        }
    }

    /** @param steps the blocks it is built with, null if nobody remembers */
    Stand(Plugin plugin, Store store, World world, Layout layout, String board, Steps steps) {
        this.world = world;
        this.layout = layout;
        this.board = board;
        this.steps = steps;
        for (int i = 0; i < 3; i++) {
            Location rest = layout.statue(i).toLocation(world).setRotation(layout.yaw(), 0);
            statues[i] = new Statue(plugin, store, rest, i == 0);
            plaques[i] = new Text(layout.plaque(i), Layout.PLAQUE_SCALE);
        }
        title = new Text(layout.title(), Layout.TITLE_SCALE);
    }

    /** Once a second, on the region of the podium. */
    void refresh(Board b, ZonedDateTime now) {
        List<Ranking.Place> top = b.ranking().top(3);
        boolean previous = top.isEmpty() && !b.ranking().last().isEmpty();
        if (previous) top = b.ranking().last();
        Component name = b.name().colorIfAbsent(NamedTextColor.GOLD), subtitle = b.subtitle(now, previous);
        title.show(subtitle.equals(Component.empty()) ? name : name.appendNewline().append(subtitle.colorIfAbsent(NamedTextColor.WHITE)));
        for (int i = 0; i < 3; i++) {
            Ranking.Place p = i < top.size() ? top.get(i) : null;
            statues[i].show(p, b.hand());
            plaques[i].show((p == null ? Messages.of("free") : Component.text(p.name()).appendNewline().append(b.written(p.score()))).colorIfAbsent(INK));
        }
    }

    boolean hasRoom() {
        for (int i = 0; i < 3; i++)
            for (BlockPosition p : layout.room(i)) {
                Block b = block(p);
                if (!b.isReplaceable() || b.isLiquid()) return false;
            }
        return true;
    }

    void build() {
        for (int i = 0; i < 3; i++)
            for (BlockPosition p : layout.step(i)) block(p).setType(steps.at(layout, i, p));
    }

    /** Takes away the blocks that are still the ones it was built with. */
    void takeDown(Steps steps) {
        removeEntities();
        for (int i = 0; i < 3; i++)
            for (BlockPosition p : layout.step(i))
                if (block(p).getType() == steps.at(layout, i, p)) block(p).setType(Material.AIR);
    }

    void removeEntities() {
        for (Statue s : statues) s.remove();
        for (Text t : plaques) t.remove();
        title.remove();
    }

    private Block block(BlockPosition p) {
        return world.getBlockAt(p.blockX(), p.blockY(), p.blockZ());
    }

    boolean has(Entity e) {
        UUID id = e.getUniqueId();
        for (Statue s : statues) if (s.is(id)) return true;
        return false;
    }

    World world() {
        return world;
    }

    Layout layout() {
        return layout;
    }

    String board() {
        return board;
    }

    Steps steps() {
        return steps;
    }

    /** Blocks of the steps, from config.yml when it was built. */
    record Steps(Material body, List<Material> tops) {
        Material at(Layout layout, int place, BlockPosition block) {
            return layout.isTop(place, block) ? tops.get(place) : body;
        }
    }
}
