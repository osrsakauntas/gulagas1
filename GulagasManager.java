package lt.gulagas.tasks;

import com.cryptomorin.xseries.XMaterial;
import lombok.Getter;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.Arrays;
import java.util.List;
import java.util.UUID;

public final class GulagasManager implements Listener {
    private static final String ROOT = "gulagas";
    private static final int MAX_OBJECTIVE = 10000;
    private static final String[] TASKS = {"coal", "deepslate"};
    private final GulagTasksPlugin plugin;

    public GulagasManager(GulagTasksPlugin plugin) {
        this.plugin = plugin;
    }

    public boolean handleCommand(CommandSender sender, String[] args) {
        if (!sender.hasPermission("gulagas.admin")) {
            sender.sendMessage(GulagStyle.message("&dNeturi teisės &7naudoti šios komandos."));
            return true;
        }
        if (args.length == 1 && args[0].equalsIgnoreCase("spawn")) {
            if (!(sender instanceof Player player)) {
                sender.sendMessage(GulagStyle.message("Gulago vietą gali nustatyti &ftik žaidėjas&7."));
                return true;
            }
            Location location = player.getLocation();
            String path = ROOT + ".spawn.";
            plugin.getConfig().set(path + "world", location.getWorld().getName());
            plugin.getConfig().set(path + "x", location.getX());
            plugin.getConfig().set(path + "y", location.getY());
            plugin.getConfig().set(path + "z", location.getZ());
            plugin.getConfig().set(path + "yaw", location.getYaw());
            plugin.getConfig().set(path + "pitch", location.getPitch());
            plugin.saveConfig();
            player.sendMessage(GulagStyle.message("Gulago pradžios vieta &fnustatyta&7."));
            return true;
        }
        if (args.length == 2 && (args[0].equalsIgnoreCase("nuimti") || args[0].equalsIgnoreCase("remove"))) {
            UUID id = Bukkit.getOfflinePlayer(args[1]).getUniqueId();
            String path = ROOT + ".prisoners." + id;
            if (!plugin.getConfig().contains(path)) {
                sender.sendMessage(GulagStyle.message("Žaidėjas &fneturi aktyvios &7gulago bausmės."));
                return true;
            }
            plugin.getConfig().set(path, null);
            for (String key : List.of("active-texture-values", "active-texture-signatures", "active-skins", "active-models")) {
                plugin.getConfig().set(ROOT + "." + key + "." + id, null);
            }
            plugin.saveConfig();
            Player target = Bukkit.getPlayer(id);
            if (target != null) {
                plugin.restoreGulagSkin(target);
                target.sendMessage(GulagStyle.message("Tavo gulago bausmė &fnuimta&7."));
            }
            sender.sendMessage(GulagStyle.message("Žaidėjui &f" + args[1] + " &7gulago bausmė &fnuimta&7."));
            return true;
        }
        return handlePunishmentCommand(sender, args);
    }

    public boolean handlePunishmentCommand(CommandSender sender, String[] args) {
        if (!sender.hasPermission("gulagas.admin")) {
            sender.sendMessage(GulagStyle.message("&dNeturi teisės &7naudoti šios komandos."));
            return true;
        }
        if (args.length < 2) {
            sender.sendMessage(GulagStyle.message("Naudojimas: &f/gulags <žaidėjas> <priežastis>"));
            return true;
        }
        String reason = String.join(" ", Arrays.copyOfRange(args, 1, args.length)).trim();
        if (reason.isEmpty()) {
            sender.sendMessage(GulagStyle.message("Nurodyk bausmės priežastį: &f/gulags <žaidėjas> <priežastis>"));
            return true;
        }
        if (!(sender instanceof Player admin)) {
            sender.sendMessage(GulagStyle.message("Bausmę per GUI gali paskirti &ftik žaidėjas serveryje&7."));
            return true;
        }
        Player target = Bukkit.getPlayerExact(args[0]);
        if (target == null) {
            admin.sendMessage(GulagStyle.message("Žaidėjas turi būti &fprisijungęs&7."));
            return true;
        }
        openPunishmentGui(admin, target, reason);
        return true;
    }

    private void openPunishmentGui(Player admin, Player target, String reason) {
        GuiHolder holder = new GuiHolder(target.getUniqueId(), target.getName(), reason);
        String path = ROOT + ".prisoners." + target.getUniqueId() + ".";
        for (int i = 0; i < TASKS.length; i++) {
            holder.amounts[i] = Math.max(0, Math.min(MAX_OBJECTIVE,
                    plugin.getConfig().getInt(path + TASKS[i]) - plugin.getConfig().getInt(path + TASKS[i] + "-done")));
        }
        holder.inventory = Bukkit.createInventory(holder, 54, GulagStyle.title("Bausmė: " + target.getName()));
        render(holder);
        admin.openInventory(holder.inventory);
    }

    private void render(GuiHolder holder) {
        Inventory inventory = holder.inventory;
        inventory.setItem(4, item("PAPER", "Bausmės informacija", "Gulagas",
                "&7Paskirk žaidėjui darbo užduotis.", "&7Atlikęs jas, jis atgaus laisvę.", "",
                "&dŽaidėjas", "&7Vardas: &f" + holder.targetName,
                "&7Priežastis: &f" + holder.reason));
        addAmountControls(inventory, 19, "Anglies rūda", holder.amounts[0], "COAL_ORE");
        addAmountControls(inventory, 28, "Deepslate", holder.amounts[1], "DEEPSLATE");
        inventory.setItem(45, item("BARRIER", "Atšaukti", "Valdymas",
                "&7Uždaryti nekeičiant bausmės.", "", "&d► &fSpustelėk atšaukti"));
        inventory.setItem(49, item("EMERALD", "Paskirti bausmę", "Patvirtinimas",
                "&7Išsiųsti žaidėją į gulagą.", "&7Priežastis bus paskelbta visiems.", "",
                "&dUžduotys", "&7Anglis: &f" + holder.amounts[0],
                "&7Deepslate: &f" + holder.amounts[1], "", "&d► &fSpustelėk patvirtinti"));
    }

    private void addAmountControls(Inventory inventory, int start, String label, int amount, String icon) {
        int[] steps = {-64, -10, -1, 0, 1, 10, 64};
        for (int i = 0; i < steps.length; i++) {
            int step = steps[i];
            inventory.setItem(start + i, step == 0
                    ? item(icon, label, "Darbo užduotis",
                    "&7Nustatyk, kiek blokų reikia iškasti.", "&7Kiekis &f0 &7išjungia šią užduotį.", "",
                    "&dBausmė", "&7Paskirta blokų: &f" + amount)
                    : item(step < 0 ? "REDSTONE" : "LIME_DYE",
                    (step < 0 ? "" : "+") + step + " " + label, "Kiekio keitimas",
                    "&7Pakeisk šios užduoties kiekį.", "", "&dNustatymai",
                    "&7Dabar paskirta: &f" + amount, "&7Pokytis: &f" + (step > 0 ? "+" : "") + step,
                    "", "&d► &fSpustelėk " + (step < 0 ? "sumažinti" : "padidinti")));
        }
    }

    private ItemStack item(String material, String name, String category, String... lore) {
        ItemStack item = XMaterial.matchXMaterial(material).map(XMaterial::parseItem).orElse(null);
        if (item == null) return null;
        ItemMeta meta = item.getItemMeta();
        GulagStyle.decorate(meta, name, category, lore);
        item.setItemMeta(meta);
        return item;
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof GuiHolder holder)) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player admin) || !admin.hasPermission("gulagas.admin")) return;
        int slot = event.getRawSlot();
        if (slot == 45) {
            admin.closeInventory();
        } else if (slot == 49) {
            assign(admin, holder);
        } else {
            int[] starts = {19, 28};
            int[] steps = {-64, -10, -1, 0, 1, 10, 64};
            for (int i = 0; i < starts.length; i++) {
                int offset = slot - starts[i];
                if (offset >= 0 && offset < steps.length) {
                    holder.amounts[i] = Math.max(0, Math.min(MAX_OBJECTIVE, holder.amounts[i] + steps[offset]));
                    render(holder);
                    break;
                }
            }
        }
    }

    @EventHandler
    public void onInventoryDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof GuiHolder) event.setCancelled(true);
    }

    private void assign(Player admin, GuiHolder holder) {
        Player target = Bukkit.getPlayer(holder.target);
        if (target == null) {
            admin.sendMessage(GulagStyle.message("Žaidėjas &fatsijungė&7. Bausmė nepaskirta."));
            return;
        }
        if (holder.amounts[0] + holder.amounts[1] == 0) {
            admin.sendMessage(GulagStyle.message("Pasirink &fbent vieną užduotį&7. Bausmei nuimti: &f/gulagas nuimti <žaidėjas>"));
            return;
        }
        ConfigurationSection spawn = plugin.getConfig().getConfigurationSection(ROOT + ".spawn");
        World world = spawn == null ? null : Bukkit.getWorld(spawn.getString("world", ""));
        if (world == null) {
            admin.sendMessage(GulagStyle.message("Pirma nustatyk gulago vietą: &f/gulagas spawn"));
            return;
        }
        Location destination = new Location(world, spawn.getDouble("x"), spawn.getDouble("y"), spawn.getDouble("z"),
                (float) spawn.getDouble("yaw"), (float) spawn.getDouble("pitch"));
        if (!target.teleport(destination)) {
            admin.sendMessage(GulagStyle.message("&dNepavyko &7perkelti žaidėjo į gulagą. Bausmė nepakeista."));
            return;
        }
        String path = ROOT + ".prisoners." + holder.target + ".";
        plugin.getConfig().set(path + "name", target.getName());
        plugin.getConfig().set(path + "reason", holder.reason);
        for (int i = 0; i < TASKS.length; i++) {
            plugin.getConfig().set(path + TASKS[i], holder.amounts[i]);
            plugin.getConfig().set(path + TASKS[i] + "-done", 0);
        }
        plugin.saveConfig();
        plugin.prepareGulagInventory(target);
        plugin.applyGulagOutfit(target);
        target.sendMessage(GulagStyle.message("&dDarbo užduotys &8» &7Anglis: &f" + holder.amounts[0]
                + " &8| &7Deepslate: &f" + holder.amounts[1]));
        admin.sendMessage(GulagStyle.message("Gulago bausmė paskirta žaidėjui &f" + target.getName() + "&7."));
        admin.closeInventory();
        String announcement = GulagStyle.message("&f" + target.getName()
                + " &7išsiųstas į gulagą. &dPriežastis: &f" + holder.reason);
        for (Player player : Bukkit.getOnlinePlayers()) {
            player.sendMessage(announcement);
        }
    }

    private static final class GuiHolder implements InventoryHolder {
        private final UUID target;
        private final String targetName;
        private final String reason;
        private final int[] amounts = new int[TASKS.length];
        @Getter
        private Inventory inventory;

        private GuiHolder(UUID target, String targetName, String reason) {
            this.target = target;
            this.targetName = targetName;
            this.reason = reason;
        }
    }
}