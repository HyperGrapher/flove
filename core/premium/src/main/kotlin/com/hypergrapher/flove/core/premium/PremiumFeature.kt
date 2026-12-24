package com.hypergrapher.flove.core.premium

import androidx.annotation.StringRes
import androidx.compose.ui.graphics.vector.ImageVector
import com.hypergrapher.flove.core.designsystem.FloveIcons

/**
 * What premium unlocks (docs/design/07-premium.md 1). The Premium screen lists the ones with [inList]; a gate or a
 * limit sheet passes one as the "highlight" so the Premium screen shows where the person came from.
 */
enum class PremiumFeature(
    val id: String,
    val icon: ImageVector,
    @StringRes val title: Int,
    @StringRes val body: Int,
    val inList: Boolean = true,
) {
    QuestionPacks(
        "question_packs",
        FloveIcons.Sparkles,
        R.string.premium_feature_packs_title,
        R.string.premium_feature_packs_body,
    ),
    QuestionHistory(
        "question_history",
        FloveIcons.History,
        R.string.premium_feature_history_title,
        R.string.premium_feature_history_body,
        inList = false,
    ),
    Games("games", FloveIcons.Gamepad2, R.string.premium_feature_games_title, R.string.premium_feature_games_body),
    Letters("letters", FloveIcons.Mail, R.string.premium_feature_letters_title, R.string.premium_feature_letters_body),
    Photos("photos", FloveIcons.Images, R.string.premium_feature_photos_title, R.string.premium_feature_photos_body),
    MemoryPlaces(
        "memory_places",
        FloveIcons.MapPinned,
        R.string.premium_feature_memory_places_title,
        R.string.premium_feature_memory_places_body,
    ),
    Location(
        "location",
        FloveIcons.MapPin,
        R.string.premium_feature_location_title,
        R.string.premium_feature_location_body,
    ),
    Widgets(
        "widgets",
        FloveIcons.LayoutGrid,
        R.string.premium_feature_widgets_title,
        R.string.premium_feature_widgets_body,
    ),
    Appreciations(
        "appreciations",
        FloveIcons.HandHeart,
        R.string.premium_feature_appreciations_title,
        R.string.premium_feature_appreciations_body,
    ),
    ;

    companion object {
        fun fromId(id: String?): PremiumFeature? = entries.firstOrNull { it.id == id }
    }
}
