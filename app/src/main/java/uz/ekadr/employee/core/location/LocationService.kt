package uz.ekadr.employee.core.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.Looper
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.suspendCancellableCoroutine
import uz.ekadr.employee.core.l10n.L
import uz.ekadr.employee.core.util.PermissionBridge
import uz.ekadr.employee.data.model.Office
import uz.ekadr.employee.data.repo.LocationFix
import java.time.Instant
import kotlin.coroutines.resume
import kotlin.math.abs

/** Location permission state (the iOS `CLAuthorizationStatus` subset the app reacts to). */
enum class LocationAuthorization { notDetermined, denied, authorized }

/**
 * One-shot location for attendance actions only. There is no continuous / background tracking:
 * updates are started for a single fix and stopped right after.
 */
interface LocationProviding {
    val authorization: LocationAuthorization
    /** Asks for "While Using" permission if not decided yet; returns the resulting status. */
    suspend fun requestPermission(): LocationAuthorization
    /** One fix, waiting up to `timeout` seconds for accuracy ≤ `desiredAccuracy`; returns the best fix seen. */
    suspend fun currentFix(desiredAccuracy: Double, timeout: Double): LocationFix
}

class LocationError(val kind: Kind) : Exception(kind.name) {
    enum class Kind { permissionDenied, servicesDisabled, unavailable }

    override val message: String
        get() = when (kind) {
            Kind.permissionDenied -> L("location.error.denied")
            Kind.servicesDisabled -> L("location.error.disabled")
            Kind.unavailable -> L("location.error.unavailable")
        }
}

class LocationService(private val context: Context) : LocationProviding {
    private val client = LocationServices.getFusedLocationProviderClient(context)

    private fun granted(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    override val authorization: LocationAuthorization
        get() = when {
            granted() -> LocationAuthorization.authorized
            PermissionBridge.wasAsked(context, Manifest.permission.ACCESS_FINE_LOCATION) -> LocationAuthorization.denied
            else -> LocationAuthorization.notDetermined
        }

    override suspend fun requestPermission(): LocationAuthorization {
        if (authorization != LocationAuthorization.notDetermined) return authorization
        val ok = PermissionBridge.request(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        return if (ok[Manifest.permission.ACCESS_FINE_LOCATION] == true) LocationAuthorization.authorized else LocationAuthorization.denied
    }

    @SuppressLint("MissingPermission")
    override suspend fun currentFix(desiredAccuracy: Double, timeout: Double): LocationFix {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val enabled = if (Build.VERSION.SDK_INT >= 28) lm.isLocationEnabled
        else lm.isProviderEnabled(LocationManager.GPS_PROVIDER) || lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
        if (!enabled) throw LocationError(LocationError.Kind.servicesDisabled)
        when (authorization) {
            LocationAuthorization.denied -> {
                // Android may still show the dialog once more ("Ask every time") — try before giving up.
                val ok = PermissionBridge.request(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                if (ok[Manifest.permission.ACCESS_FINE_LOCATION] != true) throw LocationError(LocationError.Kind.permissionDenied)
            }
            LocationAuthorization.notDetermined ->
                if (requestPermission() != LocationAuthorization.authorized) throw LocationError(LocationError.Kind.permissionDenied)
            LocationAuthorization.authorized -> Unit
        }

        var best: Location? = null
        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 1000L).setMinUpdateIntervalMillis(500L).build()
        return coroutineScope {
            suspendCancellableCoroutine { cont: CancellableContinuation<LocationFix> ->
                lateinit var callback: LocationCallback
                fun finish() {
                    client.removeLocationUpdates(callback)
                    if (!cont.isActive) return
                    val l = best
                    if (l != null) cont.resume(l.toFix())
                    else cont.resumeWith(Result.failure(LocationError(LocationError.Kind.unavailable)))
                }
                callback = object : LocationCallback() {
                    override fun onLocationResult(result: LocationResult) {
                        for (l in result.locations) {
                            val age = abs(System.currentTimeMillis() - l.time) / 1000.0
                            if (!l.hasAccuracy() || age > 30) continue
                            if (best == null || l.accuracy < best!!.accuracy) best = l
                        }
                        val b = best
                        if (b != null && b.accuracy <= desiredAccuracy) finish()
                    }
                }
                client.requestLocationUpdates(request, callback, Looper.getMainLooper())
                val timer = launch {
                    delay((timeout * 1000).toLong())
                    finish()
                }
                cont.invokeOnCancellation { client.removeLocationUpdates(callback); timer.cancel() }
            }
        }
    }

    private fun Location.toFix(): LocationFix {
        val mock = if (Build.VERSION.SDK_INT >= 31) isMock else @Suppress("DEPRECATION") isFromMockProvider
        return LocationFix(latitude, longitude, accuracy.toDouble(), Instant.ofEpochMilli(time), mock)
    }
}

/** Geofence math shared by the client pre-check and the demo "server". */
object Geofence {
    /** Great-circle distance in metres. */
    fun distance(fix: LocationFix, office: Office): Double {
        val out = FloatArray(1)
        Location.distanceBetween(fix.latitude, fix.longitude, office.latitude, office.longitude, out)
        return out[0].toDouble()
    }

    /**
     * Nearest active office whose geofence contains the fix. Accuracy is judged separately against the
     * policy threshold (`max_accuracy_m`) before this is called.
     */
    fun matchingOffice(fix: LocationFix, offices: List<Office>): Pair<Office, Double>? =
        offices.filter { it.active }.map { it to distance(fix, it) }.filter { it.second <= it.first.radiusM }.minByOrNull { it.second }

    fun nearest(fix: LocationFix, offices: List<Office>): Pair<Office, Double>? =
        offices.filter { it.active }.map { it to distance(fix, it) }.minByOrNull { it.second }
}
