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
import androidx.compose.runtime.mutableIntStateOf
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
import com.example.data.model.AppThemeMode
import com.example.ui.theme.LocalBaristamaConfig
import kotlinx.coroutines.Dispatchers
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
private const val PROBE_TIMEOUT_MS = 2600
private const val LAG_THRESHOLD_MS = 950L

private fun readActiveNetworkInfo(cm: ConnectivityManager): Triple<Boolean, Boolean, Pair<Int, String>> {
    val activeNetwork = cm.activeNetwork ?: return Triple(false, false, 0 to "")
    val caps = cm.getNetworkCapabilities(activeNetwork) ?: return Triple(false, false, 0 to "")
    val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    val isValidated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    val downstreamKbps = caps.linkDownstreamBandwidthKbps
    val transport = when {
        caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
        caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Data Seluler"
        caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
        else -> "Jaringan"
    }
    return Triple(hasInternet, isValidated, downstreamKbps to transport)
}

private suspend fun measureTcpLatencyMs(cm: ConnectivityManager): Long? = withContext(Dispatchers.IO) {
    val start = System.currentTimeMillis()
    runCatching {
        val activeNet = cm.activeNetwork
        val socket = activeNet?.socketFactory?.createSocket() ?: Socket()
        socket.use { s ->
            s.connect(InetSocketAddress(PROBE_HOST, PROBE_PORT), PROBE_TIMEOUT_MS)
        }
        (System.currentTimeMillis() - start).coerceAtLeast(1L)
    }.getOrNull()
}

private suspend fun evaluateCurrentNetworkStatus(cm: ConnectivityManager): NetworkStatus {
    val (hasInternet, isValidated, extra) = readActiveNetworkInfo(cm)
    val (downstreamKbps, transport) = extra
    if (!hasInternet) {
        return NetworkStatus(
            quality = NetworkQuality.OFFLINE,
            latencyMs = null,
            transportLabel = "Tidak ada jaringan"
        )
    }

    val latency = measureTcpLatencyMs(cm)
    val quality = when {
        latency == null -> NetworkQuality.LAGGING
        !isValidated -> NetworkQuality.LAGGING
        latency >= LAG_THRESHOLD_MS -> NetworkQuality.LAGGING
        downstreamKbps in 1..900 -> NetworkQuality.LAGGING
        else -> NetworkQuality.ONLINE
    }

    return NetworkStatus(
        quality = quality,
        latencyMs = latency,
        transportLabel = transport
    )
}

@Composable
fun rememberNetworkStatus(): Pair<NetworkStatus, () -> Unit> {
    val context = LocalContext.current
    val cm = remember(context) {
        context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    }

    var status by remember {
        val (hasInternet, isValidated, extra) = readActiveNetworkInfo(cm)
        val initialQuality = when {
            !hasInternet -> NetworkQuality.OFFLINE
            !isValidated -> NetworkQuality.LAGGING
            else -> NetworkQuality.ONLINE
        }
        mutableStateOf(
            NetworkStatus(
                quality = initialQuality,
                transportLabel = extra.second
            )
        )
    }
    var refreshTrigger by remember { mutableIntStateOf(0) }

    DisposableEffect(cm) {
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                refreshTrigger++
            }

            override fun onLost(network: Network) {
                refreshTrigger++
            }

            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                refreshTrigger++
            }

            override fun onUnavailable() {
                refreshTrigger++
            }
        }
        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        runCatching { cm.registerNetworkCallback(request, callback) }
        onDispose {
            runCatching { cm.unregisterNetworkCallback(callback) }
        }
    }

    LaunchedEffect(refreshTrigger) {
        status = status.copy(isChecking = true)
        status = evaluateCurrentNetworkStatus(cm).copy(isChecking = false)
    }

    LaunchedEffect(Unit) {
        while (true) {
            delay(12_000L)
            status = evaluateCurrentNetworkStatus(cm)
        }
    }

    return status to { refreshTrigger++ }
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

    val pulseTransition = rememberInfiniteTransition(label = "net_dot_pulse")
    val dotAlpha by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = if (status.quality == NetworkQuality.ONLINE) 0.55f else 0.3f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (status.quality == NetworkQuality.OFFLINE) 650 else 1100),
            repeatMode = RepeatMode.Reverse
        ),
        label = "net_dot_alpha"
    )

    val syncSpinTransition = rememberInfiniteTransition(label = "net_sync_spin")
    val syncRotation by syncSpinTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "net_sync_rotation"
    )

    val titleText = when (status.quality) {
        NetworkQuality.ONLINE -> buildString {
            append("Online • Terhubung ke Internet")
            if (status.transportLabel.isNotBlank()) append(" (${status.transportLabel})")
        }
        NetworkQuality.LAGGING -> "Jaringan Lag • Koneksi Internet Melambat"
        NetworkQuality.OFFLINE -> "Offline • Tidak Terhubung Internet"
    }

    val subtitleText = when (status.quality) {
        NetworkQuality.ONLINE -> "Sinkronisasi data cloud aktif secara berkala"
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
