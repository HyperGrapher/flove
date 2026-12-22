package com.hypergrapher.flove.core.ui.games

import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.hypergrapher.flove.core.designsystem.FloveIcons
import com.hypergrapher.flove.core.designsystem.games.GameStep
import com.hypergrapher.flove.core.model.games.GameMood
import com.hypergrapher.flove.core.model.games.GameType
import com.hypergrapher.flove.core.model.games.RoundCard
import com.hypergrapher.flove.core.ui.R

/*
 * The words of the games in the app's language (docs/design/13-explore-games.md §14). Deck titles and prompts are not
 * here: they come from the database, in English only (D-G13).
 */

val GameType.nameRes: Int
    @StringRes get() =
        when (this) {
            GameType.KnowMe -> R.string.game_type_know_me
            GameType.ThisOrThat -> R.string.game_type_this_or_that
            GameType.MostLikely -> R.string.game_type_most_likely
            GameType.DeepTalk -> R.string.game_type_deep_talk
            GameType.SamePage -> R.string.game_type_same_page
            GameType.WishList -> R.string.game_type_wish_list
            GameType.GrowTogether -> R.string.game_type_grow_together
        }

val GameType.areaRes: Int
    @StringRes get() =
        when (this) {
            GameType.KnowMe -> R.string.game_type_know_me_area
            GameType.ThisOrThat -> R.string.game_type_this_or_that_area
            GameType.MostLikely -> R.string.game_type_most_likely_area
            GameType.DeepTalk -> R.string.game_type_deep_talk_area
            GameType.SamePage -> R.string.game_type_same_page_area
            GameType.WishList -> R.string.game_type_wish_list_area
            GameType.GrowTogether -> R.string.game_type_grow_together_area
        }

val GameType.lineRes: Int
    @StringRes get() =
        when (this) {
            GameType.KnowMe -> R.string.game_type_know_me_line
            GameType.ThisOrThat -> R.string.game_type_this_or_that_line
            GameType.MostLikely -> R.string.game_type_most_likely_line
            GameType.DeepTalk -> R.string.game_type_deep_talk_line
            GameType.SamePage -> R.string.game_type_same_page_line
            GameType.WishList -> R.string.game_type_wish_list_line
            GameType.GrowTogether -> R.string.game_type_grow_together_line
        }

/** The types this version of the app can play, in the order they are shown. */
val PlayableTypes = GameType.entries.toList()

/** How a round of this type goes, with the partner's name filled in. A check-up ([checkUp]) has its own three steps. */
@Suppress("LongMethod") // the steps of every type in one place
@Composable
fun gameSteps(
    type: GameType,
    partner: String,
    checkUp: Boolean = type == GameType.GrowTogether,
): List<GameStep> {
    val rows =
        when (type) {
            GameType.KnowMe -> {
                listOf(
                    Triple(FloveIcons.Pencil, R.string.game_step_know_me_1, R.string.game_step_know_me_1_text),
                    Triple(FloveIcons.Sparkles, R.string.game_step_know_me_2, R.string.game_step_know_me_2_text),
                    Triple(FloveIcons.Heart, R.string.game_step_know_me_3, R.string.game_step_know_me_3_text),
                    Triple(FloveIcons.BookOpen, R.string.game_step_know_me_4, R.string.game_step_know_me_4_text),
                )
            }

            GameType.ThisOrThat -> {
                listOf(
                    Triple(FloveIcons.Zap, R.string.game_step_this_or_that_1, R.string.game_step_this_or_that_1_text),
                    Triple(FloveIcons.Eye, R.string.game_step_this_or_that_2, R.string.game_step_this_or_that_2_text),
                    Triple(FloveIcons.Smile, R.string.game_step_this_or_that_3, R.string.game_step_this_or_that_3_text),
                )
            }

            GameType.MostLikely -> {
                listOf(
                    Triple(FloveIcons.Hand, R.string.game_step_most_likely_1, R.string.game_step_most_likely_1_text),
                    Triple(
                        FloveIcons.PartyPopper,
                        R.string.game_step_most_likely_2,
                        R.string.game_step_most_likely_2_text,
                    ),
                    Triple(FloveIcons.Heart, R.string.game_step_most_likely_3, R.string.game_step_most_likely_3_text),
                )
            }

            GameType.SamePage -> {
                sides
            }

            GameType.WishList -> {
                listOf(
                    Triple(FloveIcons.Hand, R.string.game_step_wish_list_1, R.string.game_step_wish_list_1_text),
                    Triple(FloveIcons.Lock, R.string.game_step_wish_list_2, R.string.game_step_wish_list_2_text),
                    Triple(
                        FloveIcons.CalendarHeart,
                        R.string.game_step_wish_list_3,
                        R.string.game_step_wish_list_3_text,
                    ),
                )
            }

            GameType.GrowTogether -> {
                if (checkUp) checkUpSteps else sides
            }

            GameType.DeepTalk -> {
                listOf(
                    Triple(FloveIcons.Footprints, R.string.game_step_deep_talk_1, R.string.game_step_deep_talk_1_text),
                    Triple(FloveIcons.Lock, R.string.game_step_deep_talk_2, R.string.game_step_deep_talk_2_text),
                    Triple(
                        FloveIcons.MessageCircleHeart,
                        R.string.game_step_deep_talk_3,
                        R.string.game_step_deep_talk_3_text,
                    ),
                )
            }
        }
    return rows.map { (icon, title, text) ->
        GameStep(icon, stringResource(title, partner), stringResource(text, partner))
    }
}

private val sides =
    listOf(
        Triple(FloveIcons.SlidersHorizontal, R.string.game_step_same_page_1, R.string.game_step_same_page_1_text),
        Triple(FloveIcons.Heart, R.string.game_step_same_page_2, R.string.game_step_same_page_2_text),
        Triple(FloveIcons.MessageCircleHeart, R.string.game_step_same_page_3, R.string.game_step_same_page_3_text),
    )

private val checkUpSteps =
    listOf(
        Triple(FloveIcons.EyeOff, R.string.game_step_check_up_1, R.string.game_step_check_up_1_text),
        Triple(FloveIcons.HandHeart, R.string.game_step_check_up_2, R.string.game_step_check_up_2_text),
        Triple(FloveIcons.FlaskConical, R.string.game_step_check_up_3, R.string.game_step_check_up_3_text),
    )

/** The four answers of a check-up, best first (1 to 4 on the server). */
val RatingLabels =
    listOf(R.string.game_rate_1, R.string.game_rate_2, R.string.game_rate_3, R.string.game_rate_4)

/** The area of a prompt; an area this version does not know has no name. */
@StringRes
fun promptAreaRes(area: String): Int? =
    when (area) {
        "love_map" -> R.string.game_area_love_map
        "fondness" -> R.string.game_area_fondness
        "support" -> R.string.game_area_support
        "communication" -> R.string.game_area_communication
        "conflict_repair" -> R.string.game_area_conflict_repair
        "fun_play" -> R.string.game_area_fun_play
        "novelty" -> R.string.game_area_novelty
        "affection" -> R.string.game_area_affection
        "trust" -> R.string.game_area_trust
        "shared_dreams" -> R.string.game_area_shared_dreams
        "everyday_life" -> R.string.game_area_everyday_life
        "family_friends" -> R.string.game_area_family_friends
        "distance" -> R.string.game_area_distance
        else -> null
    }

val GameMood.labelRes: Int
    @StringRes get() =
        when (this) {
            GameMood.Laugh -> R.string.game_mood_laugh
            GameMood.Learn -> R.string.game_mood_learn
            GameMood.Deep -> R.string.game_mood_deep
            GameMood.Plan -> R.string.game_mood_plan
            GameMood.Closer -> R.string.game_mood_closer
        }

@StringRes
fun depthRes(level: Int): Int =
    when (level) {
        1 -> R.string.game_depth_light
        2 -> R.string.game_depth_personal
        else -> R.string.game_depth_deep
    }

@StringRes
fun depthTextRes(level: Int): Int =
    when (level) {
        1 -> R.string.game_depth_light_text
        2 -> R.string.game_depth_personal_text
        else -> R.string.game_depth_deep_text
    }

@StringRes
fun rungRes(depth: Int): Int =
    when (depth) {
        1 -> R.string.game_rung_1
        2 -> R.string.game_rung_2
        else -> R.string.game_rung_3
    }

/** "Light", or "Light to personal" for a deck that goes further. */
@StringRes
fun depthRangeRes(
    from: Int,
    to: Int,
): Int =
    when {
        from >= to -> depthRes(from)
        from == 1 && to == 2 -> R.string.game_depth_light_personal
        from == 1 -> R.string.game_depth_light_deep
        else -> R.string.game_depth_personal_deep
    }

/** The result of a finished round in one line, always as a shared count. */
@Composable
@ReadOnlyComposable
fun resultLine(round: RoundCard): String {
    val s = round.summary ?: return ""
    return when (round.type) {
        GameType.KnowMe -> stringResource(R.string.game_result_know_me, s.count, s.total)
        GameType.ThisOrThat -> stringResource(R.string.game_result_this_or_that, s.count, s.total)
        GameType.MostLikely -> stringResource(R.string.game_result_most_likely, s.count, s.total)
        GameType.DeepTalk, null -> pluralStringResource(R.plurals.game_result_deep_talk, s.count, s.count)
        GameType.WishList -> sharedCount(s.count, R.plurals.game_result_wish_list, R.string.game_result_wish_none)
        GameType.SamePage, GameType.GrowTogether -> sides(round)
    }
}

@Composable
@ReadOnlyComposable
private fun sharedCount(
    count: Int,
    @PluralsRes some: Int,
    @StringRes none: Int,
) = if (count == 0) stringResource(none) else pluralStringResource(some, count, count)

@Composable
@ReadOnlyComposable
private fun sides(round: RoundCard): String {
    val count = round.summary?.count ?: 0
    val total = round.summary?.total ?: 0
    return when {
        round.checkUp -> sharedCount(count, R.plurals.game_result_check_up, R.string.game_result_check_up_none)
        else -> stringResource(R.string.game_result_same_page, count, total)
    }
}

/** The types whose results count what we went on talking about. */
private val OpenTypes = setOf(GameType.DeepTalk, GameType.SamePage, GameType.GrowTogether)

/** What else a finished round brought; null when there is nothing to tell. */
@Composable
@ReadOnlyComposable
fun resultSub(round: RoundCard): String? {
    val s = round.summary ?: return null
    return when {
        round.type == GameType.KnowMe && s.new > 0 -> {
            pluralStringResource(R.plurals.game_sub_new, s.new, s.new)
        }

        round.type == GameType.ThisOrThat && s.debates > 0 -> {
            pluralStringResource(R.plurals.game_sub_debates, s.debates, s.debates)
        }

        round.type == GameType.MostLikely && s.bothMe > 0 -> {
            pluralStringResource(R.plurals.game_sub_both_me, s.bothMe, s.bothMe)
        }

        round.checkUp && s.match -> {
            stringResource(R.string.game_sub_match)
        }

        round.type in OpenTypes && round.threads > 0 -> {
            pluralStringResource(R.plurals.game_sub_threads, round.threads, round.threads)
        }

        else -> {
            null
        }
    }
}
