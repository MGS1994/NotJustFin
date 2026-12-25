package com.notjustfin.android.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.notjustfin.android.data.AuthRequest
import com.notjustfin.android.data.JellyfinClient
import com.notjustfin.android.data.QuickConnectAuthRequest
import com.notjustfin.android.data.ServerSession
import com.notjustfin.android.data.SessionManager
import com.notjustfin.android.data.TailscaleConnectionHelper
import com.notjustfin.android.tv.LocalIsTv
import com.notjustfin.android.ui.theme.CarbonElevated
import com.notjustfin.android.ui.theme.CarbonSurface
import com.notjustfin.android.ui.theme.ElectricCyan
import com.notjustfin.android.ui.theme.ExpressiveIndigo
import com.notjustfin.android.ui.theme.ExpressiveIndigoContainer
import com.notjustfin.android.ui.theme.ExpressiveIndigoGlow
import com.notjustfin.android.ui.theme.FocusHaloWhite
import com.notjustfin.android.ui.theme.HairlineBorder
import com.notjustfin.android.ui.theme.ObsidianBg
import com.notjustfin.android.ui.theme.TextMuted
import com.notjustfin.android.ui.theme.TextPrimary
import com.notjustfin.android.ui.theme.TextSecondary
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
internal fun ConnectServerScreen(
    sessionManager: SessionManager,
    canSkipToSmb: Boolean,
    onChangeMode: () -> Unit,
    onSkipToSmb: () -> Unit,
    onConnected: (ServerSession) -> Unit
) {
    val scope = rememberCoroutineScope()
    val isTv = LocalIsTv.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val deviceId = remember { sessionManager.getOrCreateDeviceId() }
    var useQuickConnect by remember(isTv) { mutableStateOf(isTv) }
    var serverUrl by remember { mutableStateOf(sessionManager.getLastServerUrl()) }
    var tailscaleUrl by remember { mutableStateOf("") }
    var username by remember { mutableStateOf(sessionManager.getLastUsername()) }
    var password by remember { mutableStateOf("") }
    var quickConnectCode by remember { mutableStateOf<String?>(null) }
    var quickConnectSecret by remember { mutableStateOf<String?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    var tipTitle by remember(isTv) {
        mutableStateOf(if (isTv) "QUICK CONNECT RECOMMENDED" else "DIRECT SERVER SIGN-IN")
    }
    var tipBody by remember(isTv) {
        mutableStateOf(
            if (isTv) {
                "Enter your Jellyfin server address once, then approve the 6-digit code from your phone or browser."
            } else {
                "Enter your Jellyfin server URL and sign in with your account or Quick Connect."
            }
        )
    }

    val backFocus = remember { FocusRequester() }
    val qcTabFocus = remember { FocusRequester() }
    val pwdTabFocus = remember { FocusRequester() }
    val urlFocus = remember { FocusRequester() }
    val usernameFocus = remember { FocusRequester() }
    val passwordFocus = remember { FocusRequester() }
    val submitFocus = remember { FocusRequester() }
    val skipFocus = remember { FocusRequester() }

    val activeTabFocus = if (useQuickConnect) qcTabFocus else pwdTabFocus

    // On TV, place initial focus directly on the Server URL field (never trapped on the Back button).
    LaunchedEffect(isTv) {
        if (isTv) {
            delay(80)
            runCatching { urlFocus.requestFocus() }
        }
    }

    fun buildSession(
        normalizedPrimary: String,
        normalizedTailscale: String,
        serverName: String,
        userId: String,
        userDisplayName: String,
        accessToken: String
    ): ServerSession {
        val isPrimaryTailscale = TailscaleConnectionHelper.isTailscaleUrl(normalizedPrimary)
        val lan = if (isPrimaryTailscale) "" else normalizedPrimary
        val ts = normalizedTailscale.ifBlank { if (isPrimaryTailscale) normalizedPrimary else "" }
        return ServerSession(
            serverUrl = normalizedPrimary,
            serverName = serverName,
            userId = userId,
            username = userDisplayName,
            accessToken = accessToken,
            deviceId = deviceId,
            primaryServerUrl = normalizedPrimary,
            lanServerUrl = lan,
            tailscaleServerUrl = ts
        )
    }

    fun submitForm() {
        if (busy) return
        if (serverUrl.isBlank()) {
            errorMessage = "Enter your Jellyfin server address (e.g. http://192.168.1.7:8096 or 100.x.y.z:8096)."
            runCatching { urlFocus.requestFocus() }
            return
        }
        if (!useQuickConnect && username.isBlank()) {
            errorMessage = "Enter your Jellyfin username to sign in."
            runCatching { usernameFocus.requestFocus() }
            return
        }
        keyboardController?.hide()
        scope.launch {
            busy = true
            errorMessage = null
            if (!useQuickConnect) {
                runCatching {
                    val normalized = TailscaleConnectionHelper.normalizeServerUrlWithDefaultPort(serverUrl)
                    val normalizedTs = if (tailscaleUrl.isNotBlank()) {
                        TailscaleConnectionHelper.normalizeServerUrlWithDefaultPort(tailscaleUrl)
                    } else {
                        ""
                    }
                    val service = JellyfinClient.createService(normalized)
                    val auth = JellyfinClient.authHeader(deviceId)
                    val info = service.getPublicInfo(auth)
                    val res = service.authenticateByName(auth, AuthRequest(username.trim(), password))
                    buildSession(
                        normalizedPrimary = normalized,
                        normalizedTailscale = normalizedTs,
                        serverName = info.serverName,
                        userId = res.user.id,
                        userDisplayName = res.user.name,
                        accessToken = res.accessToken
                    )
                }.onSuccess { onConnected(it) }
                    .onFailure {
                        errorMessage = TailscaleConnectionHelper.tailscaleErrorHint(
                            serverUrl,
                            it.message ?: "Failed to sign in."
                        )
                    }
            } else {
                runCatching {
                    val normalized = TailscaleConnectionHelper.normalizeServerUrlWithDefaultPort(serverUrl)
                    val service = JellyfinClient.createService(normalized)
                    service.initiateQuickConnect(JellyfinClient.authHeader(deviceId))
                }.onSuccess {
                    quickConnectCode = it.code
                    quickConnectSecret = it.secret
                }.onFailure {
                    errorMessage = TailscaleConnectionHelper.tailscaleErrorHint(
                        serverUrl,
                        it.message ?: "Quick Connect unavailable on this server."
                    )
                }
            }
            busy = false
        }
    }

    LaunchedEffect(quickConnectSecret) {
        val secret = quickConnectSecret ?: return@LaunchedEffect
        val normalized = runCatching {
            TailscaleConnectionHelper.normalizeServerUrlWithDefaultPort(serverUrl)
        }.getOrNull() ?: return@LaunchedEffect
        val normalizedTs = if (tailscaleUrl.isNotBlank()) {
            runCatching {
                TailscaleConnectionHelper.normalizeServerUrlWithDefaultPort(tailscaleUrl)
            }.getOrDefault("")
        } else {
            ""
        }
        val service = JellyfinClient.createService(normalized)
        val auth = JellyfinClient.authHeader(deviceId)
        val info = runCatching { service.getPublicInfo(auth) }.getOrNull()
        while (quickConnectSecret == secret) {
            delay(3000)
            val status = runCatching { service.checkQuickConnect(auth, secret) }.getOrNull()
            if (status?.authenticated == true) {
                val res = runCatching {
                    service.authenticateQuickConnect(auth, QuickConnectAuthRequest(secret))
                }.getOrNull()
                if (res != null) {
                    onConnected(
                        buildSession(
                            normalizedPrimary = normalized,
                            normalizedTailscale = normalizedTs,
                            serverName = info?.serverName ?: "Jellyfin",
                            userId = res.user.id,
                            userDisplayName = res.user.name,
                            accessToken = res.accessToken
                        )
                    )
                    return@LaunchedEffect
                }
            }
        }
    }

    OnboardingWizardShell(
        currentStep = 2,
        title = "Connect Jellyfin",
        subtitle = if (isTv) {
            "Link your Jellyfin media server using Quick Connect or your password."
        } else {
            "Sign in once to your Jellyfin server. Your session stays encrypted on this device."
        },
        tipTitle = tipTitle,
        tipBody = tipBody,
        onBack = onChangeMode,
        backLabel = "Sources",
        backFocusRequester = backFocus,
        backDownFocusRequester = activeTabFocus,
        backRightFocusRequester = activeTabFocus
    ) {
        Text(
            text = "SIGN-IN METHOD",
            color = TextMuted,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp,
            modifier = Modifier.padding(bottom = 10.dp)
        )

        // Material 3 Expressive Segmented Mode Switcher:
        // Selected state = Expressive Indigo fill + Electric Cyan accent;
        // TV Focus state = Pure Luminous White 3dp outer halo (never ambiguous!).
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(ObsidianBg.copy(alpha = 0.65f))
                .border(1.dp, HairlineBorder, RoundedCornerShape(16.dp))
                .padding(5.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val modes = if (isTv) {
                listOf(Triple(true, "Quick Connect", qcTabFocus), Triple(false, "Password", pwdTabFocus))
            } else {
                listOf(Triple(false, "Password", pwdTabFocus), Triple(true, "Quick Connect", qcTabFocus))
            }
            modes.forEachIndexed { index, (isQc, label, tabFocus) ->
                val selected = useQuickConnect == isQc
                val tabShape = RoundedCornerShape(12.dp)
                val leftTarget = if (index == 0) backFocus else modes[0].third
                val rightTarget = if (index == 0) modes[1].third else FocusRequester.Default

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(tabFocus)
                        .focusProperties {
                            up = backFocus
                            down = urlFocus
                            left = leftTarget
                            right = rightTarget
                        }
                        .bouncyClickable(
                            scaleDown = 0.96f,
                            focusShape = tabShape,
                            focusScale = 1.03f,
                            onFocused = {
                                if (isQc) {
                                    tipTitle = "QUICK CONNECT"
                                    tipBody = "Generate a 6-digit code and approve it from Jellyfin on your phone or PC — no password typing on TV."
                                } else {
                                    tipTitle = "USERNAME & PASSWORD"
                                    tipBody = "Sign in directly with your Jellyfin account credentials. Saved securely with on-device encryption."
                                }
                            }
                        ) {
                            useQuickConnect = isQc
                            errorMessage = null
                        }
                        .clip(tabShape)
                        .background(if (selected) ExpressiveIndigoContainer else Color.Transparent)
                        .border(
                            width = if (selected) 1.5.dp else 0.dp,
                            color = if (selected) ElectricCyan.copy(alpha = 0.7f) else Color.Transparent,
                            shape = tabShape
                        )
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        if (selected) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(ElectricCyan)
                            )
                        }
                        Text(
                            text = label,
                            color = if (selected) ElectricCyan else TextSecondary,
                            fontSize = 14.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(20.dp))

        Text(
            text = "SERVER ADDRESS",
            color = TextMuted,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp,
            modifier = Modifier.padding(bottom = 8.dp)
        )

        ModernTextField(
            value = serverUrl,
            onValueChange = {
                serverUrl = it
                errorMessage = null
            },
            placeholder = "http://192.168.1.7:8096 or 100.x.y.z:8096",
            keyboardType = KeyboardType.Uri,
            imeAction = if (useQuickConnect) ImeAction.Done else ImeAction.Next,
            focusRequester = urlFocus,
            previousFocusRequester = activeTabFocus,
            nextFocusRequester = if (useQuickConnect) submitFocus else usernameFocus,
            hideKeyboardOnAdvance = useQuickConnect,
            onFocused = {
                tipTitle = "JELLYFIN SERVER URL"
                tipBody = "Enter your LAN IP (e.g. 192.168.1.7:8096) or Tailscale IP/MagicDNS (e.g. 100.x.y.z:8096)."
            },
            onImeAction = if (useQuickConnect) {
                {
                    keyboardController?.hide()
                    if (serverUrl.isNotBlank()) submitForm() else runCatching { submitFocus.requestFocus() }
                }
            } else null
        )

        Spacer(Modifier.height(10.dp))
        Text(
            text = "TAILSCALE FAILOVER URL (OPTIONAL)",
            color = TextMuted,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp,
            modifier = Modifier.padding(bottom = 6.dp)
        )
        ModernTextField(
            value = tailscaleUrl,
            onValueChange = {
                tailscaleUrl = it
                errorMessage = null
            },
            placeholder = "http://100.x.y.z:8096 (auto-switch off LAN)",
            keyboardType = KeyboardType.Uri,
            imeAction = if (useQuickConnect) ImeAction.Done else ImeAction.Next,
            onFocused = {
                tipTitle = "AUTOMATIC LAN ↔ TAILSCALE FAILOVER"
                tipBody = "Optional backup Tailscale IP or MagicDNS URL. At home NotJustFin uses LAN; away it switches to Tailscale automatically."
            }
        )

        if (!useQuickConnect) {
            Spacer(Modifier.height(14.dp))
            Text(
                text = "ACCOUNT CREDENTIALS",
                color = TextMuted,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp,
                modifier = Modifier.padding(bottom = 8.dp)
            )
            ModernTextField(
                value = username,
                onValueChange = {
                    username = it
                    errorMessage = null
                },
                placeholder = "Username",
                keyboardType = KeyboardType.Text,
                imeAction = ImeAction.Next,
                focusRequester = usernameFocus,
                previousFocusRequester = urlFocus,
                nextFocusRequester = passwordFocus,
                onFocused = {
                    tipTitle = "JELLYFIN USERNAME"
                    tipBody = "Enter your Jellyfin user profile name, then press Next or Down to enter your password."
                }
            )
            Spacer(Modifier.height(12.dp))
            ModernTextField(
                value = password,
                onValueChange = {
                    password = it
                    errorMessage = null
                },
                placeholder = "Password (leave blank if none)",
                isPassword = true,
                keyboardType = KeyboardType.Password,
                imeAction = ImeAction.Done,
                focusRequester = passwordFocus,
                previousFocusRequester = usernameFocus,
                nextFocusRequester = submitFocus,
                hideKeyboardOnAdvance = true,
                onFocused = {
                    tipTitle = "JELLYFIN PASSWORD"
                    tipBody = "Press Done on the keyboard or move Down to Sign In."
                },
                onImeAction = {
                    keyboardController?.hide()
                    submitForm()
                }
            )
        } else if (quickConnectCode != null) {
            Spacer(Modifier.height(18.dp))
            Surface(
                color = ExpressiveIndigoGlow,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.5.dp, ElectricCyan.copy(alpha = 0.65f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(if (isTv) 22.dp else 18.dp)
                ) {
                    Text(
                        text = "Approve in Jellyfin → Quick Connect",
                        color = TextSecondary,
                        fontSize = if (isTv) 14.sp else 12.sp
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = quickConnectCode!!,
                        color = ElectricCyan,
                        fontSize = if (isTv) 44.sp else 34.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 8.sp
                    )
                }
            }
        }

        if (errorMessage != null) {
            Surface(
                color = Color(0x29EF4444),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, Color(0x66F87171)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 14.dp)
            ) {
                Text(
                    text = errorMessage!!,
                    color = Color(0xFFFCA5A5),
                    fontSize = 13.sp,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                )
            }
        }

        Spacer(Modifier.height(22.dp))

        ExpressiveFocusButton(
            text = when {
                busy -> "Connecting..."
                useQuickConnect -> if (quickConnectCode != null) "Refresh Quick Connect Code" else "Get Quick Connect Code"
                else -> "Sign In to Jellyfin"
            },
            icon = if (useQuickConnect) Icons.Default.QrCode2 else Icons.Default.Key,
            enabled = !busy,
            primary = true,
            onFocused = {
                tipTitle = if (useQuickConnect) "GENERATE PAIRING CODE" else "SIGN IN"
                tipBody = if (useQuickConnect) {
                    "Press OK to request a Quick Connect code from your Jellyfin server."
                } else {
                    "Press OK to connect and load your Jellyfin movies and shows."
                }
            },
            onClick = ::submitForm,
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(submitFocus)
                .focusProperties {
                    up = if (useQuickConnect) urlFocus else passwordFocus
                    down = if (canSkipToSmb) skipFocus else FocusRequester.Default
                    left = backFocus
                }
        )

        if (canSkipToSmb) {
            Spacer(Modifier.height(12.dp))
            ExpressiveFocusButton(
                text = "Skip for now & set up SMB Shares",
                icon = Icons.Default.Storage,
                primary = false,
                onFocused = {
                    tipTitle = "SET UP LOCAL SMB SHARES"
                    tipBody = "Skip Jellyfin for now and connect a NAS or Windows PC folder over Wi-Fi."
                },
                onClick = onSkipToSmb,
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(skipFocus)
                    .focusProperties {
                        up = submitFocus
                        left = backFocus
                    }
            )
        }
    }
}

@Composable
internal fun ModernTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    isPassword: Boolean = false,
    keyboardType: KeyboardType = if (isPassword) KeyboardType.Password else KeyboardType.Text,
    imeAction: ImeAction = ImeAction.Next,
    focusRequester: FocusRequester? = null,
    nextFocusRequester: FocusRequester? = null,
    previousFocusRequester: FocusRequester? = null,
    hideKeyboardOnAdvance: Boolean = false,
    onFocused: (() -> Unit)? = null,
    onImeAction: (() -> Unit)? = null
) {
    val isTv = LocalIsTv.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    var isFocused by remember { mutableStateOf(false) }

    fun moveToNext() {
        if (hideKeyboardOnAdvance) keyboardController?.hide()
        if (nextFocusRequester != null) {
            runCatching { nextFocusRequester.requestFocus() }
                .onFailure { focusManager.moveFocus(FocusDirection.Down) }
        } else {
            focusManager.moveFocus(FocusDirection.Down)
        }
    }

    fun moveToPrevious() {
        if (previousFocusRequester != null) {
            runCatching { previousFocusRequester.requestFocus() }
                .onFailure { focusManager.moveFocus(FocusDirection.Up) }
        } else {
            focusManager.moveFocus(FocusDirection.Up)
        }
    }

    fun triggerAction() {
        if (onImeAction != null) {
            onImeAction()
        } else if (imeAction == ImeAction.Next) {
            moveToNext()
        } else {
            keyboardController?.hide()
            moveToNext()
        }
    }

    val fieldShape = RoundedCornerShape(16.dp)
    val borderWidth = when {
        isFocused && isTv -> 3.dp
        isFocused -> 2.dp
        else -> 1.dp
    }
    val borderColor = when {
        isFocused && isTv -> FocusHaloWhite
        isFocused -> ElectricCyan
        else -> HairlineBorder
    }

    val fieldModifier = Modifier
        .fillMaxWidth()
        .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
        .focusProperties {
            if (previousFocusRequester != null) up = previousFocusRequester
            if (nextFocusRequester != null) down = nextFocusRequester
        }
        .onFocusChanged { state ->
            isFocused = state.isFocused
            if (state.isFocused) onFocused?.invoke()
        }
        .onPreviewKeyEvent { keyEvent ->
            if (keyEvent.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
            when (keyEvent.key) {
                Key.Enter, Key.NumPadEnter -> {
                    triggerAction()
                    true
                }
                Key.Tab -> {
                    if (keyEvent.isShiftPressed) moveToPrevious() else moveToNext()
                    true
                }
                Key.DirectionDown -> {
                    moveToNext()
                    true
                }
                Key.DirectionUp -> {
                    moveToPrevious()
                    true
                }
                else -> false
            }
        }
        .border(
            width = borderWidth,
            color = borderColor,
            shape = fieldShape
        )

    TextField(
        value = value,
        onValueChange = onValueChange,
        placeholder = { Text(placeholder, color = TextMuted, fontSize = 14.sp) },
        singleLine = true,
        visualTransformation = if (isPassword) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(
            keyboardType = keyboardType,
            imeAction = imeAction,
            autoCorrectEnabled = false
        ),
        keyboardActions = KeyboardActions(
            onNext = { moveToNext() },
            onDone = { if (imeAction == ImeAction.Next) moveToNext() else triggerAction() },
            onGo = { triggerAction() },
            onSearch = { triggerAction() }
        ),
        shape = fieldShape,
        colors = TextFieldDefaults.colors(
            focusedContainerColor = CarbonElevated,
            unfocusedContainerColor = ObsidianBg.copy(alpha = 0.72f),
            focusedTextColor = TextPrimary,
            unfocusedTextColor = TextPrimary,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            cursorColor = ElectricCyan
        ),
        modifier = fieldModifier
    )
}
