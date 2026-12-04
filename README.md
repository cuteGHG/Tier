# Tier

Paper 1.21.11 plugin that fetches a player's profile from the public MCTiers
API v2 and exposes their highest tier across game modes through PlaceholderAPI.

## Requirements

- Paper 1.21.11 (Java 21)
- PlaceholderAPI
- MCTiers API access

## Placeholders

- `%mctiers_display%` or `%mctiers_best%` — configured game-mode icon and best tier
- `%mctiers_tier%` — best tier (for example `HT1`)
- `%mctiers_mode%` — game mode for that tier
- `%mctiers_icon%` — icon configured for that game mode

Player data is fetched asynchronously and cached. The first request may return
an empty value while the profile is being fetched. A missing profile or profile
without a recognized tier returns the configured `no-rank` value.

## Install

Download [Tier-1.1.0.jar](https://github.com/cuteGHG/Tier/raw/refs/heads/main/dist/Tier-1.1.0.jar)
or build with `mvn package`, then copy the JAR to the server's `plugins`
directory. Install PlaceholderAPI and restart the server. Configure the API
URL, optional API key, refresh interval, and mode icons in
`plugins/Tier/config.yml`.

The tier selector recognizes MCTiers' `HT1`–`HT5` and `LT1`–`LT5` values and
uses the game mode supplied with each tier, or the surrounding mode key in the
profile. Mode icons are text glyphs; use symbols supported by the server's font
or resource pack.
