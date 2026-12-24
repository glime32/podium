package podium;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

class TextsTest {

    private static final Pattern TAG = Pattern.compile("<(n|d|h|m|left|board|boards|rank|player|score|winners|period)>");

    private static YamlConfiguration read(String name) {
        return YamlConfiguration.loadConfiguration(new InputStreamReader(TextsTest.class.getResourceAsStream("/" + name), StandardCharsets.UTF_8));
    }

    private static List<String> tags(String text) {
        return TAG.matcher(text).results().map(r -> r.group(1)).sorted().toList();
    }

    @Test
    void bothLanguagesSayTheSameThings() {
        var en = read("lang/en.yml");
        var fr = read("lang/fr.yml");
        assertEquals(en.getKeys(false), fr.getKeys(false));
        for (String key : en.getKeys(false)) assertEquals(tags(en.getString(key)), tags(fr.getString(key)), key);
        for (String count : Count.names()) {
            assertTrue(en.contains("title-" + count), count);
            assertTrue(en.contains("unit-" + count), count);
            // "1 blocks" on a plaque
            assertTrue(en.getString("unit-" + count).equals("<n>") || en.contains("unit-" + count + "-one"), count);
        }
        for (Period p : Period.values()) {
            String name = p.name().toLowerCase(Locale.ROOT);
            assertTrue(p == Period.EVER || en.contains("this-" + name) && en.contains("last-" + name));
        }
    }

    /** A plaque is only written again when this says so. */
    @Test
    void aNewScoreIsANewText() {
        assertEquals(Messages.of("unit-blocks-mined", Messages.arg("n", 20)), Messages.of("unit-blocks-mined", Messages.arg("n", 20)));
        assertNotEquals(Messages.of("unit-blocks-mined", Messages.arg("n", 20)), Messages.of("unit-blocks-mined", Messages.arg("n", 21)));
    }

    @Test
    void theDefaultBoardsUseKnownCounts() {
        var boards = read("config.yml").getConfigurationSection("boards");
        for (String id : boards.getKeys(false)) assertTrue(Count.names().contains(boards.getString(id + ".count")), id);
    }

    @Test
    void scoresAreWrittenForPeople() {
        assertEquals("1 234 567", Count.group(1_234_567));
        assertEquals("5 min", Count.named("time-played").write(6_100));
        assertEquals("12 h 05", Count.named("time-played").write(20 * 60 * (12 * 60 + 5)));
        assertEquals("9 999 m", Count.named("distance").write(999_950));
        assertEquals("12 km", Count.named("distance").write(1_250_000));
        assertEquals(1234, Count.number("1,234.56"));
        assertEquals(1234, Count.number("1\u202f234"));
        assertEquals(0, Count.number("n/a"));
    }

    @Test
    void weeksStartOnMonday() {
        LocalDate sunday = LocalDate.of(2026, 12, 27);
        assertEquals(LocalDate.of(2026, 12, 21), Period.WEEK.start(sunday));
        assertEquals(LocalDate.of(2026, 12, 1), Period.MONTH.start(sunday));
        ZonedDateTime evening = sunday.atTime(21, 0).atZone(ZoneId.of("Europe/Paris"));
        assertEquals(3, Period.WEEK.left(evening).toHours());
        assertEquals(4, Period.MONTH.left(evening).toDays());
    }

    @Test
    void decimalsAreKeptOnlyWhenAsked() {
        assertEquals(1, Count.number("1.75"));
        assertEquals(175, Count.hundredths("1.75"));
        assertEquals(175, Count.hundredths("1,75"));
        assertEquals(123_456, Count.hundredths("1,234.56"));
        assertEquals(123_400, Count.hundredths("1,234"));
        assertEquals("0.05", Count.decimal(5));
        assertEquals("1.5", Count.decimal(150));
        assertEquals("1 234", Count.decimal(123_400));
    }

    @Test
    void headsTurnTheShortWay() {
        assertEquals(-20, Statue.wrap(340));
        assertEquals(170, Statue.wrap(-190));
        assertEquals(0, Statue.wrap(720));
    }
}
