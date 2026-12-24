package com.hypergrapher.flove.core.location

import com.hypergrapher.flove.core.data.LocationListener
import com.hypergrapher.flove.core.data.LocationSendLater
import com.hypergrapher.flove.core.data.SignOutHook
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

@Module
@InstallIn(SingletonComponent::class)
abstract class LocationModule {
    @Binds
    abstract fun device(impl: PlayDeviceLocation): DeviceLocation

    @Binds
    abstract fun trip(impl: ServiceTripControl): TripControl

    @Binds
    abstract fun sendLater(impl: WorkLocationSendLater): LocationSendLater

    @Binds
    abstract fun placeEvents(impl: WorkPlaceEvents): PlaceEvents

    @Binds
    abstract fun geofences(impl: PlayGeofences): Geofences

    @Binds
    @IntoSet
    abstract fun listener(impl: PlacesWatch): LocationListener

    @Binds
    @IntoSet
    abstract fun sharing(impl: SharingWatch): LocationListener

    @Binds
    @IntoSet
    abstract fun sharingGone(impl: SharingWatch): SignOutHook

    @Binds
    @IntoSet
    abstract fun placesGone(impl: PlacesWatch): SignOutHook
}
