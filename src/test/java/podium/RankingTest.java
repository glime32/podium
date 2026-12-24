package podium;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class RankingTest {

    private static final LocalDate TUESDAY = LocalDate.of(2026, 12, 22), MONDAY_AFTER = LocalDate.of(2026, 12, 28);
    private static final UUID ANA = new UUID(0, 1), BEN = new UUID(0, 2), CLO = new UUID(0, 3), DAN = new UUID(0, 4);

    private final Ranking week = new Ranking("blocks-mined", Period.WEEK, TUESDAY);

    private static List<String> names(List<Ranking.Place> places) {
        return places.stream().map(p -> p.name() + " " + p.score()).toList();
    }

    @Test
    void onlyCountsWhatWasDoneDuringThePeriod() {
        week.see(ANA, "Ana", 50_000);
        assertEquals(List.of(), week.top(3), "a lifetime total is not a score");
        week.see(ANA, "Ana", 50_120);
        week.see(BEN, "Ben", 0);
        week.see(BEN, "Ben", 300);
        assertEquals(List.of("Ben 300", "Ana 120"), names(week.top(3)));
        assertEquals(2, week.rank(ANA));
        assertEquals(0, week.rank(CLO));
    }

    @Test
    void closingAPeriodKeepsTheWinnersUntilSomebodyScoresAgain() {
        week.see(ANA, "Ana", 0);
        week.see(ANA, "Ana", 10);
        week.see(BEN, "Ben", 0);
        week.see(BEN, "Ben", 30);
        assertFalse(week.isOver(TUESDAY.plusDays(5)));
        assertTrue(week.isOver(MONDAY_AFTER));

        assertEquals(List.of("Ben 30", "Ana 10"), names(week.turn(MONDAY_AFTER, Set.of(ANA))));
        assertFalse(week.isOver(MONDAY_AFTER));
        assertEquals(List.of(), week.top(3));
        assertEquals(List.of("Ben 30", "Ana 10"), names(week.last()));

        week.see(ANA, "Ana", 14);
        assertEquals(List.of("Ana 4"), names(week.top(3)), "goes on from the total at the turn");
        week.see(BEN, "Ben", 30);
        week.see(BEN, "Ben", 31);
        assertEquals(1, week.score(BEN), "was away, starts again from their total");
    }

    @Test
    void anEmptyPeriodDoesNotEraseTheLastWinners() {
        week.see(ANA, "Ana", 0);
        week.see(ANA, "Ana", 1);
        week.turn(MONDAY_AFTER, Set.of());
        assertEquals(List.of(), week.turn(MONDAY_AFTER.plusWeeks(1), Set.of()));
        assertEquals(List.of("Ana 1"), names(week.last()));
    }

    @Test
    void lifetimeBoardsNeverStartAgain() {
        Ranking ever = new Ranking("distance", Period.EVER, TUESDAY);
        ever.see(ANA, "Ana", 900);
        assertEquals(List.of("Ana 900"), names(ever.top(3)));
        assertFalse(ever.isOver(LocalDate.of(2090, 1, 1)));
    }

    @Test
    void aStatisticSetBackByAnAdminNeverGivesANegativeScore() {
        week.see(ANA, "Ana", 500);
        week.see(ANA, "Ana", 20);
        week.see(ANA, "Ana", 25);
        assertEquals(5, week.score(ANA));
    }

    @Test
    void theThreeBestAreAlwaysTheOnesAFullSortWouldGive() {
        Random random = new Random(7);
        Ranking ever = new Ranking("distance", Period.EVER, TUESDAY);
        Map<String, Long> all = new HashMap<>();
        for (int i = 0; i < 5000; i++) {
            int n = random.nextInt(40);
            // sometimes lower than before: a balance goes down too
            long total = random.nextInt(60);
            ever.see(new UUID(1, n), "P" + n, total);
            all.put("P" + n, total);
            List<String> expected = all.entrySet().stream().filter(e -> e.getValue() > 0)
                    .sorted(Map.Entry.<String, Long>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()))
                    .map(e -> e.getKey() + " " + e.getValue()).toList();
            assertEquals(expected.stream().limit(3).toList(), names(ever.top(3)));
            assertEquals(expected.stream().limit(10).toList(), names(ever.top(10)));
        }
    }

    @Test
    void savedScoresComeBackOnlyIfTheBoardStillMeansTheSame() {
        week.see(DAN, "Dan", 0);
        week.see(DAN, "Dan", 7);
        Ranking same = new Ranking("blocks-mined", Period.WEEK, TUESDAY), other = new Ranking("blocks-mined", Period.DAY, TUESDAY);
        same.load(week.save());
        other.load(week.save());
        assertEquals(List.of("Dan 7"), names(same.top(3)));
        assertEquals(List.of(), other.top(3));
    }
}
