package bd.edu.ulab.mms.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.location.LocationRequest
import android.os.Build
import android.os.CancellationSignal
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import kotlin.coroutines.resume
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

fun has(context: Context, permission: String) = ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

/** Near enough to stop looking, in metres. */
private const val EXACT = 35f

/**
 * Where the phone is, or null when it won't say in time (the live code would run out). Every source is asked for its best at once:
 * indoors one of them often knows nothing, or only the neighbourhood.
 */
suspend fun locate(context: Context): Location? {
    if (!has(context, Manifest.permission.ACCESS_FINE_LOCATION) && !has(context, Manifest.permission.ACCESS_COARSE_LOCATION)) return null
    val manager = context.getSystemService(LocationManager::class.java)
    val on = manager.getProviders(true).filter { it == LocationManager.GPS_PROVIDER || it == LocationManager.NETWORK_PROVIDER || (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && it == LocationManager.FUSED_PROVIDER) }
    var best: Location? = null
    withTimeoutOrNull(8_000) {
        channelFlow { on.forEach { launch { send(ask(context, manager, it)) } } }.filterNotNull().takeWhile { at ->
            if (best.let { it == null || at.accuracy < it.accuracy }) best = at
            at.accuracy > EXACT
        }.collect()
    }
    return best
}

@SuppressLint("MissingPermission")
private suspend fun ask(context: Context, manager: LocationManager, provider: String): Location? = suspendCancellableCoroutine { next ->
    val cancel = CancellationSignal()
    next.invokeOnCancellation { cancel.cancel() }
    val done = { at: Location? -> if (next.isActive) next.resume(at) }
    try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            // Without this it saves power and leaves GPS off.
            val exactly = LocationRequest.Builder(0).setQuality(LocationRequest.QUALITY_HIGH_ACCURACY).setDurationMillis(8_000).build()
            manager.getCurrentLocation(provider, exactly, cancel, ContextCompat.getMainExecutor(context)) { done(it) }
        } else LocationManagerCompat.getCurrentLocation(manager, provider, cancel, ContextCompat.getMainExecutor(context)) { done(it) }
    } catch (_: SecurityException) {
        done(null)
    }
}
