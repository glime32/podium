package podium;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.tree.LiteralCommandNode;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.JoinConfiguration;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.function.BiFunction;
import java.util.logging.Level;
import java.util.stream.Collectors;

public final class PodiumPlugin extends JavaPlugin implements Listener {

    private static final int READ_EVERY = 30;

    private volatile Map<String, Board> boards = Map.of();
    private volatile Stand.Steps steps;
    private Journal journal;
    private Store store;
    private Stands stands;
    private int seconds;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        journal = new Journal(getDataPath().resolve("journaux"), getPluginMeta().getVersion(), getLogger());
        store = new Store(getDataPath().resolve("data.json"));
        try {
            store.read();
        } catch (IOException e) {
            getLogger().log(Level.SEVERE, "Scores could not be read, starting from zero", e);
        }
        load();
        stands = new Stands(this, store);
        stands.read();
        journal.note("demarrage", "serveur", Bukkit.getName() + " " + Bukkit.getMinecraftVersion(), "classements", boards.size(), "podiums", stands.size());
        getServer().getPluginManager().registerEvents(this, this);
        getServer().getPluginManager().registerEvents(stands, this);
        getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS, e -> e.registrar().register(command(), "Podiums and rankings"));
        Bukkit.getGlobalRegionScheduler().runAtFixedRate(this, t -> second(), 20, 20);
        Bukkit.getAsyncScheduler().runAtFixedRate(this, t -> save(), 1, 1, TimeUnit.MINUTES);
        Bukkit.getAsyncScheduler().runAtFixedRate(this, t -> journal.write(), 5, 5, TimeUnit.SECONDS);
    }

    @Override
    public void onDisable() {
        journal.note("arret", "joueurs", Bukkit.getOnlinePlayers().size());
        journal.write();
        save();
        // nothing of a podium is saved with its chunk, and Folia refuses to take entities away while it stops
        if (!Bukkit.isStopping()) stands.removeEntities();
        Messages.close();
    }

    private void load() {
        reloadConfig();
        journal.on(getConfig().getBoolean("journal"));
        Messages.load(this);
        Map<String, Board> read = new LinkedHashMap<>();
        ConfigurationSection all = getConfig().getConfigurationSection("boards");
        for (String id : all == null ? Set.<String>of() : all.getKeys(false)) {
            ConfigurationSection c = all.getConfigurationSection(id);
            Board b = c == null ? null : Board.read(c, getLogger());
            if (b == null) continue;
            store.restore(b);
            read.put(id, b);
        }
        boards = Collections.unmodifiableMap(read);
        List<Material> tops = new ArrayList<>();
        for (String name : getConfig().getStringList("steps.tops")) tops.add(block(name, Material.GOLD_BLOCK));
        while (tops.size() < 3) tops.add(Material.GOLD_BLOCK);
        steps = new Stand.Steps(block(getConfig().getString("steps.body"), Material.POLISHED_DEEPSLATE), List.copyOf(tops));
        getLogger().info("Boards: " + String.join(", ", read.keySet()));
    }

    private Material block(String name, Material otherwise) {
        Material m = Material.matchMaterial(name);
        if (m != null && m.isBlock()) return m;
        getLogger().warning("steps: \"" + name + "\" is not a block, using " + otherwise.getKey().getKey());
        return otherwise;
    }

    private void save() {
        try {
            store.write(boards.values());
        } catch (IOException e) {
            getLogger().log(Level.SEVERE, "Scores could not be saved", e);
            journal.error("sauvegarde", e);
        }
    }

    private void second() {
        LocalDate today = LocalDate.now();
        for (Board b : boards.values()) if (b.ranking().isOver(today)) finish(b, today);
        if (seconds++ % READ_EVERY == 0) {
            store.forgetSkinsExcept(onPodiums());
            for (Player p : Bukkit.getOnlinePlayers()) p.getScheduler().run(this, t -> read(p), null);
        }
        stands.refresh();
    }

    /** Takes a player's current totals. Runs on the thread of the player. */
    private void read(Player p) {
        Map<String, Long> totals = new HashMap<>();
        for (Board b : boards.values()) {
            long total = totals.computeIfAbsent(b.count().id(), c -> b.count().reader().applyAsLong(p));
            b.ranking().see(p.getUniqueId(), p.getName(), total);
        }
        if (onPodiums().contains(p.getUniqueId())) store.rememberSkin(p);
    }

    private Set<UUID> onPodiums() {
        Set<UUID> ids = new HashSet<>();
        for (Board b : boards.values()) {
            b.ranking().top(3).forEach(p -> ids.add(p.id()));
            b.ranking().last().forEach(p -> ids.add(p.id()));
        }
        return ids;
    }

    private void finish(Board b, LocalDate today) {
        List<Ranking.Place> winners = b.ranking().turn(today, Bukkit.getOnlinePlayers().stream().map(Player::getUniqueId).collect(Collectors.toSet()));
        getLogger().info("Board \"" + b.id() + "\" starts again. Winners: " + (winners.isEmpty() ? "nobody"
                : winners.stream().map(w -> w.name() + " (" + w.score() + ")").collect(Collectors.joining(", "))));
        journal.note("periode_fin", "classement", b.id(), "duree", b.period().name(), "gagnants", winners.size(),
                "absents", winners.stream().filter(w -> Bukkit.getPlayer(w.id()) == null).count(), "joueurs", Bukkit.getOnlinePlayers().size());
        if (winners.isEmpty()) return;
        List<Component> names = new ArrayList<>();
        for (int i = 0; i < winners.size(); i++) {
            Ranking.Place w = winners.get(i);
            names.add(Messages.of("winner", Messages.arg("rank", i + 1), Messages.arg("player", w.name()), Messages.piece("score", b.written(w.score()))));
            List<String> prize = b.prizes().get(i);
            if (prize.isEmpty()) continue;
            Player p = Bukkit.getPlayer(w.id());
            if (p != null) give(p, prize);
            else store.owe(w.id(), prize);
        }
        Bukkit.broadcast(Messages.of("finished", Messages.piece("board", b.name()),
                Messages.piece("winners", Component.join(JoinConfiguration.commas(true), names))));
    }

    private void give(Player p, List<String> commands) {
        Bukkit.getGlobalRegionScheduler().execute(this, () -> {
            for (String c : commands) Bukkit.dispatchCommand(Bukkit.getConsoleSender(), c.replace("<player>", p.getName()));
        });
    }

    @EventHandler
    public void join(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        read(p);
        List<String> owed = store.collect(p.getUniqueId());
        if (owed.isEmpty()) return;
        p.getScheduler().runDelayed(this, t -> {
            journal.note("prix_en_retard", "commandes", owed.size());
            p.sendMessage(Messages.of("late-prize"));
            give(p, owed);
        }, () -> store.owe(p.getUniqueId(), owed), 60);
    }

    @EventHandler
    public void quit(PlayerQuitEvent e) {
        read(e.getPlayer());
    }

    void sendTop(Audience to, Board b) {
        List<Ranking.Place> top = b.ranking().top(10);
        to.sendMessage(Messages.of("top", Messages.piece("board", b.name()), Messages.piece("period", b.subtitle(ZonedDateTime.now(), false))));
        if (top.isEmpty()) to.sendMessage(Messages.of("top-empty"));
        for (int i = 0; i < top.size(); i++) to.sendMessage(line(b, i + 1, top.get(i).name(), top.get(i).score()));
        if (to instanceof Player p && b.ranking().rank(p.getUniqueId()) > 10)
            to.sendMessage(line(b, b.ranking().rank(p.getUniqueId()), p.getName(), b.ranking().score(p.getUniqueId())));
    }

    private static Component line(Board b, int rank, String name, long score) {
        return Messages.of("top-line", Messages.arg("rank", rank), Messages.arg("player", name), Messages.piece("score", b.written(score)));
    }

    private LiteralCommandNode<CommandSourceStack> command() {
        return Commands.literal("podium")
                .then(Commands.literal("top").requires(s -> s.getSender().hasPermission("podium.top"))
                        .executes(c -> {
                            boards.values().stream().findFirst().ifPresent(b -> sendTop(c.getSource().getSender(), b));
                            return Command.SINGLE_SUCCESS;
                        })
                        .then(onBoard((s, b) -> {
                            sendTop(s.getSender(), b);
                            return null;
                        })))
                .then(Commands.literal("create").requires(PodiumPlugin::isAdmin)
                        .then(onBoard((s, b) -> stands.create(s.getLocation(), b.id()) ? Messages.of("created") : Messages.of("no-room"))))
                .then(Commands.literal("remove").requires(PodiumPlugin::isAdmin).executes(c -> {
                    String removed = stands.remove(c.getSource().getLocation());
                    c.getSource().getSender().sendMessage(Messages.of(removed == null ? "none-near" : "removed"));
                    return Command.SINGLE_SUCCESS;
                }))
                .then(Commands.literal("finish").requires(PodiumPlugin::isAdmin)
                        .then(onBoard((s, b) -> {
                            finish(b, LocalDate.now());
                            return Messages.of("done");
                        })))
                .then(Commands.literal("reload").requires(PodiumPlugin::isAdmin).executes(c -> {
                    try {
                        new YamlConfiguration().load(getDataPath().resolve("config.yml").toFile());
                    } catch (IOException | InvalidConfigurationException e) {
                        // reading it anyway would leave no board at all
                        c.getSource().getSender().sendMessage(Component.text("config.yml: " + e.getMessage(), NamedTextColor.RED));
                        return 0;
                    }
                    save();
                    load();
                    c.getSource().getSender().sendMessage(Messages.of("reloaded"));
                    return Command.SINGLE_SUCCESS;
                }))
                .build();
    }

    private static boolean isAdmin(CommandSourceStack source) {
        return source.getSender().hasPermission("podium.admin");
    }

    /** An argument naming a board, then something to do with it. The answer may be null. */
    private RequiredArgumentBuilder<CommandSourceStack, String> onBoard(BiFunction<CommandSourceStack, Board, Component> action) {
        return Commands.argument("board", StringArgumentType.word())
                .suggests((c, s) -> {
                    boards.keySet().forEach(s::suggest);
                    return s.buildFuture();
                })
                .executes(c -> {
                    Board b = board(StringArgumentType.getString(c, "board"));
                    Component answer = b == null ? Messages.of("no-board", Messages.arg("boards", String.join(", ", boards.keySet())))
                            : action.apply(c.getSource(), b);
                    if (answer != null) c.getSource().getSender().sendMessage(answer);
                    return b == null ? 0 : Command.SINGLE_SUCCESS;
                });
    }

    Board board(String id) {
        return boards.get(id);
    }

    Stand.Steps steps() {
        return steps;
    }

    Journal journal() {
        return journal;
    }
}
