package lt.gulagas.tasks;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.ChatColor;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

final class GulagStyle {
    static final String LINE = "&8&m────────────────────────";
    private static final String PREFIX = "&5✦ &dGulagas &8» &7";

    private GulagStyle() {
    }

    static String color(String text) {
        return ChatColor.translateAlternateColorCodes('&', text);
    }

    static Component component(String text) {
        return LegacyComponentSerializer.legacyAmpersand().deserialize(text)
                .decoration(TextDecoration.ITALIC, false);
    }

    static Component title(String name) {
        return component("&5✦ &f" + name);
    }

    static String message(String text) {
        return color(PREFIX + text);
    }

    static void decorate(ItemMeta meta, String name, String category, String... content) {
        meta.displayName(component("&d&l" + name.toUpperCase(Locale.ROOT)));
        List<Component> lore = new ArrayList<>();
        lore.add(component(LINE));
        lore.add(component("&8" + category.toUpperCase(Locale.ROOT)));
        lore.add(Component.empty());
        for (String line : content) {
            lore.add(component(line));
        }
        lore.add(component(LINE));
        meta.lore(lore);
    }
}