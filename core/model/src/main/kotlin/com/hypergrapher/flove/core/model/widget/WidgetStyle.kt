package com.hypergrapher.flove.core.model.widget

/** How a home-screen widget is painted (M18). The styles other than [Love] belong to Flove Premium. */
enum class WidgetStyle(
    val key: String,
    val premium: Boolean,
) {
    Love("love", premium = false),
    Glass("glass", premium = true),
    Warm("warm", premium = true),
    ;

    /** What is drawn: the chosen style, or the free one while the couple has no premium. The choice is kept. */
    fun shownWith(premiumActive: Boolean): WidgetStyle = if (premium && !premiumActive) Love else this

    companion object {
        fun ofKey(key: String?): WidgetStyle = entries.firstOrNull { it.key == key } ?: Love
    }
}
