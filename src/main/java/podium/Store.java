package podium;

import com.destroystokyo.paper.profile.ProfileProperty;
import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import org.bukkit.entity.Player;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** data.json: the rankings, the skins of players on a podium, and the prizes owed to winners who were away. */
final class Store {

    record Skin(String value, String signature) {
    }

    private record Content(Map<String, Ranking.Saved> boards, Map<UUID, Skin> skins, Map<UUID, List<String>> owed) {
    }

    private static final Gson GSON = new Gson();

    private final Path file;
    private final Map<String, Ranking.Saved> boards = new ConcurrentHashMap<>();
    private final Map<UUID, Skin> skins = new ConcurrentHashMap<>();
    private final Map<UUID, List<String>> owed = new ConcurrentHashMap<>();
    private String written = "";

    Store(Path file) {
        this.file = file;
    }

    void read() throws IOException {
        if (!Files.exists(file)) return;
        try (Reader in = Files.newBufferedReader(file)) {
            Content c = GSON.fromJson(in, Content.class);
            boards.putAll(c.boards);
            skins.putAll(c.skins);
            owed.putAll(c.owed);
        } catch (IOException | JsonParseException | NullPointerException e) {
            // keep the file for the owner instead of writing over it, even if the server is only not allowed to read it
            Files.move(file, file.resolveSibling("data-damaged.json"), StandardCopyOption.REPLACE_EXISTING);
            throw new IOException(file + " could not be read and has been renamed to data-damaged.json", e);
        }
    }

    synchronized void write(Collection<Board> current) throws IOException {
        for (Board b : current) boards.put(b.id(), b.ranking().save());
        String text = GSON.toJson(new Content(boards, skins, owed));
        if (text.equals(written)) return;
        Files.createDirectories(file.getParent());
        Path part = file.resolveSibling(file.getFileName() + ".part");
        Files.writeString(part, text);
        Files.move(part, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        written = text;
    }

    void restore(Board board) {
        Ranking.Saved saved = boards.get(board.id());
        if (saved != null) board.ranking().load(saved);
    }

    /** The skin has to be kept while the player is here, a statue may need it after they leave. */
    void rememberSkin(Player p) {
        for (ProfileProperty property : p.getPlayerProfile().getProperties())
            if (property.getName().equals("textures")) skins.put(p.getUniqueId(), new Skin(property.getValue(), property.getSignature()));
    }

    Skin skin(UUID id) {
        return skins.get(id);
    }

    void forgetSkinsExcept(Collection<UUID> needed) {
        skins.keySet().retainAll(needed);
    }

    void owe(UUID id, List<String> commands) {
        owed.merge(id, commands, (a, b) -> {
            List<String> both = new ArrayList<>(a);
            both.addAll(b);
            return both;
        });
    }

    List<String> collect(UUID id) {
        List<String> commands = owed.remove(id);
        return commands == null ? List.of() : commands;
    }
}
