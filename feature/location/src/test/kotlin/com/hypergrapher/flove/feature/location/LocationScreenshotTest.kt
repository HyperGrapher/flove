package com.hypergrapher.flove.feature.location

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.hypergrapher.flove.core.designsystem.FloveSheetSurface
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.location.LocationAccess
import com.hypergrapher.flove.core.location.LocationPermission
import com.hypergrapher.flove.core.map.FloveMapState
import com.hypergrapher.flove.core.map.LocalMapSurface
import com.hypergrapher.flove.core.map.MapSketch
import com.hypergrapher.flove.core.map.MapStatus
import com.hypergrapher.flove.core.model.games.GamePeople
import com.hypergrapher.flove.core.model.location.AtPlace
import com.hypergrapher.flove.core.model.location.GeoPoint
import com.hypergrapher.flove.core.model.location.LocationSide
import com.hypergrapher.flove.core.model.location.LocationState
import com.hypergrapher.flove.core.model.location.LocationWish
import com.hypergrapher.flove.core.model.location.Place
import com.hypergrapher.flove.core.model.location.PlaceIcon
import com.hypergrapher.flove.core.model.location.ShareMode
import com.hypergrapher.flove.core.model.location.SharedPosition
import com.hypergrapher.flove.core.model.location.wishing
import com.hypergrapher.flove.core.testing.FloveDevice
import com.hypergrapher.flove.core.testing.FloveLocale
import com.hypergrapher.flove.core.testing.captureScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Duration
import java.time.Instant

/** The location screens in every state (docs/design/06-location.md §9); the map is the drawn one. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class LocationScreenshotTest {
    @get:Rule val rule = createComposeRule()

    private fun shoot(
        name: String,
        device: FloveDevice,
        locale: FloveLocale,
        end: Boolean = false,
        scale: Float = 1f,
        content: @Composable () -> Unit,
    ) = rule.captureScreen(name, device, locale, scale, scrollToEnd = end, systemBars = true) {
        val sketch = remember { MapStatusHolder }
        CompositionLocalProvider(
            LocalMapSurface provides { s, c, i, _, m -> MapSketch(s, c, i, m, sketch.status) },
        ) { Box(Modifier.fillMaxSize().background(FloveTheme.colors.bg)) { content() } }
    }

    /** People name their places in their own language. */
    private fun LocationState.named(locale: FloveLocale) =
        if (locale == FloveLocale.En) {
            this
        } else {
            copy(places = places.map { it.copy(name = if (it.id == "home") "Zuhause" else "Arbeit") })
        }

    private fun consent(
        name: String,
        state: LocationUiState,
        device: FloveDevice,
        locale: FloveLocale,
        end: Boolean = false,
        limits: PhoneLimits = PhoneLimits(),
        scale: Float = 1f,
    ) = shoot(name, device, locale, end, scale) {
        LocationContent(state.copy(location = state.location.named(locale)), LocationActions(), limits = limits)
    }

    @Test fun off_modern_en() = consent("Location_Off", ui(false, false), FloveDevice.Modern, FloveLocale.En)

    @Test fun off_small_de() = consent("Location_Off", ui(false, false), FloveDevice.Small, FloveLocale.De)

    @Test fun onlyMe_modern_en() = consent("Location_OnlyMe", ui(true, false), FloveDevice.Modern, FloveLocale.En)

    @Test fun onlyMe_small_de() = consent("Location_OnlyMe", ui(true, false), FloveDevice.Small, FloveLocale.De)

    @Test fun onlyPartner_modern_en() =
        consent(
            "Location_OnlyPartner",
            ui(false, true),
            FloveDevice.Modern,
            FloveLocale.En,
        )

    @Test fun onlyPartner_small_de() =
        consent(
            "Location_OnlyPartner",
            ui(false, true),
            FloveDevice.Small,
            FloveLocale.De,
        )

    @Test fun both_modern_en() = consent("Location_Both", ui(true, true), FloveDevice.Modern, FloveLocale.En)

    @Test fun both_small_de() = consent("Location_Both", ui(true, true), FloveDevice.Small, FloveLocale.De)

    @Test fun bothEnd_modern_en() =
        consent(
            "Location_Both",
            ui(true, true),
            FloveDevice.Modern,
            FloveLocale.En,
            end = true,
        )

    @Test fun bothAll_small_de() = consent("Location_BothAll", ui(true, true), FloveDevice.TallSmall, FloveLocale.De)

    @Test fun both_small_en_large() =
        consent("Location_Both", ui(true, true), FloveDevice.Small, FloveLocale.En, scale = 1.3f)

    @Test fun always_modern_en() = consent("Location_Always", always(), FloveDevice.TallModern, FloveLocale.En)

    @Test fun alwaysAsleep_small_de() =
        consent(
            "Location_AlwaysAsleep",
            always().copy(permission = LocationPermission(LocationAccess.Precise)),
            FloveDevice.TallSmall,
            FloveLocale.De,
            limits = PhoneLimits(alwaysBlocked = true),
        )

    @Test fun onTheWay_small_de() = consent("Location_OnTheWay", onTheWay(), FloveDevice.TallSmall, FloveLocale.De)

    @Test fun alwaysUnseen_small_de() =
        consent(
            "Location_AlwaysUnseen",
            always(),
            FloveDevice.TallSmall,
            FloveLocale.De,
            limits = PhoneLimits(notificationsOff = true),
        )

    private fun LocationUiState.waits(kind: LocationWish.Kind) = copy(location = location.wishing(kind))

    @Test fun pausedOffline_small_de() =
        consent(
            "Location_PausedOffline",
            ui(true, true).waits(LocationWish.Kind.Pause),
            FloveDevice.Small,
            FloveLocale.De,
        )

    @Test fun paused_modern_en() =
        consent("Location_Paused", ui(true, true, mePaused = true), FloveDevice.Modern, FloveLocale.En)

    @Test fun paused_small_de() =
        consent("Location_Paused", ui(true, true, mePaused = true), FloveDevice.Small, FloveLocale.De)

    @Test fun denied_small_de() =
        consent(
            "Location_Denied",
            ui(true, true).copy(permission = LocationPermission()),
            FloveDevice.TallSmall,
            FloveLocale.De,
            limits = PhoneLimits(blocked = true),
        )

    @Test fun rough_modern_en() =
        consent(
            "Location_Rough",
            ui(true, true).copy(permission = LocationPermission(LocationAccess.Rough)),
            FloveDevice.TallModern,
            FloveLocale.En,
        )

    @Test fun free_modern_en() =
        consent("Location_Free", ui(false, false).copy(premium = false), FloveDevice.Modern, FloveLocale.En)

    private fun map(
        name: String,
        state: MapUiState,
        device: FloveDevice,
        locale: FloveLocale,
        status: MapStatus = MapStatus.Ready,
    ) {
        MapStatusHolder.status = status
        shoot(name, device, locale) {
            MapScreenContent(state.copy(location = state.location.named(locale)), MapActions())
        }
        MapStatusHolder.status = MapStatus.Ready
    }

    @Test fun map_modern_en() = map("Map_Both", onMap(), FloveDevice.Modern, FloveLocale.En)

    @Test fun map_small_de() = map("Map_Both", onMap(), FloveDevice.Small, FloveLocale.De)

    @Test fun mapTrip_modern_en() = map("Map_Trip", trip(), FloveDevice.Modern, FloveLocale.En)

    @Test fun mapTrip_small_de() = map("Map_Trip", trip(), FloveDevice.Small, FloveLocale.De)

    @Test fun mapLastSeen_modern_en() = map("Map_LastSeen", lastSeen(), FloveDevice.Modern, FloveLocale.En)

    @Test fun mapLastSeen_small_de() = map("Map_LastSeen", lastSeen(), FloveDevice.Small, FloveLocale.De)

    @Test fun mapTogether_modern_en() = map("Map_Together", together(), FloveDevice.Modern, FloveLocale.En)

    @Test fun mapTogether_small_de() = map("Map_Together", together(), FloveDevice.Small, FloveLocale.De)

    @Test fun mapPausedOffline_small_de() =
        map(
            "Map_PausedOffline",
            onMap(ui(true, true).waits(LocationWish.Kind.Pause)),
            FloveDevice.Small,
            FloveLocale.De,
        )

    @Test fun mapPaused_small_de() =
        map("Map_Paused", onMap(ui(true, true, partnerPaused = true)), FloveDevice.Small, FloveLocale.De)

    @Test fun mapFailed_modern_en() =
        map(
            "Map_Unavailable",
            onMap(),
            FloveDevice.Modern,
            FloveLocale.En,
            MapStatus.Failed,
        )

    @Test fun mapFailed_small_de() =
        map(
            "Map_Unavailable",
            onMap(),
            FloveDevice.Small,
            FloveLocale.De,
            MapStatus.Failed,
        )

    @Test fun placeNew_modern_en() =
        shoot("Place_New", FloveDevice.Modern, FloveLocale.En) {
            PlaceEditorContent(
                PlaceEditorUiState(true, point = HOME, suggestion = "Bergmannstraße 12", partnerName = "Deniz"),
                remember { FloveMapState(HOME, PLACE_ZOOM) },
                PlaceEditorActions(),
            )
        }

    @Test fun placeEdit_small_de() =
        shoot("Place_Edit", FloveDevice.Small, FloveLocale.De) {
            PlaceEditorContent(
                PlaceEditorUiState(true, true, "Zuhause", point = HOME, radiusM = 300, partnerName = "Deniz"),
                remember { FloveMapState(HOME, PLACE_ZOOM) },
                PlaceEditorActions(),
            )
        }

    @Test fun explainer_modern_en() = explainer(FloveDevice.Modern, FloveLocale.En)

    @Test fun explainer_small_de() = explainer(FloveDevice.Small, FloveLocale.De)

    private fun explainer(
        device: FloveDevice,
        locale: FloveLocale,
    ) = sheet("Places_Permission", device, locale) { PlacesPermissionContent("Deniz", {}, {}) }

    private fun sheet(
        name: String,
        device: FloveDevice,
        locale: FloveLocale,
        scale: Float = 1f,
        content: @Composable () -> Unit,
    ) = shoot(name, device, locale, scale = scale) {
        Box(Modifier.fillMaxSize(), Alignment.BottomCenter) {
            FloveSheetSurface(accent = FloveTheme.colors.sky) { content() }
        }
    }

    @Test fun alwaysSheet_modern_en() =
        sheet("Always_Sheet", FloveDevice.Modern, FloveLocale.En) { AlwaysContent("Deniz", true, {}, {}) }

    @Test fun alwaysSheet_small_de() =
        sheet("Always_Sheet", FloveDevice.Small, FloveLocale.De) { AlwaysContent("Deniz", true, {}, {}) }

    @Test fun tripSheet_modern_en() =
        sheet("Trip_Sheet", FloveDevice.Modern, FloveLocale.En) {
            TripContent("Deniz", partnerKnown = true, after = ShareMode.Always, {}, {})
        }

    @Test fun tripSheet_small_de() =
        sheet("Trip_Sheet", FloveDevice.Small, FloveLocale.De) {
            TripContent("Deniz", partnerKnown = false, after = ShareMode.Live, {}, {})
        }

    @Test fun placeNowhere_small_de() =
        shoot("Place_Nowhere", FloveDevice.Small, FloveLocale.De) {
            PlaceEditorContent(PlaceEditorUiState(true), remember { FloveMapState() }, PlaceEditorActions())
        }

    /** L1: the buttons stay in reach with a large font. */
    @Test fun tripSheet_small_de_large() =
        sheet("Trip_Sheet", FloveDevice.Small, FloveLocale.De, scale = 1.3f) {
            TripContent("Deniz", partnerKnown = false, after = null, {}, {})
        }

    /** The map's status for the shot that shows it missing. */
    private object MapStatusHolder {
        var status = MapStatus.Ready
    }

    private companion object {
        val NOW: Instant = Instant.parse("2026-12-20T10:30:00Z")
        val HOME = GeoPoint(52.4893, 13.3953)
        val WORK = GeoPoint(52.5208, 13.4094)
        const val PLACE_ZOOM = 13.9
        val PEOPLE = GamePeople("me", "partner", "Ada", "Deniz")
        val PLACES =
            listOf(
                Place("home", "Home", PlaceIcon.Home.id, HOME.lat, HOME.lng, 200),
                Place("work", "Work", PlaceIcon.Work.id, WORK.lat, WORK.lng, 300),
            )

        fun ui(
            me: Boolean,
            partner: Boolean,
            mePaused: Boolean = false,
            partnerPaused: Boolean = false,
        ) = LocationUiState(
            loaded = true,
            premium = true,
            location =
                LocationState(
                    active = me && partner && !mePaused && !partnerPaused,
                    asked = partner && !me,
                    me = LocationSide(me, paused = mePaused, askedAt = NOW - Duration.ofHours(2)),
                    partner = LocationSide(partner, paused = partnerPaused),
                    places = if (me && partner) PLACES else emptyList(),
                ),
            people = PEOPLE,
            permission = LocationPermission(LocationAccess.Precise, always = true),
            now = NOW,
        )

        fun onMap(ui: LocationUiState = ui(true, true)): MapUiState {
            val here = SharedPosition(HOME.lat, HOME.lng, 12.6f, 81, NOW - Duration.ofSeconds(20))
            val there = SharedPosition(WORK.lat, WORK.lng, 15.6f, 64, NOW - Duration.ofMinutes(2))
            val base = ui.location
            val shown = base.active
            return MapUiState(
                true,
                base.copy(
                    me = base.me.copy(position = here.takeIf { shown }),
                    partner =
                        base.partner.copy(
                            position = there.takeIf { shown },
                            atPlace = AtPlace("work", NOW - Duration.ofHours(1)),
                        ),
                ),
                PEOPLE,
                ui.permission,
                NOW,
            )
        }

        /** I share always, my partner while their app is open. */
        fun always(): LocationUiState =
            ui(true, true).let { ui ->
                ui.copy(location = ui.location.copy(me = ui.location.me.copy(mode = ShareMode.Always)))
            }

        fun onTheWay(): LocationUiState = always().copy(location = trip().location)

        /** My partner's app has been closed for a while: the last spot, when that was, and what brings the next. */
        fun lastSeen(): MapUiState = partnerAt(SharedPosition(WORK.lat, WORK.lng, 15.6f, 64, NOW - Duration.ofHours(3)))

        fun together(): MapUiState =
            partnerAt(SharedPosition(HOME.lat + 0.0002, HOME.lng, 12.6f, 64, NOW - Duration.ofSeconds(30)))

        private fun partnerAt(position: SharedPosition): MapUiState {
            val base = onMap()
            val partner = base.location.partner.copy(position = position, atPlace = null)
            return base.copy(location = base.location.copy(partner = partner))
        }

        fun trip(): MapUiState {
            val base = onMap()
            val until = NOW + Duration.ofMinutes(95)
            return base.copy(
                location =
                    base.location.copy(
                        me =
                            base.location.me.copy(
                                mode = ShareMode.OnMyWay,
                                modeAfter = ShareMode.Always,
                                tripUntil = until,
                            ),
                        partner = base.location.partner.copy(atPlace = null),
                    ),
            )
        }
    }
}
