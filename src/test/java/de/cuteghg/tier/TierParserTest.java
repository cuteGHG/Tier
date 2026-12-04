package de.cuteghg.tier;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class TierParserTest {
    @Test
    void selectsHighestTierAndItsModeFromMctiersEnvelope() {
        var response = JsonParser.parseString("""
                {
                  "data": {
                    "tiers": {
                      "sword": {"tier": "LT1"},
                      "uhc": {"tier": "HT2"},
                      "axe": {"tier": "HT1"}
                    }
                  }
                }
                """);

        TierParser.BestTier best = TierParser.findBest(response);

        assertEquals(new TierParser.BestTier("HT1", "axe"), best);
    }

    @Test
    void readsModeFromTierEntryWhenAvailable() {
        var response = JsonParser.parseString("""
                {"data":{"tiers":[{"mode":"nethpot","tier":"LT2"}]}}
                """);

        TierParser.BestTier best = TierParser.findBest(response);

        assertEquals(new TierParser.BestTier("LT2", "nethpot"), best);
    }

    @Test
    void parsesMctiersV2NumericRankingsAndSelectsHighestTier() {
        var response = JsonParser.parseString("""
                {
                  "uuid": "player-uuid",
                  "name": "Player",
                  "rankings": {
                    "sword": {"tier": 1, "pos": 1, "retired": false},
                    "uhc": {"tier": 2, "pos": 0, "retired": false},
                    "crystal": {"tier": 3, "pos": 0, "retired": false}
                  }
                }
                """);

        TierParser.BestTier best = TierParser.findBest(response);

        assertEquals(new TierParser.BestTier("LT1", "sword"), best);
    }

    @Test
    void usesPeakTierForRetiredMctiersV2Ranking() {
        var response = JsonParser.parseString("""
                {
                  "rankings": {
                    "sword": {
                      "tier": 4,
                      "pos": 1,
                      "peak_tier": 1,
                      "peak_pos": 0,
                      "retired": true
                    }
                  }
                }
                """);

        TierParser.BestTier best = TierParser.findBest(response);

        assertEquals(new TierParser.BestTier("HT1", "sword"), best);
    }

    @Test
    void returnsNoRankWhenProfileHasNoTier() {
        var response = JsonParser.parseString("""
                {"data":{"username":"Player","tiers":{}}}
                """);

        assertNull(TierParser.findBest(response));
    }
}
