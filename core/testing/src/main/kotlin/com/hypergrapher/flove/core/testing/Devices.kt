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

    /** Modern width, very tall: component gallery sections that do not fit one screen. */
    TallModern("modern", "w411dp-h1800dp-xxhdpi"),

    /** S7 Edge width (compact), very tall, at a lower density to keep the PNG small. */
    TallSmall("small", "w360dp-h1800dp-xxhdpi"),
}

enum class FloveLocale(
    val id: String,
) {
    En("en"),
    De("de"),
}
