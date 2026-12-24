package com.hypergrapher.flove.core.location

import android.Manifest.permission.ACCESS_BACKGROUND_LOCATION
import android.Manifest.permission.ACCESS_COARSE_LOCATION
import android.Manifest.permission.ACCESS_FINE_LOCATION
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.location.Address
import android.location.Geocoder
import android.os.BatteryManager
import android.os.Build
import android.os.Looper
import android.os.PowerManager
import androidx.core.content.ContextCompat
import com.google.android.gms.location.CurrentLocationRequest
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import com.hypergrapher.flove.core.common.FloveLog
import com.hypergrapher.flove.core.model.location.GeoPoint
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

/** Enough to send one reading; the lock ends by itself. */
internal const val SEND_MS = 15_000L

/** Keeps the processor on only until the collector is done with a reading, sent or dropped (review M20 M4). */
internal fun <T> Flow<T>.keepingAwake(lock: PowerManager.WakeLock?): Flow<T> =
    if (lock == null) {
        this
    } else {
        flow {
            collect { reading ->
                lock.acquire(SEND_MS)
                try {
                    emit(reading)
                } finally {
                    if (lock.isHeld) lock.release()
                }
            }
        }
    }

/** [DeviceLocation] with the fused provider of Play services. */
@Singleton
@SuppressLint("MissingPermission") // every call checks `permission` first and catches a permission taken away meanwhile
class PlayDeviceLocation
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) : DeviceLocation {
        private val client by lazy { LocationServices.getFusedLocationProviderClient(context) }
        private val state = MutableStateFlow(read())
        override val permission: StateFlow<LocationPermission> = state

        override fun recheck() {
            state.value = read()
        }

        private fun read(): LocationPermission {
            fun granted(name: String) = ContextCompat.checkSelfPermission(context, name) == PERMISSION_GRANTED
            val access =
                when {
                    granted(ACCESS_FINE_LOCATION) -> LocationAccess.Precise
                    granted(ACCESS_COARSE_LOCATION) -> LocationAccess.Rough
                    else -> LocationAccess.None
                }
            val always =
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    granted(ACCESS_BACKGROUND_LOCATION)
                } else {
                    access != LocationAccess.None
                }
            return LocationPermission(access, always)
        }

        override fun fixes(request: FixRequest): Flow<DeviceFix> {
            recheck()
            if (state.value.access == LocationAccess.None) return emptyFlow()
            val awake =
                context
                    .getSystemService(PowerManager::class.java)
                    ?.takeIf { request.background }
                    ?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "flove:position")
                    ?.apply { setReferenceCounted(false) }
            return callbackFlow {
                val callback =
                    object : LocationCallback() {
                        override fun onLocationResult(result: LocationResult) {
                            awake?.acquire(SEND_MS)
                            result.lastLocation?.let {
                                trySend(DeviceFix(GeoPoint(it.latitude, it.longitude), it.accuracy))
                            }
                        }
                    }
                val priority =
                    if (request.exact) Priority.PRIORITY_HIGH_ACCURACY else Priority.PRIORITY_BALANCED_POWER_ACCURACY
                val wanted =
                    LocationRequest
                        .Builder(priority, request.everyMs)
                        .setMinUpdateIntervalMillis(request.everyMs / 2)
                        .build()
                try {
                    client.requestLocationUpdates(wanted, callback, Looper.getMainLooper())
                } catch (e: SecurityException) {
                    FloveLog.w(TAG, "no permission: ${e.javaClass.simpleName}")
                    close()
                }
                awaitClose { client.removeLocationUpdates(callback) }
            }.keepingAwake(awake)
        }

        override suspend fun current(): DeviceFix? {
            recheck()
            if (state.value.access == LocationAccess.None) return null
            val request =
                CurrentLocationRequest
                    .Builder()
                    .setPriority(Priority.PRIORITY_HIGH_ACCURACY)
                    .setMaxUpdateAgeMillis(FRESH_MS)
                    .build()
            return withTimeoutOrNull(WAIT_MS) {
                suspendCancellableCoroutine { next ->
                    val cancel = CancellationTokenSource()
                    next.invokeOnCancellation { cancel.cancel() }
                    try {
                        client.getCurrentLocation(request, cancel.token).addOnCompleteListener { task ->
                            val found = if (task.isSuccessful) task.result else null
                            if (next.isActive) {
                                next.resume(found?.let { DeviceFix(GeoPoint(it.latitude, it.longitude), it.accuracy) })
                            }
                        }
                    } catch (_: SecurityException) {
                        next.resume(null)
                    }
                }
            }
        }

        override fun battery(): Int? =
            context
                .getSystemService(BatteryManager::class.java)
                ?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
                ?.takeIf { it in 0..FULL }

        override suspend fun nameOf(point: GeoPoint): String? {
            if (!Geocoder.isPresent()) return null
            val geocoder = Geocoder(context, Locale.getDefault())
            val found =
                withTimeoutOrNull(NAME_WAIT_MS) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        suspendCancellableCoroutine { next ->
                            geocoder.getFromLocation(
                                point.lat,
                                point.lng,
                                1,
                                object : Geocoder.GeocodeListener {
                                    override fun onGeocode(addresses: MutableList<Address>) {
                                        if (next.isActive) next.resume(addresses.firstOrNull())
                                    }

                                    override fun onError(errorMessage: String?) {
                                        if (next.isActive) next.resume(null)
                                    }
                                },
                            )
                        }
                    } else {
                        withContext(Dispatchers.IO) { blockingName(geocoder, point) }
                    }
                }
            return found?.let(::shortName)
        }

        @Suppress("DEPRECATION") // the listener version is Android 13 and later
        private fun blockingName(
            geocoder: Geocoder,
            point: GeoPoint,
        ): Address? =
            try {
                geocoder.getFromLocation(point.lat, point.lng, 1)?.firstOrNull()
            } catch (_: IOException) {
                null
            }

        /** The street with its number, or the part of town, or the town. */
        private fun shortName(address: Address): String? {
            val street = listOfNotNull(address.thoroughfare, address.subThoroughfare).joinToString(" ")
            return street.ifBlank { null } ?: address.subLocality ?: address.locality
        }

        private companion object {
            const val TAG = "location"

            const val FRESH_MS = 30_000L
            const val WAIT_MS = 12_000L
            const val NAME_WAIT_MS = 5_000L
            const val FULL = 100
        }
    }
