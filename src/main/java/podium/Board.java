package podium;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.ComponentLike;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;

import java.time.Duration;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Locale;
import java.util.logging.Logger;

/** A board from config.yml and its ranking. */
record Board(String id, Count count, Period period, Material hand, String title, String unit,
             List<List<String>> prizes, Ranking ranking) {

    /** @return null, with a line in the console, if the board cannot work */
    static Board read(ConfigurationSection c, Logger log) {
        String id = c.getName(), what = c.getString("count", "");
        Count count = Count.named(what, c.getBoolean("decimals", false));
        if (count == null) {
            log.warning("Board \"" + id + "\" ignored: " + (what.startsWith("%") ? "PlaceholderAPI is not installed"
                    : "count: \"" + what + "\" is not one of " + Count.names()));
            return null;
        }
        Period period = Period.WEEK;
        try {
            period = Period.valueOf(c.getString("every", "week").toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            log.warning("Board \"" + id + "\": every: \"" + c.getString("every") + "\" is not day, week, month or ever, using week");
        }
        Material hand = Material.matchMaterial(c.getString("hand", "air"));
        if (hand == null || !hand.isItem()) hand = Material.AIR;
        List<List<String>> prizes = List.of(c.getStringList("prizes.1"), c.getStringList("prizes.2"), c.getStringList("prizes.3"));
        return new Board(id, count, period, hand, c.getString("title"), c.getString("unit"), prizes,
                new Ranking(count.id(), period, LocalDate.now()));
    }

    Component name() {
        if (title != null) return MiniMessage.miniMessage().deserialize(title);
        return Messages.of(count.isPlaceholder() ? "title-other" : "title-" + count.id(), Messages.arg("board", id));
    }

    Component written(long score) {
        String n = count.write(score);
        if (unit != null) return MiniMessage.miniMessage().deserialize(unit, Placeholder.unparsed("n", n));
        return Messages.of("unit-" + (count.isPlaceholder() ? "other" : count.id()) + (score == count.one() ? "-one" : ""), Messages.arg("n", n));
    }

    /** Second line of the title: how long is left, or whose podium this still is. */
    Component subtitle(ZonedDateTime now, boolean previous) {
        // a balance or a level is a current value, not something counted since the beginning
        if (period == Period.EVER) return count.isPlaceholder() ? Component.empty() : Messages.of("ever");
        String which = period.name().toLowerCase(Locale.ROOT);
        return previous ? Messages.of("last-" + which) : Messages.of("this-" + which, Messages.piece("left", left(period.left(now))));
    }

    static Component left(Duration d) {
        ComponentLike days = Messages.arg("d", d.toDays()), hours = Messages.arg("h", d.toHoursPart());
        if (d.toDays() > 0) return Messages.of("left-days", days, hours);
        if (d.toHours() > 0) return Messages.of("left-hours", hours, Messages.arg("m", d.toMinutesPart()));
        return Messages.of("left-minutes", Messages.arg("m", Math.max(1, d.toMinutes())));
    }
}
