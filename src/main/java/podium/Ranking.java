package podium;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Scores of one board over one period. The game only keeps lifetime totals, so each player's
 * total at the start of the period is remembered and taken away.
 */
final class Ranking {

    record Place(UUID id, String name, long score) {
    }

    record Score(String name, long base, long total) {
        long value() {
            return total - base;
        }
    }

    /** What is written to disk. */
    record Saved(String count, Period period, String start, Map<UUID, Score> scores, List<Place> last) {
    }

    private final String count;
    private final Period period;
    private LocalDate start;
    private final Map<UUID, Score> scores = new HashMap<>();
    private List<Place> last = List.of();

    Ranking(String count, Period period, LocalDate today) {
        this.count = count;
        this.period = period;
        this.start = period.start(today);
    }

    /** A fresh reading of a player's lifetime total. The first one of a period sets where they start from. */
    synchronized void see(UUID id, String name, long total) {
        Score old = scores.get(id);
        long base = period == Period.EVER ? 0 : old == null ? total : Math.min(old.base, total);
        scores.put(id, new Score(name, base, total));
    }

    synchronized List<Place> top(int size) {
        return scores.entrySet().stream()
                .filter(e -> e.getValue().value() > 0)
                .map(e -> new Place(e.getKey(), e.getValue().name(), e.getValue().value()))
                .sorted(Comparator.comparingLong(Place::score).reversed().thenComparing(Place::name))
                .limit(size).toList();
    }

    synchronized long score(UUID id) {
        Score mine = scores.get(id);
        return mine == null ? 0 : mine.value();
    }

    /** Starts at 1, or 0 for a player who has not scored. */
    synchronized int rank(UUID id) {
        long mine = score(id);
        return mine <= 0 ? 0 : 1 + (int) scores.values().stream().filter(s -> s.value() > mine).count();
    }

    /** The podium of the previous period, shown until somebody scores in the new one. */
    synchronized List<Place> last() {
        return last;
    }

    synchronized boolean isOver(LocalDate today) {
        return period.start(today).isAfter(start);
    }

    /**
     * Closes the period and returns its winners. Players online go on from their current total,
     * the others are forgotten: their total cannot move before they come back.
     */
    synchronized List<Place> turn(LocalDate today, Set<UUID> online) {
        List<Place> winners = top(3);
        if (!winners.isEmpty()) last = winners;
        start = period.start(today);
        if (period != Period.EVER) {
            scores.keySet().retainAll(online);
            scores.replaceAll((id, s) -> new Score(s.name(), s.total(), s.total()));
        }
        return winners;
    }

    synchronized Saved save() {
        return new Saved(count, period, start.toString(), new HashMap<>(scores), new ArrayList<>(last));
    }

    /** Ignores scores of a board whose settings have changed since: they would not mean the same thing. */
    synchronized void load(Saved saved) {
        if (!count.equals(saved.count()) || period != saved.period()) return;
        start = LocalDate.parse(saved.start());
        scores.putAll(saved.scores());
        last = List.copyOf(saved.last());
    }
}
