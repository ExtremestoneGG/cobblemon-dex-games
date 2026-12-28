package io.github.extremestonegg.cobbleverse;

import java.util.UUID;
import java.nio.charset.StandardCharsets;

/** Neutral representation for imports. Storage, species and identities do not depend on screen positions. */
record CampaignPokemon(String source, int dex, int level, int experience, boolean shiny,
                       int nature, int gender, int friendship, int ivs, long evs, boolean party, int position,
                       byte[] boxed, int[] moves, int[] pp, String nickname, int hp, int maxHp,
                       int status, int held, int ppUps, int abilitySlot, int ball) {
    int slot() { return (party?0:6)+position; }
    UUID identity(String campaign, UUID owner) {
        return UUID.nameUUIDFromBytes(("cobblegames/" + campaign + "/" + owner + "/" + source)
                .getBytes(StandardCharsets.UTF_8));
    }
}
