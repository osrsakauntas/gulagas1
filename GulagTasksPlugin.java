package lt.gulagas.tasks;

import com.cryptomorin.xseries.XMaterial;
import io.papermc.paper.scoreboard.numbers.NumberFormat;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;
import org.bukkit.util.BoundingBox;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class GulagTasksPlugin extends JavaPlugin implements Listener {
    private static final Set<String> UNSAFE_EXIT_BLOCKS = Set.of(
            "LAVA", "FIRE", "SOUL_FIRE", "MAGMA_BLOCK", "CACTUS", "CAMPFIRE", "SOUL_CAMPFIRE",
            "SWEET_BERRY_BUSH", "WITHER_ROSE", "POWDER_SNOW", "POINTED_DRIPSTONE", "NETHER_PORTAL", "END_PORTAL");
    private ZoneBlocksMenu menu;
    private JavaPlugin gulagPlugin;
    private SkinService skinService;
    private GulagasManager gulagasManager;
    private final Map<String, ZoneCycle> zoneCycles = new HashMap<>();
    private final Map<UUID, Scoreboard> progressBoards = new HashMap<>();
    private final Map<UUID, Scoreboard> previousBoards = new HashMap<>();
    private NamespacedKey toolKey;

    private static final class ZoneCycle {
        private final Map<Location, BlockData> original = new HashMap<>();
        private final Set<Location> mined = new HashSet<>();
        private boolean updateScheduled;
    }

    @Override
    public void onEnable() {
        saveDefaultConfig();
        boolean updatedDesign = false;
        if ("&6&lGULAGAS".equals(getConfig().getString("messages.progress-title"))) {
            getConfig().set("messages.progress-title", "&5✦ &fGulagas");
            updatedDesign = true;
        }
        String releasedMessage = getConfig().getString("messages.released");
        if ("&aAtlikai gulago uzduotis! Esi laisvas.".equals(releasedMessage)
                || "&aEsi laisvas!".equals(releasedMessage)) {
            getConfig().set("messages.released", "&7Atlikai visas gulago užduotis. &fEsi laisvas&7!");
            updatedDesign = true;
        }
        if (updatedDesign) saveConfig();
        gulagPlugin = this;
        skinService = new SkinService(this);
        gulagasManager = new GulagasManager(this);
        toolKey = new NamespacedKey("gulagtasks", "gulag-tool");
        Bukkit.getPluginManager().registerEvents(this, this);
        Bukkit.getPluginManager().registerEvents(gulagasManager, this);
        getCommand("gulagas").setExecutor(this);
        getCommand("gulagas").setTabCompleter(this);
        getCommand("gulags").setExecutor(this);
        getCommand("gulags").setTabCompleter(this);
        getCommand("skinoutfit").setExecutor(this);
        menu = new ZoneBlocksMenu(this, gulagPlugin);
        getCommand("gulagblocks").setExecutor(menu);
        getCommand("gulagblocks").setTabCompleter(menu);
        getCommand("gulagtasks").setExecutor(menu);
        getCommand("gulagtasks").setTabCompleter(menu);
        Bukkit.getPluginManager().registerEvents(menu, this);
        ConfigurationSection zones = getConfig().getConfigurationSection("gulagas.zones");
        if (zones != null) {
            for (String name : zones.getKeys(false)) {
                ConfigurationSection zone = zones.getConfigurationSection(name);
                World world = zone == null ? null : Bukkit.getWorld(zone.getString("world", ""));
                if (world != null && zone.getInt("regen-percent") > 0) {
                    updateZoneRegeneration(name, world);
                }
            }
        }
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (prisoner(player) != null) {
                prepareGulagInventory(player);
            } else {
                restoreGulagInventory(player);
            }
        }
        Bukkit.getScheduler().runTaskTimer(this, () -> {
            for (Player player : Bukkit.getOnlinePlayers()) {
                ConfigurationSection prisoner = prisoner(player);
                if (prisoner == null) {
                    removeProgress(player);
                    restoreGulagInventory(player);
                    removeTools(player);
                    continue;
                }
                if (remaining(prisoner, "coal") == 0 && remaining(prisoner, "deepslate") == 0) {
                    release(player);
                } else {
                    giveTools(player);
                    showProgress(player, prisoner);
                }
            }
        }, 40L, 40L);
    }

    @Override
    public void onDisable() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            removeProgress(player);
        }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (command.getName().equalsIgnoreCase("gulags")) {
            return gulagasManager.handlePunishmentCommand(sender, args);
        }
        if (command.getName().equalsIgnoreCase("gulagas")) {
            if (args.length > 0 && args[0].equalsIgnoreCase("zona")) {
                return menu.onCommand(sender, command, label, args);
            }
            return gulagasManager.handleCommand(sender, args);
        }
        if (!(sender instanceof Player player)) {
            sender.sendMessage(GulagStyle.message("Šią komandą gali naudoti &ftik žaidėjas&7."));
            return true;
        }
        if (prisoner(player) != null) {
            player.sendMessage(GulagStyle.message("Gulago bausmės metu skino keisti &dnegalima&7."));
            return true;
        }
        if (args.length == 0 || (args.length == 1 && args[0].equalsIgnoreCase("apply"))) {
            skinService.applyOutfit(player);
        } else if (args.length == 1 && args[0].equalsIgnoreCase("reset")) {
            skinService.resetSkin(player);
        } else {
            player.sendMessage(GulagStyle.message("Naudojimas: &f/skinoutfit &8[&fapply&8|&freset&8]"));
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        boolean punishmentCommand = command.getName().equalsIgnoreCase("gulags");
        if ((!command.getName().equalsIgnoreCase("gulagas") && !punishmentCommand)
                || !sender.hasPermission("gulagas.admin")) {
            return List.of();
        }
        if (!punishmentCommand && args.length > 0 && args[0].equalsIgnoreCase("zona")) {
            return menu.onTabComplete(sender, command, alias, args);
        }
        List<String> options = new ArrayList<>();
        if (args.length == 1) {
            if (!punishmentCommand) options.addAll(List.of("spawn", "nuimti", "remove", "zona"));
            for (Player player : Bukkit.getOnlinePlayers()) {
                if (sender instanceof Player viewer && !viewer.canSee(player)) continue;
                options.add(player.getName());
            }
        } else if (!punishmentCommand && args.length == 2
                && (args[0].equalsIgnoreCase("nuimti") || args[0].equalsIgnoreCase("remove"))) {
            for (Player player : Bukkit.getOnlinePlayers()) {
                if (prisoner(player) != null) options.add(player.getName());
            }
        }
        String prefix = args.length == 0 ? "" : args[args.length - 1];
        return options.stream().filter(option -> option.regionMatches(true, 0, prefix, 0, prefix.length()))
                .sorted(String.CASE_INSENSITIVE_ORDER).toList();
    }

    void applyGulagOutfit(Player player) {
        skinService.applyGulagOutfit(player);
    }

    void restoreGulagSkin(Player player) {
        removeProgress(player);
        skinService.restoreGulagSkin(player);
        removeTools(player);
        restoreGulagInventory(player);
    }

    void prepareGulagInventory(Player player) {
        String path = "gulagas.inventory-restores." + player.getUniqueId();
        if (!getConfig().isConfigurationSection(path)) {
            ConfigurationSection snapshot = getConfig().createSection(path);
            ItemStack[] contents = player.getInventory().getContents();
            snapshot.set("size", contents.length);
            for (int slot = 0; slot < contents.length; slot++) {
                if (contents[slot] != null && !isGulagTool(contents[slot])) {
                    snapshot.set("contents." + slot, contents[slot].clone());
                }
            }
            ItemStack cursor = player.getItemOnCursor();
            if (cursor != null && !isGulagTool(cursor)) {
                snapshot.set("cursor", cursor.clone());
            }
            snapshot.set("held-slot", player.getInventory().getHeldItemSlot());
            saveConfig();
        }
        player.setItemOnCursor(null);
        player.closeInventory();
        player.getInventory().setContents(new ItemStack[player.getInventory().getContents().length]);
        giveTools(player);
        player.saveData();
        ConfigurationSection prisoner = prisoner(player);
        if (prisoner != null) showProgress(player, prisoner);
    }

    private void restoreGulagInventory(Player player) {
        String path = "gulagas.inventory-restores." + player.getUniqueId();
        ConfigurationSection snapshot = getConfig().getConfigurationSection(path);
        if (snapshot == null) return;
        ItemStack[] contents = new ItemStack[player.getInventory().getContents().length];
        for (int slot = 0; slot < contents.length; slot++) {
            ItemStack item = snapshot.getItemStack("contents." + slot);
            if (item != null) contents[slot] = item.clone();
        }
        player.setItemOnCursor(null);
        player.closeInventory();
        player.getInventory().setContents(contents);
        player.getInventory().setHeldItemSlot(snapshot.getInt("held-slot", 0));
        ItemStack cursor = snapshot.getItemStack("cursor");
        if (cursor != null) player.setItemOnCursor(cursor.clone());
        player.saveData();
        getConfig().set(path, null);
        saveConfig();
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Bukkit.getScheduler().runTaskLater(this, () -> {
            Player player = event.getPlayer();
            if (player.isOnline() && prisoner(player) != null) {
                prepareGulagInventory(player);
            } else if (player.isOnline()) {
                removeTools(player);
                restoreGulagInventory(player);
            }
        }, 1L);
        Bukkit.getScheduler().runTaskLater(this, () -> {
            if (event.getPlayer().isOnline()) skinService.reapplyActiveSkin(event.getPlayer());
        }, 20L);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        removeProgress(event.getPlayer());
    }

    @EventHandler(ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        if (isGulagTool(event.getItemDrop().getItemStack())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onToolInventoryClick(InventoryClickEvent event) {
        if (isGulagTool(event.getCurrentItem()) || isGulagTool(event.getCursor())
                || (event.getHotbarButton() >= 0 && isGulagTool(
                        event.getWhoClicked().getInventory().getItem(event.getHotbarButton())))) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onToolInventoryDrag(InventoryDragEvent event) {
        if (isGulagTool(event.getOldCursor())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        event.getDrops().removeIf(this::isGulagTool);
    }

    private boolean isGulagTool(ItemStack item) {
        return item != null && item.hasItemMeta()
                && item.getItemMeta().getPersistentDataContainer().has(toolKey, PersistentDataType.STRING);
    }

    private void giveTools(Player player) {
        for (int slot = 0; slot < player.getInventory().getSize(); slot++) {
            ItemStack item = player.getInventory().getItem(slot);
            if (isGulagTool(item) && "STONE_AXE".equals(item.getItemMeta().getPersistentDataContainer()
                    .get(toolKey, PersistentDataType.STRING))) {
                player.getInventory().setItem(slot, null);
            }
        }
        for (String type : new String[]{"STONE_PICKAXE"}) {
            boolean hasTool = false;
            for (int slot = 0; slot < player.getInventory().getSize(); slot++) {
                ItemStack item = player.getInventory().getItem(slot);
                if (isGulagTool(item) && type.equals(item.getItemMeta().getPersistentDataContainer()
                        .get(toolKey, PersistentDataType.STRING))) {
                    styleTool(item, type);
                    player.getInventory().setItem(slot, item);
                    hasTool = true;
                    break;
                }
            }
            if (!hasTool) {
                ItemStack item = XMaterial.matchXMaterial(type).map(XMaterial::parseItem).orElse(null);
                if (item != null) {
                    styleTool(item, type);
                    player.getInventory().addItem(item);
                }
            }
        }
    }

    private void styleTool(ItemStack item, String type) {
        ItemMeta meta = item.getItemMeta();
        GulagStyle.decorate(meta, "Gulago kirtiklis", "Darbo įrankis",
                "&7Skirtas angliai ir deepslate kasti.",
                "&7Suteiktas tik gulago bausmės laikui.", "", "&dSavybės", "&7Patvarumas: &fNesulaužomas",
                "&7Perdavimas: &fNegalimas", "", "&d► &fAtlik užduotis ir atgauk laisvę");
        meta.setUnbreakable(true);
        meta.getPersistentDataContainer().set(toolKey, PersistentDataType.STRING, type);
        item.setItemMeta(meta);
    }

    private void removeTools(Player player) {
        ItemStack[] contents = player.getInventory().getContents();
        for (int i = 0; i < contents.length; i++) {
            if (isGulagTool(contents[i])) {
                player.getInventory().setItem(i, null);
            }
        }
        if (isGulagTool(player.getItemOnCursor())) {
            player.setItemOnCursor(null);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onWorkBlockBreak(BlockBreakEvent event) {
        Player player = event.getPlayer();
        if (player.hasPermission("gulagas.admin")) return;
        Block block = event.getBlock();
        ConfigurationSection prisoner = prisoner(player);
        if (prisoner == null) {
            ConfigurationSection zones = getConfig().getConfigurationSection("gulagas.zones");
            if (zones == null) return;
            for (String name : zones.getKeys(false)) {
                ConfigurationSection zone = zones.getConfigurationSection(name);
                if (zone != null && insideZone(block, zone)) {
                    event.setCancelled(true);
                    player.sendMessage(GulagStyle.message("Ši zona skirta tik žaidėjams, &fatliekantiems gulago bausmę&7."));
                    return;
                }
            }
            return;
        }
        String material = block.getType().name();
        boolean coal = material.equals("COAL_ORE") || material.equals("DEEPSLATE_COAL_ORE");
        boolean deepslate = material.equals("DEEPSLATE");
        String task = coal ? "coal" : "deepslate";
        if ((!coal && !deepslate) || remaining(prisoner, task) == 0
                || !isAssignedArea(block, material, task)) {
            event.setCancelled(true);
            player.sendMessage(GulagStyle.message("Gali kasti tik &faktyvios užduoties blokus &7gulago darbo vietoje."));
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        trackZoneBreak(event.getBlock());
        Player player = event.getPlayer();
        ConfigurationSection prisoner = prisoner(player);
        if (prisoner == null) {
            return;
        }

        Block block = event.getBlock();
        String material = block.getType().name();
        boolean coal = material.equals("COAL_ORE") || material.equals("DEEPSLATE_COAL_ORE");
        boolean deepslate = material.equals("DEEPSLATE");
        String task = coal ? "coal" : "deepslate";
        if ((!coal && !deepslate) || !isAssignedArea(block, material, task)) {
            return;
        }

        int left = remaining(prisoner, task);
        if (left == 0) {
            showProgress(player, prisoner);
            return;
        }

        prisoner.set(task + "-done", Math.max(0, prisoner.getInt(task + "-done")) + 1);
        gulagPlugin.saveConfig();
        if (remaining(prisoner, "coal") == 0 && remaining(prisoner, "deepslate") == 0) {
            release(player);
        } else {
            showProgress(player, prisoner);
        }
    }

    private ConfigurationSection prisoner(Player player) {
        return gulagPlugin.getConfig().getConfigurationSection("gulagas.prisoners." + player.getUniqueId());
    }

    private int remaining(ConfigurationSection prisoner, String task) {
        return Math.max(0, prisoner.getInt(task) - prisoner.getInt(task + "-done"));
    }

    private void trackZoneBreak(Block block) {
        ConfigurationSection zones = gulagPlugin.getConfig().getConfigurationSection("gulagas.zones");
        if (zones == null) {
            return;
        }
        for (String name : zones.getKeys(false)) {
            ConfigurationSection zone = zones.getConfigurationSection(name);
            if (zone == null || zone.getInt("regen-percent") <= 0 || !insideZone(block, zone)) {
                continue;
            }
            String key = block.getWorld().getName() + ":" + name;
            ZoneCycle cycle = zoneCycles.computeIfAbsent(key, ignored -> snapshotZone(zone, block.getWorld()));
            Location location = block.getLocation();
            if (!cycle.original.containsKey(location)) {
                return;
            }
            cycle.mined.add(location);
            if (cycle.updateScheduled) {
                return;
            }
            cycle.updateScheduled = true;
            Bukkit.getScheduler().runTask(this, () -> updateZoneCycle(key, zone, block.getWorld(), cycle));
            return;
        }
    }

    private void updateZoneCycle(String key, ConfigurationSection zone, World world, ZoneCycle cycle) {
        cycle.updateScheduled = false;
        if (zoneCycles.get(key) != cycle) {
            return;
        }
        cycle.mined.clear();
        cycle.original.forEach((location, data) -> {
            if (!location.getBlock().getBlockData().equals(data)) {
                cycle.mined.add(location);
            }
        });
        int percent = Math.min(100, Math.max(1, zone.getInt("regen-percent")));
        if (cycle.original.isEmpty() || zone.getInt("regen-percent") <= 0
                || cycle.mined.size() * 100L < (long) cycle.original.size() * percent) {
            return;
        }
        if (!evacuateZone(zone, world)) {
            cycle.updateScheduled = true;
            Bukkit.getScheduler().runTaskLater(this, () -> updateZoneCycle(key, zone, world, cycle), 20L);
            return;
        }
        cycle.original.forEach((location, data) -> location.getBlock().setBlockData(data, false));
        cycle.mined.clear();
    }

    private ZoneCycle snapshotZone(ConfigurationSection zone, World world) {
        ZoneCycle cycle = new ZoneCycle();
        ConfigurationSection saved = zone.getConfigurationSection("regen-template");
        if (saved != null) {
            for (String key : saved.getKeys(false)) {
                String[] coordinates = key.split(",");
                try {
                    if (coordinates.length != 3) continue;
                    Location location = new Location(world, Integer.parseInt(coordinates[0]),
                            Integer.parseInt(coordinates[1]), Integer.parseInt(coordinates[2]));
                    if (insideZone(location.getBlock(), zone)) {
                        cycle.original.put(location, Bukkit.createBlockData(saved.getString(key, "")));
                    }
                } catch (IllegalArgumentException exception) {
                    getLogger().warning("Netinkamas zonos bloko sablonas: " + zone.getCurrentPath() + "." + key);
                }
            }
        }
        java.util.List<BlockData> generated = new java.util.ArrayList<>();
        if (zone.getBoolean("generate-blocks")) {
            for (String name : zone.getStringList("spawn-blocks")) {
                XMaterial.matchXMaterial(name).map(XMaterial::parseMaterial)
                        .filter(material -> material.isBlock() && material.isSolid() && material.isItem())
                        .ifPresent(material -> generated.add(material.createBlockData()));
            }
        }
        if (!cycle.original.isEmpty() && generated.isEmpty()) return cycle;
        int savedSize = cycle.original.size();
        for (int x = zone.getInt("min-x"); x <= zone.getInt("max-x"); x++) {
            for (int y = zone.getInt("min-y"); y <= zone.getInt("max-y"); y++) {
                for (int z = zone.getInt("min-z"); z <= zone.getInt("max-z"); z++) {
                    Block current = world.getBlockAt(x, y, z);
                    Location location = current.getLocation();
                    if (cycle.original.containsKey(location) || current.getState() instanceof org.bukkit.block.TileState) {
                        continue;
                    }
                    if (current.getType().isAir() && !generated.isEmpty()) {
                        cycle.original.put(location, generated.get(
                                java.util.concurrent.ThreadLocalRandom.current().nextInt(generated.size())).clone());
                    } else if (!generated.isEmpty() || canMineInZone(zone, current.getType().name())) {
                        cycle.original.put(location, current.getBlockData().clone());
                    }
                }
            }
        }
        if (saved != null && cycle.original.size() == savedSize) return cycle;
        ConfigurationSection template = zone.createSection("regen-template");
        cycle.original.forEach((location, data) -> template.set(
                location.getBlockX() + "," + location.getBlockY() + "," + location.getBlockZ(), data.getAsString()));
        saveConfig();
        return cycle;
    }

    void removeZoneCycle(String name) {
        zoneCycles.keySet().removeIf(key -> key.endsWith(":" + name));
    }

    void invalidateZoneCycle(String name, World world) {
        zoneCycles.remove(world.getName() + ":" + name);
        ConfigurationSection zone = getConfig().getConfigurationSection("gulagas.zones." + name);
        if (zone != null) {
            zone.set("regen-template", null);
            saveConfig();
            updateZoneRegeneration(name, world);
        }
    }

    void updateZoneRegeneration(String name, World world) {
        ConfigurationSection zone = getConfig().getConfigurationSection("gulagas.zones." + name);
        if (zone == null || zone.getInt("regen-percent") <= 0) return;
        String key = world.getName() + ":" + name;
        ZoneCycle cycle = zoneCycles.computeIfAbsent(key, ignored -> snapshotZone(zone, world));
        if (!cycle.updateScheduled) {
            cycle.updateScheduled = true;
            Bukkit.getScheduler().runTask(this, () -> updateZoneCycle(key, zone, world, cycle));
        }
    }

    private boolean evacuateZone(ConfigurationSection zone, World world) {
        BoundingBox bounds = new BoundingBox(zone.getInt("min-x"), zone.getInt("min-y"), zone.getInt("min-z"),
                zone.getInt("max-x") + 1.0, zone.getInt("max-y") + 1.0, zone.getInt("max-z") + 1.0);
        for (Player player : world.getPlayers()) {
            if (!bounds.overlaps(player.getBoundingBox())) {
                continue;
            }
            Location exit = findZoneExit(player, zone);
            if (exit == null || !player.teleport(exit)) {
                return false;
            }
            player.setFallDistance(0);
            player.sendMessage(GulagStyle.message("Zona &fatsinaujina &8» &7buvai perkeltas į saugią vietą šalia jos."));
        }
        return world.getPlayers().stream().noneMatch(player -> bounds.overlaps(player.getBoundingBox()));
    }

    private Location findZoneExit(Player player, ConfigurationSection zone) {
        World world = player.getWorld();
        Location origin = player.getLocation();
        int nearX = Math.max(zone.getInt("min-x"), Math.min(zone.getInt("max-x"), origin.getBlockX()));
        int nearZ = Math.max(zone.getInt("min-z"), Math.min(zone.getInt("max-z"), origin.getBlockZ()));
        Location best = null;
        double bestDistance = Double.MAX_VALUE;
        for (int side = 0; side < 4; side++) {
            for (int offset = -4; offset <= 4; offset++) {
                int x = side == 0 ? zone.getInt("min-x") - 2
                        : side == 1 ? zone.getInt("max-x") + 2 : nearX + offset;
                int z = side == 2 ? zone.getInt("min-z") - 2
                        : side == 3 ? zone.getInt("max-z") + 2 : nearZ + offset;
                for (int y = world.getMinHeight() + 1; y < world.getMaxHeight() - 1; y++) {
                    Location candidate = new Location(world, x + 0.5, y, z + 0.5, origin.getYaw(), origin.getPitch());
                    double distance = origin.distanceSquared(candidate);
                    if (distance < bestDistance && world.getWorldBorder().isInside(candidate) && isSafeZoneExit(candidate)) {
                        best = candidate;
                        bestDistance = distance;
                    }
                }
            }
        }
        return best;
    }

    private boolean isSafeZoneExit(Location location) {
        Block feet = location.getBlock();
        Block head = feet.getRelative(0, 1, 0);
        Block floor = feet.getRelative(0, -1, 0);
        return feet.isPassable() && head.isPassable() && !feet.isLiquid() && !head.isLiquid()
                && floor.getType().isSolid() && Math.abs(floor.getBoundingBox().getMaxY() - location.getY()) < 0.001
                && !UNSAFE_EXIT_BLOCKS.contains(feet.getType().name())
                && !UNSAFE_EXIT_BLOCKS.contains(head.getType().name())
                && !UNSAFE_EXIT_BLOCKS.contains(floor.getType().name());
    }

    private boolean insideZone(Block block, ConfigurationSection zone) {
        return block.getWorld().getName().equals(zone.getString("world"))
                && block.getX() >= zone.getInt("min-x") && block.getX() <= zone.getInt("max-x")
                && block.getY() >= zone.getInt("min-y") && block.getY() <= zone.getInt("max-y")
                && block.getZ() >= zone.getInt("min-z") && block.getZ() <= zone.getInt("max-z");
    }

    private boolean canMineInZone(ConfigurationSection zone, String material) {
        return zone.getStringList("mine-blocks").stream().anyMatch(allowed -> allowed.equalsIgnoreCase(material));
    }

    private boolean isAssignedArea(Block block, String material, String task) {
        FileConfiguration data = gulagPlugin.getConfig();
        ConfigurationSection spawn = data.getConfigurationSection("gulagas.spawn");
        if (spawn != null && block.getWorld().getName().equals(spawn.getString("world"))) {
            double radius = getConfig().getDouble("spawn-radius", 12);
            double dx = block.getX() + 0.5 - spawn.getDouble("x");
            double dy = block.getY() + 0.5 - spawn.getDouble("y");
            double dz = block.getZ() + 0.5 - spawn.getDouble("z");
            if (dx * dx + dy * dy + dz * dz <= radius * radius) {
                return true;
            }
        }

        ConfigurationSection zones = data.getConfigurationSection("gulagas.zones");
        if (zones == null) {
            return false;
        }
        for (String name : zones.getKeys(false)) {
            ConfigurationSection zone = zones.getConfigurationSection(name);
            if (zone == null || !block.getWorld().getName().equals(zone.getString("world"))
                    || (!zone.contains("mine-blocks") && !zone.getBoolean(task))) {
                continue;
            }
            if (!insideZone(block, zone)) {
                continue;
            }
            if (zone.contains("mine-blocks") && zone.getStringList("mine-blocks").stream()
                    .noneMatch(allowed -> allowed.equalsIgnoreCase(material))) {
                continue;
            }
            return true;
        }
        return false;
    }

    private void showProgress(Player player, ConfigurationSection prisoner) {
        int coal = remaining(prisoner, "coal");
        int deepslate = remaining(prisoner, "deepslate");
        UUID id = player.getUniqueId();
        Scoreboard board = progressBoards.get(id);
        String[] rows = {"top", "category", "gap", "coal", "deepslate", "space", "progress", "total", "bottom"};
        if (board == null) {
            previousBoards.put(id, player.getScoreboard());
            board = Bukkit.getScoreboardManager().getNewScoreboard();
            Objective objective = board.registerNewObjective("gulag_progress", Criteria.DUMMY,
                    GulagStyle.component(getConfig().getString("messages.progress-title", "&5✦ &fGulagas")));
            objective.setDisplaySlot(DisplaySlot.SIDEBAR);
            objective.numberFormat(NumberFormat.blank());
            for (int i = 0; i < rows.length; i++) {
                String entry = "§" + i;
                Team team = board.registerNewTeam(rows[i]);
                team.addEntry(entry);
                objective.getScore(entry).setScore(rows.length - i);
            }
            progressBoards.put(id, board);
            player.sendActionBar(Component.empty());
        }
        board.getTeam("top").setPrefix(GulagStyle.color(GulagStyle.LINE));
        board.getTeam("category").setPrefix(GulagStyle.color("&8DARBO UŽDUOTYS"));
        board.getTeam("coal").setPrefix(GulagStyle.color("&7Anglies liko: &f" + coal));
        board.getTeam("deepslate").setPrefix(GulagStyle.color("&7Deepslate liko: &f" + deepslate));
        board.getTeam("progress").setPrefix(GulagStyle.color("&dPažanga"));
        board.getTeam("total").setPrefix(GulagStyle.color("&7Iki laisvės: &f" + ((long) coal + deepslate)));
        board.getTeam("bottom").setPrefix(GulagStyle.color(GulagStyle.LINE));
        if (player.getScoreboard() != board) player.setScoreboard(board);
    }

    private void removeProgress(Player player) {
        UUID id = player.getUniqueId();
        Scoreboard board = progressBoards.remove(id);
        Scoreboard previous = previousBoards.remove(id);
        if (board != null && previous != null && player.getScoreboard() == board) {
            player.setScoreboard(previous);
        }
    }

    private void release(Player player) {
        removeTools(player);
        FileConfiguration data = gulagPlugin.getConfig();
        String id = player.getUniqueId().toString();
        String base = "gulagas.";
        data.set(base + "prisoners." + id, null);
        restoreGulagSkin(player);

        World world = Bukkit.getWorld(getConfig().getString("release.world", ""));
        if (world == null) {
            world = Bukkit.getWorlds().get(0);
        }
        Location destination = world.getSpawnLocation();
        if (getConfig().isSet("release.x") && getConfig().isSet("release.y") && getConfig().isSet("release.z")) {
            destination = new Location(world, getConfig().getDouble("release.x"), getConfig().getDouble("release.y"),
                    getConfig().getDouble("release.z"), (float) getConfig().getDouble("release.yaw"),
                    (float) getConfig().getDouble("release.pitch"));
        }
        player.teleport(destination);
        player.sendActionBar(Component.empty());
        player.sendMessage(GulagStyle.message(getConfig().getString("messages.released",
                "&7Atlikai visas gulago užduotis. &fEsi laisvas&7!")));
    }
}