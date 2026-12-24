package podium;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.BlockFace;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Mannequin;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.world.WorldLoadEvent;
import org.bukkit.event.world.WorldUnloadEvent;
import org.bukkit.inventory.EquipmentSlot;

import java.io.File;
import java.io.IOException;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.logging.Level;

/** The podiums placed in the worlds, listed in stands.yml. */
final class Stands implements Listener {

    private final PodiumPlugin plugin;
    private final Store store;
    private final File file;
    private final List<Stand> stands = new CopyOnWriteArrayList<>();
    /** Lines of the file whose world is not loaded, or that make no sense: written back as they are. */
    private final List<Map<?, ?>> away = new CopyOnWriteArrayList<>();

    Stands(PodiumPlugin plugin, Store store) {
        this.plugin = plugin;
        this.store = store;
        this.file = new File(plugin.getDataFolder(), "stands.yml");
    }

    void read() {
        for (Map<?, ?> line : YamlConfiguration.loadConfiguration(file).getMapList("stands")) add(line);
    }

    int size() {
        return stands.size();
    }

    private void add(Map<?, ?> line) {
        World world = Bukkit.getWorld(String.valueOf(line.get("world")));
        if (world == null) {
            away.add(line);
            return;
        }
        try {
            Layout layout = new Layout((int) line.get("x"), (int) line.get("y"), (int) line.get("z"), BlockFace.valueOf(String.valueOf(line.get("facing"))));
            stands.add(new Stand(plugin, store, world, layout, String.valueOf(line.get("board")), builtWith(line)));
        } catch (RuntimeException e) {
            away.add(line);
            plugin.getLogger().warning("stands.yml: line ignored, " + line);
        }
    }

    /** The blocks of its steps, null for a podium built before they were written down. */
    private static Stand.Steps builtWith(Map<?, ?> line) {
        if (!(line.get("tops") instanceof List<?> tops) || tops.size() != 3) return null;
        Material body = Material.matchMaterial(String.valueOf(line.get("body")));
        List<Material> found = tops.stream().map(t -> Material.matchMaterial(String.valueOf(t))).filter(Objects::nonNull).toList();
        return body == null || found.size() != 3 ? null : new Stand.Steps(body, found);
    }

    /** A protected spawn often keeps every creature out, and the server counts statues among them. */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void spawn(CreatureSpawnEvent e) {
        if (e.getEntity() instanceof Mannequin && e.getEntity().getScoreboardTags().contains(Statue.TAG)) e.setCancelled(false);
    }

    @EventHandler
    public void loaded(WorldLoadEvent e) {
        List<Map<?, ?>> lines = away.stream().filter(l -> e.getWorld().getName().equals(l.get("world"))).toList();
        away.removeAll(lines);
        lines.forEach(this::add);
    }

    /** The same world opened again is another object: its podiums go back to being lines of the file until then. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void unloaded(WorldUnloadEvent e) {
        for (Stand s : stands) {
            if (!s.world().equals(e.getWorld())) continue;
            stands.remove(s);
            s.removeEntities();
            away.add(line(s));
        }
    }

    private static Map<String, Object> line(Stand s) {
        Layout l = s.layout();
        Map<String, Object> line = new LinkedHashMap<>(Map.of("board", s.board(), "world", s.world().getName(), "x", l.x(), "y", l.y(), "z", l.z(),
                "facing", l.facing().name()));
        if (s.steps() != null) {
            line.put("body", s.steps().body().name());
            line.put("tops", s.steps().tops().stream().map(Material::name).toList());
        }
        return line;
    }

    private void write() {
        List<Map<?, ?>> lines = new ArrayList<>(away);
        for (Stand s : stands) lines.add(line(s));
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("stands", lines);
        try {
            yaml.save(file);
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "Could not write " + file, e);
        }
    }

    /** Once a second. Podiums in unloaded chunks have nothing to show. */
    void refresh() {
        ZonedDateTime now = ZonedDateTime.now();
        for (Stand s : stands) {
            Board b = plugin.board(s.board());
            if (b == null || !isLoaded(s)) continue;
            Bukkit.getRegionScheduler().execute(plugin, s.world(), s.layout().x() >> 4, s.layout().z() >> 4, () -> {
                if (isLoaded(s) && stands.contains(s)) s.refresh(b, now);
            });
        }
    }

    private static boolean isLoaded(Stand s) {
        Layout l = s.layout();
        for (int cx = l.x() - 4 >> 4; cx <= l.x() + 4 >> 4; cx++)
            for (int cz = l.z() - 4 >> 4; cz <= l.z() + 4 >> 4; cz++)
                if (!s.world().isChunkLoaded(cx, cz)) return false;
        return true;
    }

    /** Builds a podium three blocks in front of someone, facing them. Returns false if something is in the way. */
    boolean create(Location at, String board) {
        BlockFace ahead = switch (Math.floorMod(Math.round(at.getYaw() / 90), 4)) {
            case 0 -> BlockFace.SOUTH;
            case 1 -> BlockFace.WEST;
            case 2 -> BlockFace.NORTH;
            default -> BlockFace.EAST;
        };
        Layout layout = new Layout((int) Math.round(at.getX()) + ahead.getModX() * 3, at.getBlockY(),
                (int) Math.round(at.getZ()) + ahead.getModZ() * 3, ahead.getOppositeFace());
        Stand stand = new Stand(plugin, store, at.getWorld(), layout, board, plugin.steps());
        boolean room = stand.hasRoom();
        plugin.journal().note(room ? "podium_construit" : "refus", "regle", "6 blocs de large, 2 de profondeur, 5 de haut",
                "cause", room ? "aucune" : "pas assez de place", "classement", board);
        if (!room) return false;
        stand.build();
        stands.add(stand);
        write();
        plugin.getLogger().info("Podium \"" + board + "\" built in " + at.getWorld().getName() + " at " + layout.x() + " " + layout.y() + " " + layout.z());
        return true;
    }

    /** Removes the closest podium within ten blocks and returns its board, or null if there is none. */
    String remove(Location at) {
        Stand closest = null;
        double best = 100;
        for (Stand s : stands) {
            if (!s.world().equals(at.getWorld())) continue;
            double d = s.layout().title().toLocation(s.world()).distanceSquared(at);
            if (d < best) {
                best = d;
                closest = s;
            }
        }
        if (closest == null) return null;
        stands.remove(closest);
        closest.takeDown(closest.steps() == null ? plugin.steps() : closest.steps());
        write();
        plugin.getLogger().info("Podium \"" + closest.board() + "\" removed");
        return closest.board();
    }

    void removeEntities() {
        for (Stand s : stands)
            if (Bukkit.isOwnedByCurrentRegion(s.layout().title().toLocation(s.world()), 1)) s.removeEntities();
    }

    @EventHandler
    public void click(PlayerInteractEntityEvent e) {
        if (!(e.getRightClicked() instanceof Mannequin) || e.getHand() != EquipmentSlot.HAND) return;
        for (Stand s : stands)
            if (s.has(e.getRightClicked())) {
                e.setCancelled(true);
                Board b = plugin.board(s.board());
                if (b != null) plugin.sendTop(e.getPlayer(), b);
                return;
            }
    }
}
