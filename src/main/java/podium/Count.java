package podium;

import me.clip.placeholderapi.PlaceholderAPI;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Registry;
import org.bukkit.Statistic;
import org.bukkit.entity.Player;

import java.util.Arrays;
import java.util.List;
import java.util.function.ToLongFunction;

/** Something players can be ranked on: one of the game's own statistics, or any numeric placeholder. */
record Count(String id, ToLongFunction<Player> reader) {

    private static final class Blocks {
        static final List<Material> ALL = Registry.MATERIAL.stream().filter(Material::isBlock).toList();
    }

    private static final List<Count> BUILT_IN = List.of(
            new Count("blocks-mined", p -> {
                long sum = 0;
                for (Material m : Blocks.ALL) sum += p.getStatistic(Statistic.MINE_BLOCK, m);
                return sum;
            }),
            sum("mobs-killed", Statistic.MOB_KILLS),
            sum("players-killed", Statistic.PLAYER_KILLS),
            sum("fish-caught", Statistic.FISH_CAUGHT),
            sum("trades", Statistic.TRADED_WITH_VILLAGER),
            sum("time-played", Statistic.PLAY_ONE_MINUTE),
            sum("distance", Statistic.WALK_ONE_CM, Statistic.SPRINT_ONE_CM, Statistic.SWIM_ONE_CM, Statistic.AVIATE_ONE_CM));

    private static Count sum(String id, Statistic... statistics) {
        return new Count(id, p -> Arrays.stream(statistics).mapToLong(p::getStatistic).sum());
    }

    /** @return null if nothing has this name */
    static Count named(String id) {
        if (id.startsWith("%") && id.endsWith("%"))
            return Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI") ? new Count(id, p -> number(PlaceholderAPI.setPlaceholders(p, id))) : null;
        return BUILT_IN.stream().filter(c -> c.id.equals(id)).findFirst().orElse(null);
    }

    static List<String> names() {
        return BUILT_IN.stream().map(Count::id).toList();
    }

    boolean isPlaceholder() {
        return id.startsWith("%");
    }

    /** "1,234.5" and "1 234" are both numbers to a placeholder. */
    static long number(String text) {
        try {
            return (long) Double.parseDouble(text.replaceAll("[,\\s\\u00a0\\u202f]", ""));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** The score as written on a plaque, without its unit. */
    String write(long score) {
        return switch (id) {
            case "time-played" -> {
                long minutes = score / 1200;
                yield minutes < 60 ? minutes + " min" : "%d h %02d".formatted(minutes / 60, minutes % 60);
            }
            case "distance" -> score < 1_000_000 ? group(score / 100) + " m" : group(score / 100_000) + " km";
            default -> group(score);
        };
    }

    static String group(long n) {
        return String.format("%,d", n).replaceAll("[^\\d-]", " ");
    }
}
