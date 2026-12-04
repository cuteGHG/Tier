package de.cuteghg.tier;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;

final class TierParser {
    private static final Set<String> CONTAINER_KEYS =
            Set.of("data", "player", "profile", "tiers", "rankings", "modes", "results");

    private TierParser() {
    }

    static BestTier findBest(JsonElement response) {
        List<BestTier> candidates = new ArrayList<>();
        collect(response, new ArrayList<>(), candidates);
        return candidates.stream()
                .min(Comparator.comparingInt((BestTier tier) -> tierOrder(tier.tier()))
                        .thenComparing(tier -> tier.mode().toLowerCase(Locale.ROOT)))
                .orElse(null);
    }

    private static void collect(JsonElement element, List<String> path, List<BestTier> candidates) {
        if (element == null || element.isJsonNull()) {
            return;
        }
        if (element.isJsonArray()) {
            element.getAsJsonArray().forEach(child -> collect(child, path, candidates));
            return;
        }
        if (!element.isJsonObject()) {
            return;
        }

        JsonObject object = element.getAsJsonObject();
        String tier = firstTierValue(object);
        if (tier == null) {
            tier = tierFromNumericRanking(object);
        }
        if (tier != null) {
            String mode = firstString(object, "mode", "gameMode", "gamemode", "modeId", "kit");
            if (mode == null) {
                mode = findMode(path);
            }
            candidates.add(new BestTier(tier, mode == null ? "" : mode));
        }

        object.entrySet().forEach(entry -> {
            path.add(entry.getKey());
            collect(entry.getValue(), path, candidates);
            path.remove(path.size() - 1);
        });
    }

    private static String firstTierValue(JsonObject object) {
        for (String key : List.of("tier", "rank", "currentTier", "overallTier")) {
            if (object.has(key) && object.get(key).isJsonPrimitive()
                    && object.get(key).getAsJsonPrimitive().isString()) {
                String value = object.get(key).getAsString().trim().toUpperCase(Locale.ROOT);
                if (tierOrder(value) < Integer.MAX_VALUE) {
                    return value;
                }
            }
        }
        return null;
    }

    private static String tierFromNumericRanking(JsonObject object) {
        if (object.has("retired") && object.get("retired").isJsonPrimitive()
                && object.get("retired").getAsBoolean()) {
            String peakTier = formatTier(object, "peak_tier", "peak_pos");
            if (peakTier != null) {
                return peakTier;
            }
        }
        return formatTier(object, "tier", "pos");
    }

    private static String formatTier(JsonObject object, String tierKey, String positionKey) {
        if (!object.has(tierKey) || !object.has(positionKey)
                || !object.get(tierKey).isJsonPrimitive() || !object.get(positionKey).isJsonPrimitive()
                || !object.get(tierKey).getAsJsonPrimitive().isNumber()
                || !object.get(positionKey).getAsJsonPrimitive().isNumber()) {
            return null;
        }

        int tier = object.get(tierKey).getAsInt();
        int position = object.get(positionKey).getAsInt();
        if (tier < 1 || tier > 5 || (position != 0 && position != 1)) {
            return null;
        }
        return (position == 0 ? "HT" : "LT") + tier;
    }

    private static String firstString(JsonObject object, String... keys) {
        for (String key : keys) {
            if (object.has(key) && object.get(key).isJsonPrimitive()
                    && object.get(key).getAsJsonPrimitive().isString()) {
                return object.get(key).getAsString();
            }
        }
        return null;
    }

    private static String findMode(List<String> path) {
        for (int index = path.size() - 1; index >= 0; index--) {
            String key = path.get(index);
            if (!CONTAINER_KEYS.contains(key.toLowerCase(Locale.ROOT))) {
                return key;
            }
        }
        return null;
    }

    private static int tierOrder(String tier) {
        if (!tier.matches("(HT|LT)[1-5]")) {
            return Integer.MAX_VALUE;
        }
        int level = Character.digit(tier.charAt(2), 10);
        return (level - 1) * 2 + (tier.startsWith("HT") ? 0 : 1);
    }

    record BestTier(String tier, String mode) {
    }
}
