package com.example.util

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.model.AppThemeMode
import com.example.ui.theme.LocalBaristamaConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Socket

enum class NetworkQuality {
    ONLINE,
    LAGGING,
    OFFLINE
}

data class NetworkStatus(
    val quality: NetworkQuality = NetworkQuality.ONLINE,
    val latencyMs: Long? = null,
    val transportLabel: String = "",
    val isChecking: Boolean = false
)

private const val PROBE_HOST = "firestore.googleapis.com"
private const val PROBE_PORT = 443
private const val FALLBACK_PROBE_HOST = "8.8.8.8"
private const val FALLBACK_PROBE_PORT = 53
private const val PROBE_TIMEOUT_MS = 1800
private const val LAG_THRESHOLD_MS = 850L

private data class NetworkSnapshotInfo(
    val hasInternet: Boolean,
    val isValidated: Boolean,
    val downstreamKbps: Int,
    val transportLabel: String
)

private fun extractNetworkInfo(caps: NetworkCapabilities?): NetworkSnapshotInfo {
    if (caps == null) {
        return NetworkSnapshotInfo(
            hasInternet = false,
            isValidated = false,
            downstreamKbps = 0,
            transportLabel = "Tidak ada jaringan"
        )
    }
    val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    val isValidated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    val downstreamKbps = caps.linkDownstreamBandwidthKbps
    val transport = when {
        caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
        caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Data Seluler"
        caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
        else -> "Jaringan"
    }
    return NetworkSnapshotInfo(
        hasInternet = hasInternet,
        isValidated = isValidated,
        downstreamKbps = downstreamKbps,
        transportLabel = if (hasInternet) transport else "Tidak ada jaringan"
    )
}

private fun readActiveNetworkInfo(cm: ConnectivityManager): NetworkSnapshotInfo {
    val activeNetwork = cm.activeNetwork ?: return extractNetworkInfo(null)
    val caps = cm.getNetworkCapabilities(activeNetwork)
    return extractNetworkInfo(caps)
}

private suspend fun measureTcpLatencyMs(
    cm: ConnectivityManager,
    host: String = PROBE_HOST,
    port: Int = PROBE_PORT
): Long? = withContext(Dispatchers.IO) {
    val start = System.currentTimeMillis()
    runCatching {
        val activeNet = cm.activeNetwork
        val socket = activeNet?.socketFactory?.createSocket() ?: Socket()
        socket.use { s ->
            s.connect(InetSocketAddress(host, port), PROBE_TIMEOUT_MS)
        }
        (System.currentTimeMillis() - start).coerceAtLeast(1L)
    }.getOrNull()
}

private suspend fun evaluateCurrentNetworkStatus(cm: ConnectivityManager): NetworkStatus {
    val info = readActiveNetworkInfo(cm)
    if (!info.hasInternet) {
        return NetworkStatus(
            quality = NetworkQuality.OFFLINE,
            latencyMs = null,
            transportLabel = "Tidak ada jaringan"
        )
    }

    val primaryLatency = measureTcpLatencyMs(cm, PROBE_HOST, PROBE_PORT)
    if (primaryLatency == null) {
        // Double-check reachability on DNS port to separate "connected to Wi-Fi without internet" from "lagging"
        val fallbackLatency = measureTcpLatencyMs(cm, FALLBACK_PROBE_HOST, FALLBACK_PROBE_PORT)
        val quality = if (fallbackLatency == null && !info.isValidated) {
            NetworkQuality.OFFLINE
        } else {
            NetworkQuality.LAGGING
        }
        return NetworkStatus(
            quality = quality,
            latencyMs = fallbackLatency,
            transportLabel = info.transportLabel
        )
    }

    val quality = when {
        !info.isValidated -> NetworkQuality.LAGGING
        primaryLatency >= LAG_THRESHOLD_MS -> NetworkQuality.LAGGING
        info.downstreamKbps in 1..900 -> NetworkQuality.LAGGING
        else -> NetworkQuality.ONLINE
    }

    return NetworkStatus(
        quality = quality,
        latencyMs = primaryLatency,
        transportLabel = info.transportLabel
    )
}

@Composable
fun rememberNetworkStatus(): Pair<NetworkStatus, () -> Unit> {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val cm = remember(context) {
        context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    }

    var status by remember {
        val info = readActiveNetworkInfo(cm)
        val initialQuality = when {
            !info.hasInternet -> NetworkQuality.OFFLINE
            !info.isValidated -> NetworkQuality.LAGGING
            else -> NetworkQuality.ONLINE
        }
        mutableStateOf(
            NetworkStatus(
                quality = initialQuality,
                transportLabel = info.transportLabel
            )
        )
    }

    // Conflated channel safely receives ConnectivityManager Binder callbacks from any thread without dropping updates
    val probeRequests = remember { Channel<Unit>(Channel.CONFLATED) }

    DisposableEffect(cm, lifecycleOwner) {
        val defaultCallback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                probeRequests.trySend(Unit)
            }

            override fun onLost(network: Network) {
                probeRequests.trySend(Unit)
            }

            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                val info = extractNetworkInfo(networkCapabilities)
                if (!info.hasInternet) {
                    status = NetworkStatus(
                        quality = NetworkQuality.OFFLINE,
                        latencyMs = null,
                        transportLabel = info.transportLabel,
                        isChecking = false
                    )
                }
                probeRequests.trySend(Unit)
            }

            override fun onUnavailable() {
                status = NetworkStatus(
                    quality = NetworkQuality.OFFLINE,
                    latencyMs = null,
                    transportLabel = "Tidak ada jaringan",
                    isChecking = false
                )
                probeRequests.trySend(Unit)
            }
        }

        // Prefer registerDefaultNetworkCallback (API 24+) so active network switches/losses trigger instantaneously
        val registeredDefault = runCatching {
            cm.registerDefaultNetworkCallback(defaultCallback)
            true
        }.getOrDefault(false)

        if (!registeredDefault) {
            val request = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            runCatching { cm.registerNetworkCallback(request, defaultCallback) }
        }

        val lifecycleObserver = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME || event == Lifecycle.Event.ON_START) {
                probeRequests.trySend(Unit)
            }
        }
        lifecycleOwner.lifecycle.addObserver(lifecycleObserver)

        // Trigger initial probe right away
        probeRequests.trySend(Unit)

        onDispose {
            runCatching { cm.unregisterNetworkCallback(defaultCallback) }
            lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
        }
    }

    // Immediate reactive probe loop whenever connectivity events or manual tap arrive
    LaunchedEffect(probeRequests) {
        for (signal in probeRequests) {
            val quickInfo = readActiveNetworkInfo(cm)
            if (!quickInfo.hasInternet) {
                val offlineStatus = NetworkStatus(
                    quality = NetworkQuality.OFFLINE,
                    latencyMs = null,
                    transportLabel = "Tidak ada jaringan",
                    isChecking = false
                )
                if (status != offlineStatus) status = offlineStatus
            } else {
                val checkingStatus = status.copy(
                    transportLabel = quickInfo.transportLabel,
                    isChecking = true
                )
                if (status != checkingStatus) status = checkingStatus
                val evaluated = evaluateCurrentNetworkStatus(cm).copy(latencyMs = null, isChecking = false)
                if (status != evaluated) status = evaluated
            }
        }
    }

    // Automatic background health check every 6s (NetworkCallback already handles instant transitions)
    LaunchedEffect(cm) {
        while (true) {
            delay(6_000L)
            val evaluated = evaluateCurrentNetworkStatus(cm).copy(latencyMs = null, isChecking = false)
            if (status != evaluated) {
                status = evaluated
            }
        }
    }

    return status to { probeRequests.trySend(Unit) }
}

@Composable
fun NetworkStatusBanner(
    status: NetworkStatus,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier
) {
    val config = LocalBaristamaConfig.current
    val isDark = when (AppThemeMode.fromKey(config.themeMode)) {
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
    }

    val targetBg = when (status.quality) {
        NetworkQuality.ONLINE -> if (isDark) Color(0xFF122C1D) else Color(0xFFDCFCE7)
        NetworkQuality.LAGGING -> if (isDark) Color(0xFF332206) else Color(0xFFFEF3C7)
        NetworkQuality.OFFLINE -> if (isDark) Color(0xFF3A1010) else Color(0xFFFEE2E2)
    }
    val targetBorder = when (status.quality) {
        NetworkQuality.ONLINE -> Color(0xFF16A34A)
        NetworkQuality.LAGGING -> Color(0xFFD97706)
        NetworkQuality.OFFLINE -> Color(0xFFDC2626)
    }
    val targetText = when (status.quality) {
        NetworkQuality.ONLINE -> if (isDark) Color(0xFF86EFAC) else Color(0xFF166534)
        NetworkQuality.LAGGING -> if (isDark) Color(0xFFFCD34D) else Color(0xFF92400E)
        NetworkQuality.OFFLINE -> if (isDark) Color(0xFFFCA5A5) else Color(0xFF991B1B)
    }
    val dotColor = when (status.quality) {
        NetworkQuality.ONLINE -> Color(0xFF22C55E)
        NetworkQuality.LAGGING -> Color(0xFFF59E0B)
        NetworkQuality.OFFLINE -> Color(0xFFEF4444)
    }

    val bgColor by animateColorAsState(targetBg, animationSpec = spring(), label = "net_bg")
    val borderColor by animateColorAsState(targetBorder, animationSpec = spring(), label = "net_border")
    val fgColor by animateColorAsState(targetText, animationSpec = spring(), label = "net_fg")

    val shouldAnimatePulse = status.quality != NetworkQuality.ONLINE || status.isChecking
    val dotAlpha = if (shouldAnimatePulse) {
        val pulseTransition = rememberInfiniteTransition(label = "net_dot_pulse")
        val animAlpha by pulseTransition.animateFloat(
            initialValue = 1f,
            targetValue = 0.3f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = if (status.quality == NetworkQuality.OFFLINE) 650 else 1000),
                repeatMode = RepeatMode.Reverse
            ),
            label = "net_dot_alpha"
        )
        animAlpha
    } else {
        1f
    }

    val shouldSpinSync = status.isChecking || status.quality == NetworkQuality.LAGGING
    val syncRotation = if (shouldSpinSync) {
        val syncSpinTransition = rememberInfiniteTransition(label = "net_sync_spin")
        val animRot by syncSpinTransition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "net_sync_rotation"
        )
        animRot
    } else {
        0f
    }

    val titleText = when (status.quality) {
        NetworkQuality.ONLINE -> buildString {
            append("Online • Terhubung ke Internet")
            if (status.transportLabel.isNotBlank()) append(" (${status.transportLabel})")
        }
        NetworkQuality.LAGGING -> "Jaringan Lag • Koneksi Internet Melambat"
        NetworkQuality.OFFLINE -> "Offline • Tidak Terhubung Internet"
    }

    val subtitleText = when (status.quality) {
        NetworkQuality.ONLINE -> "Sinkronisasi data cloud aktif secara otomatis"
        NetworkQuality.LAGGING -> "Koneksi melambat • Terus menyinkronkan data ke server"
        NetworkQuality.OFFLINE -> "Aktifkan Wi-Fi / Data Seluler HP agar akun & data Baristama terhubung online."
    }

    val icon = when (status.quality) {
        NetworkQuality.ONLINE -> Icons.Rounded.CloudDone
        NetworkQuality.LAGGING -> Icons.Rounded.WarningAmber
        NetworkQuality.OFFLINE -> Icons.Rounded.CloudOff
    }

    Surface(
        color = bgColor,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, borderColor.copy(alpha = 0.5f)),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onRefresh)
            .animateContentSize(spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow))
            .testTag("network_status_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .alpha(dotAlpha)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Icon(
                imageVector = icon,
                contentDescription = titleText,
                tint = fgColor,
                modifier = Modifier.size(18.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = titleText,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = fgColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitleText,
                    style = MaterialTheme.typography.labelSmall,
                    color = fgColor.copy(alpha = 0.88f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(2.dp))
            Icon(
                imageVector = Icons.Rounded.Sync,
                contentDescription = "Sinkronisasi koneksi internet",
                tint = fgColor,
                modifier = Modifier
                    .size(19.dp)
                    .rotate(if (status.quality == NetworkQuality.OFFLINE && !status.isChecking) 0f else syncRotation)
            )
        }
    }
}
