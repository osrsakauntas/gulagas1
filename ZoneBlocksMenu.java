package lt.gulagas.tasks;

import com.cryptomorin.xseries.XMaterial;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

public final class ZoneBlocksMenu implements TabExecutor, Listener {
    private static final List<String> BLOCKS = List.of(
            "STONE", "COBBLESTONE", "DEEPSLATE", "COBBLED_DEEPSLATE", "ANDESITE", "DIORITE",
            "GRANITE", "TUFF", "CALCITE", "DRIPSTONE_BLOCK", "NETHERRACK", "BASALT", "BLACKSTONE",
            "DIRT", "COARSE_DIRT", "ROOTED_DIRT", "GRASS_BLOCK", "PODZOL", "MYCELIUM",
            "MUD", "PACKED_MUD", "CLAY", "GRAVEL", "SAND", "RED_SAND", "SANDSTONE",
            "RED_SANDSTONE", "MOSS_BLOCK", "END_STONE", "OBSIDIAN", "CRYING_OBSIDIAN",
            "PRISMARINE", "DARK_PRISMARINE", "ICE", "PACKED_ICE", "BLUE_ICE",
            "COAL_ORE", "DEEPSLATE_COAL_ORE", "IRON_ORE", "DEEPSLATE_IRON_ORE",
            "COPPER_ORE", "DEEPSLATE_COPPER_ORE", "GOLD_ORE", "DEEPSLATE_GOLD_ORE",
            "DIAMOND_ORE", "DEEPSLATE_DIAMOND_ORE", "EMERALD_ORE", "DEEPSLATE_EMERALD_ORE",
            "REDSTONE_ORE", "DEEPSLATE_REDSTONE_ORE", "LAPIS_ORE", "DEEPSLATE_LAPIS_ORE",
            "NETHER_GOLD_ORE", "NETHER_QUARTZ_ORE", "ANCIENT_DEBRIS",
            "OAK_LOG", "SPRUCE_LOG", "BIRCH_LOG", "JUNGLE_LOG", "ACACIA_LOG", "DARK_OAK_LOG",
            "MANGROVE_LOG", "CHERRY_LOG", "PALE_OAK_LOG", "CRIMSON_STEM", "WARPED_STEM",
            "OAK_WOOD", "SPRUCE_WOOD", "BIRCH_WOOD", "JUNGLE_WOOD", "ACACIA_WOOD",
            "DARK_OAK_WOOD", "MANGROVE_WOOD", "CHERRY_WOOD", "PALE_OAK_WOOD",
            "CRIMSON_HYPHAE", "WARPED_HYPHAE",
            "STRIPPED_OAK_LOG", "STRIPPED_SPRUCE_LOG", "STRIPPED_BIRCH_LOG",
            "STRIPPED_JUNGLE_LOG", "STRIPPED_ACACIA_LOG", "STRIPPED_DARK_OAK_LOG",
            "STRIPPED_MANGROVE_LOG", "STRIPPED_CHERRY_LOG", "STRIPPED_PALE_OAK_LOG",
            "STRIPPED_CRIMSON_STEM", "STRIPPED_WARPED_STEM",
            "STRIPPED_OAK_WOOD", "STRIPPED_SPRUCE_WOOD", "STRIPPED_BIRCH_WOOD",
            "STRIPPED_JUNGLE_WOOD", "STRIPPED_ACACIA_WOOD", "STRIPPED_DARK_OAK_WOOD",
            "STRIPPED_MANGROVE_WOOD", "STRIPPED_CHERRY_WOOD", "STRIPPED_PALE_OAK_WOOD",
            "STRIPPED_CRIMSON_HYPHAE", "STRIPPED_WARPED_HYPHAE",
            "OAK_LEAVES", "SPRUCE_LEAVES", "BIRCH_LEAVES", "JUNGLE_LEAVES",
            "ACACIA_LEAVES", "DARK_OAK_LEAVES", "MANGROVE_LEAVES", "CHERRY_LEAVES",
            "PALE_OAK_LEAVES", "AZALEA_LEAVES", "FLOWERING_AZALEA_LEAVES",
            "OAK_PLANKS", "SPRUCE_PLANKS", "BIRCH_PLANKS", "JUNGLE_PLANKS",
            "ACACIA_PLANKS", "DARK_OAK_PLANKS", "MANGROVE_PLANKS", "CHERRY_PLANKS",
            "PALE_OAK_PLANKS", "CRIMSON_PLANKS", "WARPED_PLANKS",
            "MOSSY_COBBLESTONE", "MOSSY_STONE_BRICKS", "STONE_BRICKS", "CRACKED_STONE_BRICKS",
            "BRICKS", "NETHER_BRICKS", "END_STONE_BRICKS", "QUARTZ_BLOCK", "AMETHYST_BLOCK"
    );
    private final JavaPlugin plugin;
    private final GulagTasksPlugin tasks;
    private final Map<UUID, Draft> drafts = new HashMap<>();

    private static final class Draft {
        private final String name;
        private final ConfigurationSection settings = new YamlConfiguration().createSection("zone");
        private Location first;
        private Location second;

        private Draft(String name) {
            this.name = name;
            settings.set("mine-blocks", List.of());
            settings.set("spawn-blocks", List.of());
            settings.set("generate-blocks", false);
        }
    }

    public ZoneBlocksMenu(GulagTasksPlugin tasks, JavaPlugin plugin) {
        this.tasks = tasks;
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String permission = command.getName().equalsIgnoreCase("gulagas") ? "gulagas.admin" : "gulagtasks.admin";
        if (!sender.hasPermission(permission)) {
            sender.sendMessage(GulagStyle.message("&dNeturi leidimo &7valdyti gulago zonas."));
            return true;
        }
        if (!command.getName().equalsIgnoreCase("gulagblocks") && args.length >= 2
                && args[0].equalsIgnoreCase("zona") && args[1].equalsIgnoreCase("istrinti")) {
            if (args.length != 3) {
                sender.sendMessage(GulagStyle.message("Naudojimas: &f/" + label + " zona istrinti <zona>"));
                return true;
            }
            ConfigurationSection zones = plugin.getConfig().getConfigurationSection("gulagas.zones");
            String name = args[2];
            if (zones == null || !zones.getKeys(false).contains(name) || zone(name) == null) {
                sender.sendMessage(GulagStyle.message("Tokios gulago zonos &fnėra&7."));
                return true;
            }
            tasks.removeZoneCycle(name);
            zones.set(name, null);
            plugin.saveConfig();
            for (Player viewer : Bukkit.getOnlinePlayers()) {
                InventoryHolder holder = viewer.getOpenInventory().getTopInventory().getHolder();
                if ((holder instanceof MenuHolder menu && !menu.creating && menu.zone.equals(name))
                        || holder instanceof ListHolder) {
                    viewer.closeInventory();
                }
            }
            sender.sendMessage(GulagStyle.message("Zona &f" + name + " &7ištrinta. Pasaulio blokai nepakeisti."));
            return true;
        }
        if (!(sender instanceof Player player)) {
            sender.sendMessage(GulagStyle.message("Blokų lentelę gali atidaryti &ftik žaidėjas&7."));
            return true;
        }
        if (command.getName().equalsIgnoreCase("gulagblocks")) {
            if (args.length != 1) {
                player.sendMessage(GulagStyle.message("Naudojimas: &f/" + label + " <zona>"));
                return true;
            }
            if (zone(args[0]) == null) {
                player.sendMessage(GulagStyle.message("Tokios gulago zonos &fnėra&7."));
                return true;
            }
            open(player, args[0], 0, false);
            return true;
        }
        if (args.length == 0 || !args[0].equalsIgnoreCase("zona")) {
            player.sendMessage(GulagStyle.message("Naudok &f/gulagas zona &8[&fsukurti <pavadinimas>&8|&fblokai <zona>&8|&fistrinti <zona>&8]"));
            return true;
        }
        handleZone(player, Arrays.copyOfRange(args, 1, args.length));
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        String permission = command.getName().equalsIgnoreCase("gulagas") ? "gulagas.admin" : "gulagtasks.admin";
        if (!sender.hasPermission(permission)) return List.of();
        if (command.getName().equalsIgnoreCase("gulagblocks")) {
            return args.length == 1 ? matchingZones(args[0]) : List.of();
        }
        if (args.length == 1) return matching(List.of("zona"), args[0]);
        if (args.length == 0 || !args[0].equalsIgnoreCase("zona")) return List.of();
        if (args.length == 2) return matching(List.of("sukurti", "blokai", "istrinti"), args[1]);
        if (args.length == 3 && (args[1].equalsIgnoreCase("blokai") || args[1].equalsIgnoreCase("istrinti"))) {
            return matchingZones(args[2]);
        }
        return List.of();
    }

    private List<String> matchingZones(String prefix) {
        ConfigurationSection zones = plugin.getConfig().getConfigurationSection("gulagas.zones");
        if (zones == null) return List.of();
        List<String> names = new ArrayList<>(zones.getKeys(false));
        names.sort(String.CASE_INSENSITIVE_ORDER);
        return matching(names, prefix);
    }

    private List<String> matching(List<String> options, String prefix) {
        return options.stream().filter(option -> option.regionMatches(true, 0, prefix, 0, prefix.length())).toList();
    }

    private void handleZone(Player player, String[] args) {
        if (args.length == 0) {
            openList(player, 0);
        } else if (args.length == 2 && args[0].equalsIgnoreCase("blokai")) {
            if (zone(args[1]) == null) {
                player.sendMessage(GulagStyle.message("Tokios gulago zonos &fnėra&7."));
                return;
            }
            open(player, args[1], 0, false);
        } else if (args.length == 2 && args[0].equalsIgnoreCase("sukurti")) {
            String name = args[1];
            if (!name.matches("[a-zA-Z0-9_-]{1,32}")) {
                player.sendMessage(GulagStyle.message("Pavadinimui naudok &fraides, skaičius, _ arba - &7(iki &f32 &7simbolių)."));
                return;
            }
            if (zone(name) != null) {
                player.sendMessage(GulagStyle.message("Zona jau sukurta. Naudok &f/gulagas zona blokai " + name));
                return;
            }
            Draft draft = drafts.get(player.getUniqueId());
            if (draft == null || !draft.name.equals(name)) {
                drafts.put(player.getUniqueId(), new Draft(name));
            }
            open(player, name, 0, false);
        } else {
            player.sendMessage(GulagStyle.message("Naudok &f/gulagas zona &8[&fsukurti <pavadinimas>&8|&fblokai <zona>&8|&fistrinti <zona>&8]"));
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        drafts.remove(event.getPlayer().getUniqueId());
    }

    private ConfigurationSection zone(String name) {
        return plugin.getConfig().getConfigurationSection("gulagas.zones." + name);
    }

    private void openList(Player player, int page) {
        ConfigurationSection zones = plugin.getConfig().getConfigurationSection("gulagas.zones");
        List<String> names = zones == null ? new ArrayList<>() : new ArrayList<>(zones.getKeys(false));
        names.sort(String.CASE_INSENSITIVE_ORDER);
        int current = Math.max(0, Math.min(page, Math.max(0, (names.size() - 1) / 45)));
        ListHolder holder = new ListHolder(names, current);
        Inventory inventory = Bukkit.createInventory(holder, 54, GulagStyle.title("Gulago zonos"));
        holder.inventory = inventory;
        for (int slot = 0; slot < 45 && current * 45 + slot < names.size(); slot++) {
            String name = names.get(current * 45 + slot);
            inventory.setItem(slot, icon("GRASS_BLOCK", name, "Darbo zona",
                    "&7Tvarkyk šios zonos blokus", "&7ir atsinaujinimo nustatymus.", "",
                    "&dInformacija", "&7Zona: &f" + name, "", "&d► &fSpustelėk peržiūrėti"));
        }
        if (current > 0) {
            inventory.setItem(45, icon("ARROW", "Ankstesnis puslapis", "Navigacija",
                    "&7Puslapis: &f" + current, "", "&d► &fSpustelėk grįžti"));
        }
        Draft draft = drafts.get(player.getUniqueId());
        if (draft != null) {
            inventory.setItem(48, icon("WRITABLE_BOOK", "Tęsti kūrimą", "Zonos kūrimas",
                    "&7Tęsk nebaigtos zonos kūrimą.", "&7Zona: &f" + draft.name,
                    "", "&d► &fSpustelėk tęsti"));
        }
        inventory.setItem(49, icon("EMERALD", "Kurti naują zoną", "Zonos kūrimas",
                "&7Sukurk naują gulago darbo vietą.", "", "&dKomanda",
                "&f/gulagas zona sukurti <pavadinimas>", "", "&d► &fSpustelėk instrukcijai"));
        if ((current + 1) * 45 < names.size()) {
            inventory.setItem(53, icon("ARROW", "Kitas puslapis", "Navigacija",
                    "&7Puslapis: &f" + (current + 2), "", "&d► &fSpustelėk toliau"));
        }
        player.openInventory(inventory);
    }

    private List<String> choices(ConfigurationSection zone) {
        Set<String> choices = new LinkedHashSet<>(BLOCKS);
        choices.addAll(zone.getStringList("spawn-blocks"));
        choices.addAll(zone.getStringList("mine-blocks"));
        choices.removeIf(name -> XMaterial.matchXMaterial(name).map(XMaterial::parseMaterial)
                .map(material -> !material.isBlock()).orElse(true));
        return new ArrayList<>(choices);
    }

    private ItemStack icon(String material, String name, String category, String... lore) {
        ItemStack item = XMaterial.matchXMaterial(material).map(XMaterial::parseItem).orElse(null);
        if (item == null) {
            return null;
        }
        ItemMeta meta = item.getItemMeta();
        GulagStyle.decorate(meta, name, category, lore);
        item.setItemMeta(meta);
        return item;
    }

    private void open(Player player, String name, int page, boolean spawnMode) {
        Draft draft = drafts.get(player.getUniqueId());
        boolean creating = draft != null && draft.name.equals(name) && zone(name) == null;
        ConfigurationSection zone = creating ? draft.settings : zone(name);
        if (zone == null) {
            player.closeInventory();
            return;
        }
        List<String> choices = choices(zone);
        int last = Math.max(0, (choices.size() - 1) / 45);
        int current = Math.max(0, Math.min(page, last));
        MenuHolder holder = new MenuHolder(name, current, choices, spawnMode, creating);
        Inventory inventory = Bukkit.createInventory(holder, 54,
                GulagStyle.title("Zona: " + name.substring(0, Math.min(name.length(), 20))));
        holder.inventory = inventory;
        for (int slot = 0; slot < 45 && current * 45 + slot < choices.size(); slot++) {
            String block = choices.get(current * 45 + slot);
            boolean selected = zone.getStringList(spawnMode ? "spawn-blocks" : "mine-blocks").contains(block);
            inventory.setItem(slot, icon(block, block.replace('_', ' '),
                    spawnMode ? "Generuojamas blokas" : "Kasamas blokas",
                    spawnMode ? "&7Šis blokas gali užpildyti zoną." : "&7Leisk šį bloką kasti darbo zonoje.", "",
                    "&dNustatymai", "&7Būsena: " + (selected ? "&dĮjungta" : "&8Išjungta"),
                    "&7Zona: &f" + name, "", "&d► &fSpustelėk " + (selected ? "išjungti" : "įjungti")));
        }
        if (current > 0) {
            inventory.setItem(45, icon("ARROW", "Ankstesnis puslapis", "Navigacija",
                    "&7Puslapis: &f" + current, "", "&d► &fSpustelėk grįžti"));
        }
        inventory.setItem(46, icon("IRON_PICKAXE", "Kasami blokai", "Blokų pasirinkimas",
                "&7Nustatyk, kuriuos blokus", "&7žaidėjai gali kasti šioje zonoje.", "",
                "&dNustatymai", "&7Pasirinkta: &f" + zone.getStringList("mine-blocks").size(),
                "&7Langas: " + (spawnMode ? "&8Neaktyvus" : "&dAktyvus"), "", "&d► &fSpustelėk peržiūrėti"));
        inventory.setItem(47, icon("OAK_SAPLING", "Generuojami blokai", "Blokų pasirinkimas",
                "&7Nustatyk, kokiais blokais", "&7bus užpildoma ši zona.", "",
                "&dNustatymai", "&7Pasirinkta: &f" + zone.getStringList("spawn-blocks").size(),
                "&7Langas: " + (spawnMode ? "&dAktyvus" : "&8Neaktyvus"), "", "&d► &fSpustelėk peržiūrėti"));
        boolean generate = zone.getBoolean("generate-blocks");
        inventory.setItem(48, icon(generate ? "LIME_DYE" : "GRAY_DYE",
                "Blokų generavimas", "Zonos nustatymai",
                "&7Įjungta: užpildys zoną blokais.", "&7Išjungta: paliks esamus medžius", "&7ir kitus pasaulio blokus.", "",
                "&dNustatymai", "&7Būsena: " + (generate ? "&dĮjungta" : "&8Išjungta"),
                "", "&d► &fSpustelėk " + (generate ? "išjungti" : "įjungti")));
        if (creating) {
            inventory.setItem(49, icon("COMPASS", "Pirmas kampas", "Zonos ribos",
                    "&7Atsistok pirmame zonos kampe.", "", "&dPozicija",
                    "&7Koordinatės: &f" + position(draft.first), "", "&d► &fSpustelėk nustatyti"));
            inventory.setItem(50, icon("COMPASS", "Antras kampas", "Zonos ribos",
                    "&7Atsistok antrame zonos kampe.", "", "&dPozicija",
                    "&7Koordinatės: &f" + position(draft.second), "", "&d► &fSpustelėk nustatyti"));
            inventory.setItem(51, icon("EMERALD", "Išsaugoti zoną", "Patvirtinimas",
                    "&7Sukurk zoną su šiais nustatymais.", "&7Įjungtas generavimas pakeis blokus.", "",
                    "&dInformacija", "&7Zona: &f" + name, "", "&d► &fSpustelėk sukurti"));
        } else {
            inventory.setItem(49, icon("CLOCK", "Blokų atsinaujinimas", "Zonos nustatymai",
                    "&7Pasiekus ribą, blokai atkuriami kartu.", "&7Žaidėjai perkeliami iš zonos.", "",
                    "&dNustatymai", "&7Iškasimo riba: &f" + zone.getInt("regen-percent") + "%",
                    "&7Pasirinkimai: &f0 &8/ &f25 &8/ &f50 &8/ &f75 &8/ &f100%",
                    "&7Reikšmė &f0 &7išjungia atsinaujinimą.", "", "&d► &fSpustelėk pakeisti"));
            inventory.setItem(51, icon("EMERALD", "Užpildyti zoną dabar", "Generavimas",
                    "&7Pakeisk zonos blokus pasirinktais.", "&7Generavimas turi būti įjungtas.",
                    "&7Prieš pildymą visi turi išeiti iš zonos.", "", "&d► &fSpustelėk užpildyti"));
        }
        inventory.setItem(52, icon("BARRIER", "Zonų sąrašas", "Navigacija",
                "&7Grįžk į visų gulago zonų sąrašą.", "", "&d► &fSpustelėk grįžti"));
        if (current < last) {
            inventory.setItem(53, icon("ARROW", "Kitas puslapis", "Navigacija",
                    "&7Puslapis: &f" + (current + 2), "", "&d► &fSpustelėk toliau"));
        }
        player.openInventory(inventory);
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof ListHolder list) {
            event.setCancelled(true);
            if (!(event.getWhoClicked() instanceof Player player) || !player.hasPermission("gulagtasks.admin")) {
                return;
            }
            int slot = event.getRawSlot();
            if (slot == 45 && list.page > 0) {
                refreshList(player, list.page - 1);
            } else if (slot == 53 && (list.page + 1) * 45 < list.names.size()) {
                refreshList(player, list.page + 1);
            } else if (slot == 48 && drafts.containsKey(player.getUniqueId())) {
                refresh(player, drafts.get(player.getUniqueId()).name, 0, false);
            } else if (slot == 49) {
                player.closeInventory();
                player.sendMessage(GulagStyle.message("Įvesk &f/gulagas zona sukurti <pavadinimas> &7ir pasirink du kampus atsidariusiame lange."));
            } else if (slot >= 0 && slot < 45 && list.page * 45 + slot < list.names.size()) {
                refresh(player, list.names.get(list.page * 45 + slot), 0, false);
            }
            return;
        }
        if (!(event.getView().getTopInventory().getHolder() instanceof MenuHolder holder)) {
            return;
        }
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player) || !player.hasPermission("gulagtasks.admin")) {
            return;
        }
        int slot = event.getRawSlot();
        if (slot == 45 && holder.page > 0) {
            refresh(player, holder.zone, holder.page - 1, holder.spawnMode);
        } else if (slot == 46 || slot == 47) {
            refresh(player, holder.zone, holder.page, slot == 47);
        } else if (slot == 53 && (holder.page + 1) * 45 < holder.choices.size()) {
            refresh(player, holder.zone, holder.page + 1, holder.spawnMode);
        } else if (slot == 52) {
            refreshList(player, 0);
        } else if (slot == 48 || slot == 49 || slot == 50 || slot == 51) {
            Draft draft = drafts.get(player.getUniqueId());
            ConfigurationSection zone = holder.creating && draft != null && draft.name.equals(holder.zone)
                    ? draft.settings : holder.creating ? null : zone(holder.zone);
            if (zone == null) {
                player.closeInventory();
                return;
            }
            if (slot == 48) {
                zone.set("generate-blocks", !zone.getBoolean("generate-blocks"));
                if (!holder.creating) plugin.saveConfig();
            } else if (!holder.creating && slot == 49) {
                int percent = zone.getInt("regen-percent");
                zone.set("regen-percent", percent >= 100 ? 0 : percent <= 0 ? 25 : Math.min(100, percent + 25));
                plugin.saveConfig();
                World world = Bukkit.getWorld(zone.getString("world", ""));
                if (world != null) tasks.updateZoneRegeneration(holder.zone, world);
            } else if (holder.creating && (slot == 49 || slot == 50)) {
                Location here = player.getLocation().getBlock().getLocation();
                if (slot == 49) {
                    draft.first = here;
                    if (draft.second != null && !draft.second.getWorld().equals(here.getWorld())) draft.second = null;
                } else if (draft.first != null && !draft.first.getWorld().equals(here.getWorld())) {
                    player.sendMessage(GulagStyle.message("Abu zonos kampai turi būti &ftame pačiame pasaulyje&7."));
                } else {
                    draft.second = here;
                }
            } else if (slot == 51) {
                if (holder.creating) {
                    createZone(player, draft);
                } else if (zone.getBoolean("generate-blocks")) {
                    World world = Bukkit.getWorld(zone.getString("world", ""));
                    if (world != null && fillZone(player, zone, world)) {
                        zone.set("eligible-blocks", countEligible(zone, world));
                        if (zone.getInt("regen-percent") <= 0) zone.set("regen-percent", 100);
                        plugin.saveConfig();
                        tasks.invalidateZoneCycle(holder.zone, world);
                        player.sendMessage(GulagStyle.message("Zona &fužpildyta &7pasirinktais blokais."));
                    }
                } else {
                    player.sendMessage(GulagStyle.message("Prieš pildydamas zoną &fįjunk blokų generavimą&7."));
                }
            }
            refresh(player, holder.zone, holder.page, holder.spawnMode);
        } else if (slot >= 0 && slot < 45 && holder.page * 45 + slot < holder.choices.size()) {
            Draft draft = drafts.get(player.getUniqueId());
            ConfigurationSection zone = holder.creating && draft != null && draft.name.equals(holder.zone)
                    ? draft.settings : holder.creating ? null : zone(holder.zone);
            if (zone == null) {
                player.closeInventory();
                return;
            }
            String block = holder.choices.get(holder.page * 45 + slot);
            String key = holder.spawnMode ? "spawn-blocks" : "mine-blocks";
            List<String> selected = new ArrayList<>(zone.getStringList(key));
            if (selected.contains(block)) {
                selected.remove(block);
            } else {
                selected.add(block);
            }
            zone.set(key, selected);
            if (!holder.spawnMode) {
                zone.set("coal", selected.contains("COAL_ORE") || selected.contains("DEEPSLATE_COAL_ORE"));
                zone.set("wood", selected.stream().anyMatch(ZoneBlocksMenu::isWood));
                zone.set("deepslate", selected.contains("DEEPSLATE"));
            }
            if (!holder.creating) plugin.saveConfig();
            refresh(player, holder.zone, holder.page, holder.spawnMode);
        }
    }

    private String position(Location location) {
        return location == null ? "nenustatyta" : location.getBlockX() + ", " + location.getBlockY() + ", " + location.getBlockZ();
    }

    private void refresh(Player player, String name, int page, boolean spawnMode) {
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (player.isOnline()) open(player, name, page, spawnMode);
        });
    }

    private void refreshList(Player player, int page) {
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (player.isOnline()) openList(player, page);
        });
    }

    private void createZone(Player player, Draft draft) {
        if (draft == null || draft.first == null || draft.second == null) {
            player.sendMessage(GulagStyle.message("Pirma pasirink &fabu zonos kampus &7kompasų mygtukais."));
            return;
        }
        if (zone(draft.name) != null) {
            player.sendMessage(GulagStyle.message("Zona tokiu pavadinimu &fjau egzistuoja&7."));
            return;
        }
        ConfigurationSection settings = draft.settings;
        World world = draft.first.getWorld();
        if (!world.equals(draft.second.getWorld())) {
            player.sendMessage(GulagStyle.message("Abu zonos kampai turi būti &ftame pačiame pasaulyje&7."));
            return;
        }
        settings.set("world", world.getName());
        settings.set("min-x", Math.min(draft.first.getBlockX(), draft.second.getBlockX()));
        settings.set("min-y", Math.min(draft.first.getBlockY(), draft.second.getBlockY()));
        settings.set("min-z", Math.min(draft.first.getBlockZ(), draft.second.getBlockZ()));
        settings.set("max-x", Math.max(draft.first.getBlockX(), draft.second.getBlockX()));
        settings.set("max-y", Math.max(draft.first.getBlockY(), draft.second.getBlockY()));
        settings.set("max-z", Math.max(draft.first.getBlockZ(), draft.second.getBlockZ()));
        if (settings.getStringList("mine-blocks").isEmpty()) {
            player.sendMessage(GulagStyle.message("Pasirink &fbent vieną kasamą bloką&7. Medžių zonai pasirink rąstus."));
            return;
        }
        if (!validSize(player, settings)) return;
        if (settings.getBoolean("generate-blocks") && !fillZone(player, settings, world)) return;
        settings.set("regen-percent", settings.getBoolean("generate-blocks") ? 100 : 0);
        settings.set("eligible-blocks", countEligible(settings, world));
        ConfigurationSection zones = plugin.getConfig().getConfigurationSection("gulagas.zones");
        if (zones == null) zones = plugin.getConfig().createSection("gulagas.zones");
        ConfigurationSection created = zones.createSection(draft.name);
        created.set("name", draft.name);
        for (String key : settings.getKeys(false)) created.set(key, settings.get(key));
        plugin.saveConfig();
        tasks.updateZoneRegeneration(draft.name, world);
        drafts.remove(player.getUniqueId());
        player.sendMessage(GulagStyle.message("Zona &f" + draft.name + " &7sukurta. &dGeneravimas: "
                + (settings.getBoolean("generate-blocks") ? "&fįjungtas" : "&fišjungtas &7(esami medžiai palikti)")));
    }

    private boolean validSize(Player player, ConfigurationSection zone) {
        long volume = (zone.getLong("max-x") - zone.getLong("min-x") + 1)
                * (zone.getLong("max-y") - zone.getLong("min-y") + 1)
                * (zone.getLong("max-z") - zone.getLong("min-z") + 1);
        if (volume <= 0 || volume > 32768) {
            player.sendMessage(GulagStyle.message("Zona &dper didelė&7. Didžiausias dydis: &f32768 &7blokai."));
            return false;
        }
        return true;
    }

    private boolean fillZone(Player player, ConfigurationSection zone, World world) {
        if (!validSize(player, zone)) return false;
        List<Material> materials = new ArrayList<>();
        for (String name : zone.getStringList("spawn-blocks")) {
            XMaterial.matchXMaterial(name).map(XMaterial::parseMaterial)
                    .filter(Material::isBlock).filter(material -> material.isSolid() && material.isItem())
                    .ifPresent(materials::add);
        }
        if (materials.isEmpty()) {
            player.sendMessage(GulagStyle.message("Pirmiausia pasirink &fgeneruojamus blokus &7jų skirtuke."));
            return false;
        }
        for (Player nearby : world.getPlayers()) {
            Location loc = nearby.getLocation();
            if (loc.getBlockX() >= zone.getInt("min-x") && loc.getBlockX() <= zone.getInt("max-x")
                    && loc.getBlockY() >= zone.getInt("min-y") && loc.getBlockY() <= zone.getInt("max-y")
                    && loc.getBlockZ() >= zone.getInt("min-z") && loc.getBlockZ() <= zone.getInt("max-z")) {
                player.sendMessage(GulagStyle.message("Prieš generuojant iš zonos turi išeiti &fvisi žaidėjai&7, kad neįstrigtų blokuose."));
                return false;
            }
        }
        for (int x = zone.getInt("min-x"); x <= zone.getInt("max-x"); x++) {
            for (int y = zone.getInt("min-y"); y <= zone.getInt("max-y"); y++) {
                for (int z = zone.getInt("min-z"); z <= zone.getInt("max-z"); z++) {
                    Block block = world.getBlockAt(x, y, z);
                    if (!(block.getState() instanceof org.bukkit.block.TileState)) {
                        block.setType(materials.get(ThreadLocalRandom.current().nextInt(materials.size())), false);
                    }
                }
            }
        }
        return true;
    }

    private int countEligible(ConfigurationSection zone, World world) {
        int count = 0;
        Set<String> mineBlocks = new LinkedHashSet<>(zone.getStringList("mine-blocks"));
        for (int x = zone.getInt("min-x"); x <= zone.getInt("max-x"); x++) {
            for (int y = zone.getInt("min-y"); y <= zone.getInt("max-y"); y++) {
                for (int z = zone.getInt("min-z"); z <= zone.getInt("max-z"); z++) {
                    if (mineBlocks.contains(world.getBlockAt(x, y, z).getType().name())) count++;
                }
            }
        }
        return count;
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof MenuHolder
                || event.getView().getTopInventory().getHolder() instanceof ListHolder) {
            event.setCancelled(true);
        }
    }

    private static boolean isWood(String name) {
        return name.endsWith("_LOG") || name.endsWith("_WOOD")
                || name.endsWith("_STEM") || name.endsWith("_HYPHAE");
    }

    private static final class MenuHolder implements InventoryHolder {
        private final String zone;
        private final int page;
        private final List<String> choices;
        private final boolean spawnMode;
        private final boolean creating;
        private Inventory inventory;

        private MenuHolder(String zone, int page, List<String> choices, boolean spawnMode, boolean creating) {
            this.zone = zone;
            this.page = page;
            this.choices = choices;
            this.spawnMode = spawnMode;
            this.creating = creating;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    private static final class ListHolder implements InventoryHolder {
        private final List<String> names;
        private final int page;
        private Inventory inventory;

        private ListHolder(List<String> names, int page) {
            this.names = names;
            this.page = page;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }
}