package lt.gulagas.tasks;

import com.destroystokyo.paper.profile.PlayerProfile;
import com.destroystokyo.paper.profile.ProfileProperty;
import org.bukkit.entity.Player;
import org.bukkit.profile.PlayerTextures;

import java.io.File;
import java.net.URL;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Level;

final class SkinService {
    private final GulagTasksPlugin plugin;
    private final ConcurrentHashMap<UUID, AtomicBoolean> pendingPlayers = new ConcurrentHashMap<>();

    SkinService(GulagTasksPlugin plugin) {
        this.plugin = plugin;
    }

    void applyOutfit(Player player) {
        apply(player, false);
    }

    void applyGulagOutfit(Player player) {
        apply(player, true);
    }

    private void apply(Player player, boolean gulag) {
        UUID playerId = player.getUniqueId();
        String id = playerId.toString();
        AtomicBoolean pending = pendingPlayers.computeIfAbsent(playerId, ignored -> new AtomicBoolean());
        if (!pending.compareAndSet(false, true)) {
            player.sendMessage(GulagStyle.message("Tavo skinas jau &fapdorojamas&7. Palauk."));
            return;
        }
        File outfit = new File(plugin.getDataFolder(), plugin.getConfig().getString("outfit-image", "outfit.png"));
        if (!outfit.isFile()) {
            File[] pngs = plugin.getDataFolder().listFiles((directory, name) -> name.toLowerCase(Locale.ROOT).endsWith(".png"));
            if (pngs != null && pngs.length == 1) {
                outfit = pngs[0];
            } else {
                pending.set(false);
                pendingPlayers.remove(playerId, pending);
                player.sendMessage(GulagStyle.message("&dNerastas aprangos PNG&7. Įdėk jį į &fplugins/SkinOutfitSwapper/ &7arba nurodyk &foutfit-image &7nustatymą."));
                return;
            }
        }
        PlayerTextures textures = player.getPlayerProfile().getTextures();
        URL liveSkin = textures.getSkin();
        String skin = liveSkin == null ? null : liveSkin.toExternalForm();
        String model = textures.getSkinModel() == null ? "CLASSIC" : textures.getSkinModel().name();
        ProfileProperty property = findTextureProperty(player);
        String restorePath = "gulagas.skin-restores." + id;
        if (gulag) {
            if (skin == null) {
                skin = plugin.getConfig().getString("active-skins." + id);
                model = plugin.getConfig().getString("active-models." + id, model);
            }
            if (!plugin.getConfig().contains(restorePath)) {
                plugin.getConfig().set(restorePath + ".skin", skin);
                plugin.getConfig().set(restorePath + ".model", model);
                plugin.getConfig().set(restorePath + ".texture-value", property == null
                        ? plugin.getConfig().getString("active-texture-values." + id) : property.getValue());
                plugin.getConfig().set(restorePath + ".texture-signature", property == null
                        ? plugin.getConfig().getString("active-texture-signatures." + id) : property.getSignature());
                plugin.saveConfig();
            } else {
                skin = plugin.getConfig().getString(restorePath + ".skin", skin);
                model = plugin.getConfig().getString(restorePath + ".model", model);
            }
        } else {
            skin = plugin.getConfig().getString("saved-skins." + id, skin);
            model = plugin.getConfig().getString("saved-models." + id, model);
        }
        if (skin == null) {
            pending.set(false);
            pendingPlayers.remove(playerId, pending);
            player.sendMessage(GulagStyle.message("&dNepavyko &7rasti tavo originalaus skino tekstūros."));
            return;
        }
        final String originalSkin = skin;
        final String originalModel = model;
        final File outfitFile = outfit;
        String endpoint = plugin.getConfig().getString("mineskin.endpoint", "https://api.mineskin.org/generate/upload");
        String apiKey = plugin.getConfig().getString("mineskin.api-key", "");
        player.sendMessage(GulagStyle.message(gulag ? "Paruošiama &fgulago apranga&7..." : "Kuriamas &ftavo skino variantas&7..."));
        CompletableFuture.supplyAsync(() -> {
            try {
                return MineSkinClient.upload(SkinImageMerger.merge(new URL(originalSkin), outfitFile), endpoint, apiKey);
            } catch (Exception exception) {
                throw new CompletionException(exception);
            }
        }).whenComplete((generated, failure) -> {
            if (!plugin.isEnabled()) {
                pending.set(false);
                pendingPlayers.remove(playerId, pending);
                return;
            }
            plugin.getServer().getScheduler().runTask(plugin, () -> {
                pending.set(false);
                pendingPlayers.remove(playerId, pending);
                if (failure != null) {
                    Throwable cause = failure instanceof CompletionException && failure.getCause() != null
                            ? failure.getCause() : failure;
                    plugin.getLogger().log(Level.WARNING, "Nepavyko sugeneruoti skino žaidėjui " + player.getName(), cause);
                    if (player.isOnline()) player.sendMessage(GulagStyle.message("Skino pakeisti &dnepavyko&7. Patikrink &fMineSkin &7nustatymus."));
                    return;
                }
                if (gulag && !plugin.getConfig().contains("gulagas.prisoners." + id)) return;
                if (!gulag && plugin.getConfig().contains("gulagas.prisoners." + id)) {
                    if (player.isOnline()) applyGulagOutfit(player);
                    return;
                }
                if (!gulag) {
                    plugin.getConfig().set("saved-skins." + id, originalSkin);
                    plugin.getConfig().set("saved-models." + id, originalModel);
                }
                String prefix = gulag ? "gulagas." : "";
                plugin.getConfig().set(prefix + "active-skins." + id, generated.skinUrl());
                plugin.getConfig().set(prefix + "active-models." + id, generated.model());
                plugin.getConfig().set(prefix + "active-texture-values." + id, generated.textureValue());
                plugin.getConfig().set(prefix + "active-texture-signatures." + id, generated.signature());
                plugin.saveConfig();
                if (player.isOnline()) {
                    setTextureProperty(player, generated.textureValue(), generated.signature());
                    player.sendMessage(GulagStyle.message(gulag ? "Gulago apranga &fpritaikyta &7iki bausmės pabaigos."
                            : "Apranga &fpakeista&7, o veidas ir plaukai išsaugoti."));
                }
            });
        });
    }

    void restoreGulagSkin(Player player) {
        String id = player.getUniqueId().toString();
        String path = "gulagas.skin-restores." + id;
        String skin = plugin.getConfig().getString(path + ".skin");
        String model = plugin.getConfig().getString(path + ".model", "CLASSIC");
        String value = plugin.getConfig().getString(path + ".texture-value");
        String signature = plugin.getConfig().getString(path + ".texture-signature");
        plugin.getConfig().set(path, null);
        clearActive(id, "gulagas.");
        plugin.saveConfig();
        if (value != null) setTextureProperty(player, value, signature);
        else if (skin != null) setSkin(player, skin, model);
    }

    void resetSkin(Player player) {
        String id = player.getUniqueId().toString();
        String skin = plugin.getConfig().getString("saved-skins." + id);
        if (skin == null) {
            player.sendMessage(GulagStyle.message("&fNėra &7išsaugoto originalaus skino."));
            return;
        }
        String model = plugin.getConfig().getString("saved-models." + id, "CLASSIC");
        plugin.getConfig().set("saved-skins." + id, null);
        plugin.getConfig().set("saved-models." + id, null);
        clearActive(id, "");
        plugin.saveConfig();
        setSkin(player, skin, model);
        player.sendMessage(GulagStyle.message("Sugrąžintas &foriginalus tavo skinas&7."));
    }

    void reapplyActiveSkin(Player player) {
        String id = player.getUniqueId().toString();
        boolean gulag = plugin.getConfig().contains("gulagas.prisoners." + id);
        if (!gulag && plugin.getConfig().contains("gulagas.skin-restores." + id)) {
            restoreGulagSkin(player);
            return;
        }
        String prefix = gulag ? "gulagas." : "";
        String value = plugin.getConfig().getString(prefix + "active-texture-values." + id);
        String signature = plugin.getConfig().getString(prefix + "active-texture-signatures." + id);
        if (value != null) {
            setTextureProperty(player, value, signature);
        } else if (gulag) {
            applyGulagOutfit(player);
        } else {
            String skin = plugin.getConfig().getString("active-skins." + id);
            if (skin != null) setSkin(player, skin, plugin.getConfig().getString("active-models." + id, "CLASSIC"));
        }
    }

    private void clearActive(String id, String prefix) {
        for (String key : new String[]{"active-skins", "active-models", "active-texture-values", "active-texture-signatures"}) {
            plugin.getConfig().set(prefix + key + "." + id, null);
        }
    }

    private ProfileProperty findTextureProperty(Player player) {
        for (ProfileProperty property : player.getPlayerProfile().getProperties()) {
            if (property.getName().equals("textures")) return property;
        }
        return null;
    }

    private void setTextureProperty(Player player, String value, String signature) {
        PlayerProfile profile = player.getPlayerProfile();
        profile.removeProperty("textures");
        profile.setProperty(new ProfileProperty("textures", value, signature == null || signature.isEmpty() ? null : signature));
        player.setPlayerProfile(profile);
    }

    private void setSkin(Player player, String skin, String model) {
        try {
            PlayerProfile profile = player.getPlayerProfile();
            PlayerTextures textures = profile.getTextures();
            textures.setSkin(new URL(skin), "SLIM".equalsIgnoreCase(model)
                    ? PlayerTextures.SkinModel.SLIM : PlayerTextures.SkinModel.CLASSIC);
            profile.setTextures(textures);
            player.setPlayerProfile(profile);
        } catch (Exception exception) {
            plugin.getLogger().log(Level.WARNING, "Nepavyko atkurti žaidėjo skino", exception);
        }
    }
}