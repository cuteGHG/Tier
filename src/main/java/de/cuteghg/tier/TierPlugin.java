package de.cuteghg.tier;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

public final class TierPlugin extends JavaPlugin implements Listener {
    private final Map<UUID, Optional<TierParser.BestTier>> cache = new ConcurrentHashMap<>();
    private final Map<String, String> modeIcons = new ConcurrentHashMap<>();
    private final java.util.Set<UUID> requestsInProgress = ConcurrentHashMap.newKeySet();
    private final Map<UUID, Long> retryAfter = new ConcurrentHashMap<>();
    private String apiBaseUrl;
    private String apiKey;
    private String noRank;
    private int refreshSeconds;
    private TierExpansion expansion;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        loadSettings();
        getServer().getPluginManager().registerEvents(this, this);

        if (Bukkit.getPluginManager().getPlugin("PlaceholderAPI") != null) {
            expansion = new TierExpansion();
            expansion.register();
        } else {
            getLogger().warning("PlaceholderAPI is not installed; tier placeholders are unavailable.");
        }

        getServer().getScheduler().runTaskTimer(this, () -> {
            for (Player player : Bukkit.getOnlinePlayers()) {
                requestTier(player.getUniqueId(), player.getName());
            }
        }, refreshSeconds * 20L, refreshSeconds * 20L);
    }

    @Override
    public void onDisable() {
        if (expansion != null) {
            expansion.unregister();
        }
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        requestTier(player.getUniqueId(), player.getName());
    }

    private void loadSettings() {
        String configuredBaseUrl = getConfig().getString("api.base-url", "https://mctiers.com/api/v2")
                .replaceAll("/+$", "");
        if (configuredBaseUrl.equalsIgnoreCase("https://mctiers.asia/api/v1")) {
            configuredBaseUrl = "https://mctiers.com/api/v2";
            getConfig().set("api.base-url", configuredBaseUrl);
            saveConfig();
            getLogger().info("Updated the MCTiers API URL to v2.");
        }
        apiBaseUrl = configuredBaseUrl;
        apiKey = getConfig().getString("api.api-key", "").trim();
        refreshSeconds = Math.max(30, getConfig().getInt("api.refresh-seconds", 300));
        noRank = getConfig().getString("no-rank", "");

        ConfigurationSection icons = getConfig().getConfigurationSection("mode-icons");
        if (icons != null) {
            for (String mode : icons.getKeys(false)) {
                modeIcons.put(normalizeMode(mode), icons.getString(mode, ""));
            }
        }
    }

    private void requestTier(UUID playerId, String playerName) {
        Long retryTime = retryAfter.get(playerId);
        if (retryTime != null && System.currentTimeMillis() < retryTime) {
            return;
        }
        if (!requestsInProgress.add(playerId)) {
            return;
        }

        Bukkit.getScheduler().runTaskAsynchronously(this, () -> {
            try {
                cache.put(playerId, Optional.ofNullable(fetchBestTier(playerName)));
                retryAfter.remove(playerId);
            } catch (IOException | RuntimeException exception) {
                retryAfter.put(playerId, System.currentTimeMillis() + TimeUnit.SECONDS.toMillis(30));
                getLogger().warning("Could not fetch MCTiers profile for " + playerName + ": "
                        + exception.getMessage());
            } finally {
                requestsInProgress.remove(playerId);
            }
        });
    }

    private TierParser.BestTier fetchBestTier(String playerName) throws IOException {
        String encodedName = URLEncoder.encode(playerName, StandardCharsets.UTF_8);
        URI uri = URI.create(apiBaseUrl + "/profile/by-name/" + encodedName);
        HttpURLConnection connection = (HttpURLConnection) uri.toURL().openConnection();
        connection.setRequestMethod("GET");
        connection.setConnectTimeout((int) TimeUnit.SECONDS.toMillis(5));
        connection.setReadTimeout((int) TimeUnit.SECONDS.toMillis(5));
        connection.setRequestProperty("Accept", "application/json");
        connection.setRequestProperty("User-Agent", "Tier/1.1.0 (Paper plugin)");
        if (!apiKey.isEmpty()) {
            connection.setRequestProperty("X-API-Key", apiKey);
        }

        try {
            int status = connection.getResponseCode();
            if (status == HttpURLConnection.HTTP_NOT_FOUND) {
                return null;
            }
            if (status < 200 || status >= 300) {
                String responseBody = readErrorBody(connection);
                throw new IOException("MCTiers returned HTTP " + status
                        + (responseBody.isBlank() ? "" : ": " + responseBody));
            }

            try (InputStream input = connection.getInputStream()) {
                JsonElement response = JsonParser.parseReader(
                        new java.io.InputStreamReader(input, StandardCharsets.UTF_8));
                return TierParser.findBest(response);
            }
        } finally {
            connection.disconnect();
        }
    }

    private static String readErrorBody(HttpURLConnection connection) throws IOException {
        InputStream errorStream = connection.getErrorStream();
        if (errorStream == null) {
            return "";
        }
        try (InputStream input = errorStream) {
            byte[] body = input.readNBytes(1024);
            return new String(body, StandardCharsets.UTF_8).replaceAll("\\s+", " ").trim();
        }
    }

    private String getValue(OfflinePlayer player, String key) {
        if (player == null) {
            return "";
        }
        Optional<TierParser.BestTier> cachedTier = cache.get(player.getUniqueId());
        if (cachedTier == null) {
            if (player.getName() != null) {
                requestTier(player.getUniqueId(), player.getName());
            }
            return "";
        }
        if (cachedTier.isEmpty()) {
            return noRank;
        }
        TierParser.BestTier bestTier = cachedTier.get();
        return switch (key.toLowerCase(java.util.Locale.ROOT)) {
            case "tier" -> bestTier.tier();
            case "mode" -> bestTier.mode();
            case "icon" -> modeIcons.getOrDefault(normalizeMode(bestTier.mode()), "");
            case "display", "best" -> {
                String icon = modeIcons.getOrDefault(normalizeMode(bestTier.mode()), "");
                yield icon.isEmpty() ? bestTier.tier() : icon + " " + bestTier.tier();
            }
            default -> null;
        };
    }

    private static String normalizeMode(String mode) {
        return mode.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }

    private final class TierExpansion extends PlaceholderExpansion {
        @Override
        public String getIdentifier() {
            return "mctiers";
        }

        @Override
        public String getAuthor() {
            return "cuteGHG";
        }

        @Override
        public String getVersion() {
            return getDescription().getVersion();
        }

        @Override
        public boolean persist() {
            return true;
        }

        @Override
        public String onRequest(OfflinePlayer player, String params) {
            return getValue(player, params);
        }
    }
}
