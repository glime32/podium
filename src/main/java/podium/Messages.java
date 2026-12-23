package podium;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.ComponentLike;
import net.kyori.adventure.text.minimessage.translation.Argument;
import net.kyori.adventure.text.minimessage.translation.MiniMessageTranslationStore;
import net.kyori.adventure.translation.GlobalTranslator;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** One file per language in lang/. Each player reads the language of their own client, on the plaques too. */
final class Messages {

    private static MiniMessageTranslationStore store;

    static void load(JavaPlugin plugin) {
        close();
        store = MiniMessageTranslationStore.create(Key.key("podium", "messages"));
        store.defaultLocale(Locale.ENGLISH);
        for (String lang : new String[]{"en", "fr"})
            if (!new File(plugin.getDataFolder(), "lang/" + lang + ".yml").exists())
                plugin.saveResource("lang/" + lang + ".yml", false);

        File[] files = new File(plugin.getDataFolder(), "lang").listFiles((d, name) -> name.endsWith(".yml"));
        for (File file : files == null ? new File[0] : files) {
            String lang = file.getName().replace(".yml", "");
            YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
            var builtIn = plugin.getResource("lang/" + lang + ".yml");
            if (builtIn != null)
                yaml.setDefaults(YamlConfiguration.loadConfiguration(new InputStreamReader(builtIn, StandardCharsets.UTF_8)));
            // a file written by an older version does not have the newer texts
            yaml.options().copyDefaults(true);
            Map<String, String> texts = new HashMap<>();
            for (String key : yaml.getKeys(true)) texts.put("podium." + key, yaml.getString(key));
            for (String key : yaml.getKeys(true)) if (key.startsWith("unit-")) texts.putIfAbsent("podium." + key + "-one", yaml.getString(key));
            store.registerAll(Locale.forLanguageTag(lang.replace('_', '-')), texts);
        }
        GlobalTranslator.translator().addSource(store);
    }

    static void close() {
        if (store != null) GlobalTranslator.translator().removeSource(store);
    }

    static Component of(String key, ComponentLike... arguments) {
        return Component.translatable("podium." + key, arguments);
    }

    static ComponentLike arg(String name, Object value) {
        return Argument.string(name, String.valueOf(value));
    }

    static ComponentLike piece(String name, ComponentLike value) {
        return Argument.component(name, value);
    }
}
