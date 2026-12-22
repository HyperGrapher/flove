package com.hypergrapher.flove.core.model.games

/**
 * The game types (docs/design/13-explore-games.md §4). [key] is the value of `game_types.key` in the database.
 * M14 plays the first four; the others are in the database but switched off until M15.
 */
enum class GameType(
    val key: String,
) {
    KnowMe("know_me"),
    ThisOrThat("this_or_that"),
    MostLikely("most_likely"),
    DeepTalk("deep_talk"),
    SamePage("same_page"),
    WishList("wish_list"),
    GrowTogether("grow_together"),
    ;

    companion object {
        /** Null for a type this version of the app does not know yet. */
        fun fromKey(key: String?): GameType? = entries.firstOrNull { it.key == key }
    }
}
