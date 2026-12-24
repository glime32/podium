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
        return named(id, false);
    }

    /** With decimals, a placeholder is kept in hundredths and the id ends with "#2": the two never mix. */
    static Count named(String id, boolean decimals) {
        if (id.startsWith("%") && id.endsWith("%")) {
            if (!Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI")) return null;
            if (decimals) return new Count(id + "#2", p -> hundredths(PlaceholderAPI.setPlaceholders(p, id)));
            return new Count(id, p -> number(PlaceholderAPI.setPlaceholders(p, id)));
        }
        return BUILT_IN.stream().filter(c -> c.id.equals(id)).findFirst().orElse(null);
    }

    static List<String> names() {
        return BUILT_IN.stream().map(Count::id).toList();
    }

    boolean isPlaceholder() {
        return id.startsWith("%");
    }

    boolean isDecimal() {
        return id.endsWith("#2");
    }

    /** What a score of exactly one looks like. */
    long one() {
        return isDecimal() ? 100 : 1;
    }

    /** "1,234.5" and "1 234" are both numbers to a placeholder. */
    static long number(String text) {
        return (long) parse(text);
    }

    /** 1.75 is 175. "1,75" too: a comma before the last one or two digits cannot separate thousands. */
    static long hundredths(String text) {
        return Math.round(parse(text.strip().replaceFirst(",(\\d{1,2})$", ".$1")) * 100);
    }

    private static double parse(String text) {
        try {
            return Double.parseDouble(text.replaceAll("[,\\s\\u00a0\\u202f]", ""));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** 175 is "1.75", 150 is "1.5", 200 is "2". */
    static String decimal(long hundredths) {
        long rest = hundredths % 100;
        String whole = group(hundredths / 100);
        if (rest == 0) return whole;
        return whole + (rest % 10 == 0 ? "." + rest / 10 : (rest < 10 ? ".0" : ".") + rest);
    }

    /** The score as written on a plaque, without its unit. */
    String write(long score) {
        if (isDecimal()) return decimal(score);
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
