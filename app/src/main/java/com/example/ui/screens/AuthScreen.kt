package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Login
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import coil.compose.AsyncImage
import com.example.R
import com.example.data.firebase.BaristamaRepository
import com.example.data.firebase.MemberLoginOutcome
import com.example.data.firebase.OnlineMemberSession
import com.example.data.firebase.attemptAutoSignIn
import com.example.data.firebase.onGoogleSignInClicked
import com.example.data.local.LocalPortalCache
import com.example.data.model.BaristamaAppConfig
import com.example.ui.components.BaristamaEmblem
import com.example.ui.components.DeleteConfirmDialog
import com.example.ui.components.decodePhotoModel
import com.example.ui.theme.LocalBaristamaConfig
import com.example.ui.theme.ScoutGold
import com.example.ui.theme.ScoutGoldContainer
import com.example.ui.theme.ScoutOnGoldContainer
import com.example.ui.theme.StatusHadir
import com.example.ui.theme.StatusHadirContainer
import com.example.util.ExportUtils
import com.example.util.NetworkQuality
import com.example.util.NetworkStatusBanner
import com.example.util.rememberNetworkStatus
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch

@Composable
fun AuthScreen(
    initialAdminMode: Boolean = false,
    allowAutoGoogleSignIn: Boolean = true,
    onConfigImported: (BaristamaAppConfig) -> Unit = {},
    onAdminGoogleSuccess: () -> Unit,
    onMemberPinSuccess: (OnlineMemberSession) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val portalCache = remember(context) { LocalPortalCache(context) }
    val repository = remember(context) { BaristamaRepository(context) }
    val appConfig = LocalBaristamaConfig.current
    val primaryColor = MaterialTheme.colorScheme.primary
    val (networkStatus, refreshNetwork) = rememberNetworkStatus()

    // Student Username & PIN login is ALWAYS the default landing screen.
    // Admin Google Sign-In is opened exclusively via the compact top-right Admin tab.
    var isAdminPortal by remember(initialAdminMode) { mutableStateOf(initialAdminMode) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var infoMessage by remember { mutableStateOf<String?>(null) }

    val initialSavedLogin = remember { portalCache.loadSavedLogin() }
    var username by remember { mutableStateOf(initialSavedLogin.savedUsername) }
    var pinCode by remember { mutableStateOf(initialSavedLogin.savedPinCode) }
    var rememberLogin by remember { mutableStateOf(initialSavedLogin.rememberLogin) }
    var showPin by remember { mutableStateOf(false) }
    var cachedAccountCount by remember { mutableIntStateOf(portalCache.load().staffAccounts.count { it.active }) }
    var showConfirmClearSavedLogin by remember { mutableStateOf(false) }

    BackHandler(enabled = isAdminPortal) {
        isAdminPortal = false
        errorMessage = null
        infoMessage = null
    }

    val importAccountsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        uri?.let {
            ExportUtils.readTextFile(context, it)
                .onSuccess { json ->
                    portalCache.importSnapshotJson(json)
                        .onSuccess { count ->
                            val loaded = portalCache.load()
                            cachedAccountCount = loaded.staffAccounts.count { acc -> acc.active }
                            onConfigImported(loaded.appConfig)
                            errorMessage = null
                            infoMessage = "$count akun anggota berhasil dimuat ke perangkat ini."
                        }
                        .onFailure { err ->
                            errorMessage = err.localizedMessage ?: "Format berkas akun tidak valid."
                        }
                }
                .onFailure { err ->
                    errorMessage = "Gagal membaca berkas: ${err.localizedMessage}"
                }
        }
    }

    LaunchedEffect(isAdminPortal, allowAutoGoogleSignIn) {
        if (isAdminPortal && allowAutoGoogleSignIn) {
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = onAdminGoogleSuccess,
                onUnauthenticated = {},
                scope = scope
            )
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        primaryColor,
                        primaryColor.copy(alpha = 0.88f),
                        primaryColor.copy(alpha = 0.35f),
                        MaterialTheme.colorScheme.background,
                        MaterialTheme.colorScheme.background
                    )
                )
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        // Dedicated Top-Right Bar (never overlapped by scrollable content)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (!isAdminPortal) {
                Surface(
                    onClick = {
                        isAdminPortal = true
                        errorMessage = null
                        infoMessage = null
                    },
                    color = Color.Black.copy(alpha = 0.28f),
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.dp, ScoutGold.copy(alpha = 0.78f)),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("auth_tab_admin")
                ) {
                    Row(
                        modifier = Modifier.padding(start = 6.dp, end = 14.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(ScoutGoldContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AdminPanelSettings,
                                contentDescription = "Logo Khusus Admin",
                                tint = ScoutOnGoldContainer,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Text(
                            text = "Admin",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }
            } else {
                Surface(
                    onClick = {
                        isAdminPortal = false
                        errorMessage = null
                        infoMessage = null
                    },
                    color = Color.Black.copy(alpha = 0.28f),
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("auth_tab_member")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Kembali ke Login Siswa",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Login Siswa",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }
            }
        }

        // Online / Lag / Offline Notification Bar
        NetworkStatusBanner(
            status = networkStatus,
            onRefresh = refreshNetwork,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)
        )

        // Scrollable Centered Login Area
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 520.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                BaristamaEmblem(size = 86.dp)

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = appConfig.appName,
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Text(
                    text = "${appConfig.appSubtitle} • ${appConfig.schoolName}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.92f),
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(8.dp))
                Surface(
                    color = ScoutGoldContainer,
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Text(
                        text = "Gudep ${appConfig.gudepNumber} • ${appConfig.tagline}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = ScoutOnGoldContainer,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(28.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
                border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))
            ) {
                Column(
                    modifier = Modifier.padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (!infoMessage.isNullOrBlank()) {
                        Surface(
                            color = StatusHadirContainer,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = infoMessage.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = StatusHadir,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    if (!errorMessage.isNullOrBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = errorMessage.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    AnimatedContent(
                        targetState = isAdminPortal,
                        transitionSpec = {
                            (fadeIn(tween(260)) +
                                scaleIn(
                                    initialScale = 0.96f,
                                    animationSpec = spring(dampingRatio = 0.86f, stiffness = Spring.StiffnessMediumLow)
                                ) +
                                slideInVertically(tween(260)) { it / 16 }).togetherWith(
                                fadeOut(tween(180)) +
                                    scaleOut(targetScale = 0.98f, animationSpec = tween(180)) +
                                    slideOutVertically(tween(180)) { -it / 20 }
                            )
                        },
                        label = "auth_portal_mode"
                    ) { adminMode ->
                        if (!adminMode) {
                            // PRIMARY STUDENT LANDING VIEW: USERNAME & PIN ONLY (NO GOOGLE SIGN-IN)
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(primaryColor.copy(alpha = 0.12f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Badge,
                                            contentDescription = "Login Anggota Pramuka",
                                            tint = primaryColor
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Masuk Anggota Pramuka",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "Masuk dengan Username & PIN yang diberikan oleh Admin",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                OutlinedTextField(
                                    value = username,
                                    onValueChange = { username = it.filter { ch -> !ch.isWhitespace() } },
                                    label = { Text("Username Anggota") },
                                    placeholder = { Text("Contoh: budi123 (tanpa spasi)") },
                                    leadingIcon = { Icon(Icons.Rounded.Person, contentDescription = null) },
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("member_username_input")
                                )

                                OutlinedTextField(
                                    value = pinCode,
                                    onValueChange = { pinCode = it.filter { ch -> ch.isLetterOrDigit() } },
                                    label = { Text("PIN Login") },
                                    placeholder = { Text("Minimal 4 karakter (angka/huruf)") },
                                    leadingIcon = { Icon(Icons.Rounded.Key, contentDescription = null) },
                                    trailingIcon = {
                                        IconButton(onClick = { showPin = !showPin }) {
                                            Icon(
                                                imageVector = if (showPin) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                                contentDescription = "Tampilkan PIN"
                                            )
                                        }
                                    },
                                    visualTransformation = if (showPin) VisualTransformation.None else PasswordVisualTransformation(),
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("member_pin_input")
                                )

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { rememberLogin = !rememberLogin }
                                        .padding(end = 4.dp)
                                        .testTag("save_login_checkbox"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Checkbox(
                                            checked = rememberLogin,
                                            onCheckedChange = { rememberLogin = it }
                                        )
                                        Column {
                                            Text(
                                                text = "Simpan Login",
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Text(
                                                text = "Tetap masuk otomatis saat aplikasi dibuka",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    if (username.isNotBlank() || pinCode.isNotBlank()) {
                                        TextButton(
                                            onClick = { showConfirmClearSavedLogin = true },
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        ) {
                                            Text("Hapus", style = MaterialTheme.typography.labelMedium)
                                        }
                                    }
                                }

                                Button(
                                    onClick = {
                                        val cleanUser = username.trim().filterNot { it.isWhitespace() }
                                        val cleanPin = pinCode.trim().filter { it.isLetterOrDigit() }
                                        errorMessage = null
                                        infoMessage = null
                                        isLoading = true
                                        scope.launch {
                                            val onlineRes = repository.authenticateMemberOnline(cleanUser, cleanPin)
                                            when (val outcome = onlineRes.getOrNull()) {
                                                is MemberLoginOutcome.Success -> {
                                                    val onlineSession = outcome.session
                                                    val resolvedUsername = onlineSession.account.username
                                                        .ifBlank { cleanUser.removePrefix("@") }
                                                    portalCache.cacheAuthenticatedMember(onlineSession.account, onlineSession.hostUserId)
                                                    portalCache.saveMemberLogin(
                                                        username = resolvedUsername,
                                                        pin = onlineSession.account.pinCode.ifBlank { cleanPin },
                                                        hostUserId = onlineSession.hostUserId,
                                                        remember = rememberLogin,
                                                        autoRestore = rememberLogin
                                                    )
                                                    isLoading = false
                                                    onMemberPinSuccess(onlineSession)
                                                }
                                                is MemberLoginOutcome.Inactive -> {
                                                    isLoading = false
                                                    errorMessage = "Akun \"${outcome.fullName}\" sedang dinonaktifkan oleh Admin. Hubungi Pembina/Admin Gudep."
                                                }
                                                MemberLoginOutcome.NotFound -> {
                                                    val localMatched = portalCache.authenticateMember(cleanUser, cleanPin)
                                                    val fallbackHostUid = localMatched?.userId?.ifBlank { portalCache.load().hostUserId }.orEmpty()
                                                    if (localMatched != null && fallbackHostUid.isNotBlank()) {
                                                        portalCache.saveMemberLogin(
                                                            username = localMatched.username.ifBlank { cleanUser.removePrefix("@") },
                                                            pin = localMatched.pinCode.ifBlank { cleanPin },
                                                            hostUserId = fallbackHostUid,
                                                            remember = rememberLogin,
                                                            autoRestore = rememberLogin
                                                        )
                                                        isLoading = false
                                                        onMemberPinSuccess(OnlineMemberSession(localMatched, fallbackHostUid))
                                                    } else {
                                                        isLoading = false
                                                        errorMessage = "Username atau PIN tidak sesuai atau belum terdaftar. Pastikan penulisan username (tanpa spasi) dan PIN dari Admin sudah benar."
                                                    }
                                                }
                                                null -> {
                                                    val localMatched = portalCache.authenticateMember(cleanUser, cleanPin)
                                                    val fallbackHostUid = localMatched?.userId?.ifBlank { portalCache.load().hostUserId }.orEmpty()
                                                    if (localMatched != null && fallbackHostUid.isNotBlank()) {
                                                        portalCache.saveMemberLogin(
                                                            username = localMatched.username.ifBlank { cleanUser.removePrefix("@") },
                                                            pin = localMatched.pinCode.ifBlank { cleanPin },
                                                            hostUserId = fallbackHostUid,
                                                            remember = rememberLogin,
                                                            autoRestore = rememberLogin
                                                        )
                                                        isLoading = false
                                                        onMemberPinSuccess(OnlineMemberSession(localMatched, fallbackHostUid))
                                                    } else {
                                                        isLoading = false
                                                        refreshNetwork()
                                                        errorMessage = if (networkStatus.quality == NetworkQuality.OFFLINE) {
                                                            "HP Anda sedang offline. Aktifkan Wi-Fi atau Data Seluler lalu coba masuk kembali."
                                                        } else {
                                                            "Gagal terhubung ke server online. Periksa koneksi internet Anda lalu coba beberapa saat lagi."
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    },
                                    enabled = !isLoading &&
                                        username.trim().filterNot { it.isWhitespace() }.removePrefix("@").length >= 2 &&
                                        pinCode.trim().filter { it.isLetterOrDigit() }.length >= 4,
                                    colors = ButtonDefaults.buttonColors(containerColor = primaryColor),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(52.dp)
                                        .testTag("member_pin_login_button")
                                ) {
                                    if (isLoading) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(22.dp),
                                            color = Color.White,
                                            strokeWidth = 2.dp
                                        )
                                    } else {
                                        Icon(Icons.Rounded.Login, contentDescription = null)
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = "Masuk dengan Username & PIN",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        } else {
                            // DEDICATED ADMIN GOOGLE SIGN-IN PORTAL (WITH SPECIAL ADMIN LOGO)
                            Column(
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Surface(
                                    color = ScoutGoldContainer.copy(alpha = 0.65f),
                                    shape = RoundedCornerShape(18.dp),
                                    border = BorderStroke(1.5.dp, ScoutGold),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(52.dp)
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(primaryColor),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.AdminPanelSettings,
                                                contentDescription = "Logo Khusus Admin",
                                                tint = ScoutGoldContainer,
                                                modifier = Modifier.size(30.dp)
                                            )
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Text(
                                                    text = "Portal Khusus Admin",
                                                    style = MaterialTheme.typography.titleMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = ScoutOnGoldContainer
                                                )
                                                Icon(
                                                    imageVector = Icons.Rounded.VerifiedUser,
                                                    contentDescription = null,
                                                    tint = primaryColor,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                            Text(
                                                text = "Akses Administrator & Pembina Gudep dengan Akun Google resmi.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = ScoutOnGoldContainer.copy(alpha = 0.85f)
                                            )
                                        }
                                    }
                                }

                                val heroBannerModel = remember(appConfig.customHeroBannerUri) {
                                    decodePhotoModel(appConfig.customHeroBannerUri)
                                }
                                if (heroBannerModel != null) {
                                    AsyncImage(
                                        model = heroBannerModel,
                                        contentDescription = "Kegiatan Pramuka ${appConfig.appName}",
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(124.dp)
                                            .clip(RoundedCornerShape(16.dp)),
                                        contentScale = ContentScale.Crop
                                    )
                                } else {
                                    Image(
                                        painter = painterResource(id = R.drawable.img_scout_hero),
                                        contentDescription = "Kegiatan Pramuka ${appConfig.appName}",
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(124.dp)
                                            .clip(RoundedCornerShape(16.dp)),
                                        contentScale = ContentScale.Crop
                                    )
                                }

                                val currentGoogleUser = Firebase.auth.currentUser
                                if (currentGoogleUser != null) {
                                    Button(
                                        onClick = onAdminGoogleSuccess,
                                        colors = ButtonDefaults.buttonColors(containerColor = primaryColor),
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(52.dp)
                                            .testTag("continue_admin_session_button")
                                    ) {
                                        Icon(Icons.Rounded.VerifiedUser, contentDescription = null)
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = "Lanjutkan Sesi (${currentGoogleUser.email ?: "Admin"})",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            errorMessage = null
                                            isLoading = true
                                            onGoogleSignInClicked(
                                                context = context,
                                                credentialManager = credentialManager,
                                                onAuthSuccess = {
                                                    isLoading = false
                                                    onAdminGoogleSuccess()
                                                },
                                                onAuthError = { msg ->
                                                    isLoading = false
                                                    errorMessage = msg
                                                },
                                                scope = scope,
                                                onAuthCancelled = {
                                                    isLoading = false
                                                }
                                            )
                                        },
                                        enabled = !isLoading,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .testTag("google_sign_in_button")
                                    ) {
                                        Text("Ganti Akun Google Admin")
                                    }
                                } else {
                                    Button(
                                        onClick = {
                                            if (networkStatus.quality == NetworkQuality.OFFLINE) {
                                                refreshNetwork()
                                                errorMessage = "HP Anda sedang offline. Aktifkan internet (Wi-Fi / Data Seluler) untuk masuk sebagai Admin."
                                                return@Button
                                            }
                                            errorMessage = null
                                            isLoading = true
                                            onGoogleSignInClicked(
                                                context = context,
                                                credentialManager = credentialManager,
                                                onAuthSuccess = {
                                                    isLoading = false
                                                    onAdminGoogleSuccess()
                                                },
                                                onAuthError = { msg ->
                                                    isLoading = false
                                                    errorMessage = msg
                                                },
                                                scope = scope,
                                                onAuthCancelled = {
                                                    isLoading = false
                                                }
                                            )
                                        },
                                        enabled = !isLoading,
                                        colors = ButtonDefaults.buttonColors(containerColor = primaryColor),
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(52.dp)
                                            .testTag("google_sign_in_button")
                                    ) {
                                        if (isLoading) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(22.dp),
                                                color = Color.White,
                                                strokeWidth = 2.dp
                                            )
                                        } else {
                                            Icon(Icons.Rounded.Login, contentDescription = null)
                                            Spacer(Modifier.width(10.dp))
                                            Text(
                                                text = "Masuk Admin dengan Google",
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }

                                TextButton(
                                    onClick = { importAccountsLauncher.launch(arrayOf("application/json", "text/*")) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("admin_import_accounts_json_button")
                                ) {
                                    Icon(Icons.Rounded.FileOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Muat Berkas Akun / Cadangan (.json)")
                                }
                            }
                        }
                    }
                }
            }
        }
        }
    }

    if (showConfirmClearSavedLogin) {
        DeleteConfirmDialog(
            title = "Hapus data ini?",
            message = "Username dan PIN yang tersimpan di perangkat ini akan dihapus.",
            onDismiss = { showConfirmClearSavedLogin = false },
            onConfirm = {
                username = ""
                pinCode = ""
                portalCache.clearSavedLogin()
                showConfirmClearSavedLogin = false
            }
        )
    }
}
