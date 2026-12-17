package com.hypergrapher.flove.core.model

import java.time.Instant
import java.time.LocalDate

/** A person's profile (own or partner's). `isTester` is set by the owner in the SQL editor, never by the app. */
data class Profile(
    val id: String,
    val displayName: String,
    val avatarPath: String? = null,
    val birthday: LocalDate? = null,
    val locale: String = "en",
    val timezone: String = "UTC",
    val loveLanguage: String? = null,
    val relationshipType: String? = null,
    val livingSituation: String? = null,
    val onboardingStep: Int = 0,
    val isTester: Boolean = false,
    val lastActiveAt: Instant? = null,
    /** When the story started; kept here until pairing copies it to the couple. */
    val togetherSince: LocalDate? = null,
)

/** Fields the app may change on its own profile. Null means "leave as it is". */
data class ProfilePatch(
    val displayName: String? = null,
    val avatarPath: String? = null,
    val birthday: LocalDate? = null,
    val locale: String? = null,
    val timezone: String? = null,
    val loveLanguage: String? = null,
    val relationshipType: String? = null,
    val livingSituation: String? = null,
    val onboardingStep: Int? = null,
)

/** Onboarding: steps are numbered from 0; [DONE] means set-up is finished (paired, or skipped for later). */
object OnboardingSteps {
    const val NAME = 0
    const val PHOTO = 1
    const val START_DATE = 2
    const val PAIR = 3
    const val DONE = 4
    const val NAME_MAX_LENGTH = 30
}
