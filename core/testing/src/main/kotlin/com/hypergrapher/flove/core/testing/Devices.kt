package com.hypergrapher.flove.core.testing

/** Screen configurations screenshots are rendered at (docs/design/10-testing.md §2). */
enum class FloveDevice(
    val id: String,
    val qualifiers: String,
) {
    /** Galaxy S7 Edge size: the smallest screen the app must handle. */
    Small("small", "w360dp-h640dp-xxxhdpi"),

    /** A typical 2024+ phone. */
    Modern("modern", "w411dp-h891dp-xxhdpi"),
}

enum class FloveLocale(
    val id: String,
) {
    En("en"),
    De("de"),
}
