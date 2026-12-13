package com.example.ui.auth

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.local.AccountType
import com.example.core.local.IceLocalRepository
import com.example.icecore.IceCoreEngine
import com.example.ui.components.IceGradientPlayButton
import com.example.ui.components.IcePanelCard
import com.example.ui.components.IceSegmentedPillBar
import com.example.ui.components.IceStatusBadge
import com.example.ui.theme.IceAmber
import com.example.ui.theme.IceAmberContainer
import com.example.ui.theme.IceCyan
import com.example.ui.theme.IceDeepBlue
import com.example.ui.theme.IceMint
import com.example.ui.theme.IceOutline
import com.example.ui.theme.IceSurface
import com.example.ui.theme.IceSurfaceElevated
import com.example.ui.theme.IceTextPrimary
import com.example.ui.theme.IceTextSecondary
import com.example.ui.theme.IceVoid
import com.example.ui.viewmodel.IceLauncherViewModel

@Composable
fun AuthScreen(
    viewModel: IceLauncherViewModel
) {
    val allAccounts by viewModel.allAccounts.collectAsStateWithLifecycle()
    val showMsWebLogin by viewModel.showMsWebLogin.collectAsStateWithLifecycle()
    val msBusy by viewModel.isMsAuthBusy.collectAsStateWithLifecycle()
    val bannerMessage by viewModel.bannerMessage.collectAsStateWithLifecycle()

    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Username Only, 1 = Microsoft Official
    var usernameInput by remember { mutableStateOf("") }
    val isUsernameValid = remember(usernameInput) { IceLocalRepository.isValidOfflineUsername(usernameInput) }

    if (showMsWebLogin) {
        MicrosoftLoginDialog(
            onCodeCaptured = { code -> viewModel.submitMicrosoftAuthCode(code) },
            onError = { err ->
                viewModel.dismissMicrosoftLogin()
                viewModel.showBanner(err)
            },
            onDismiss = { viewModel.dismissMicrosoftLogin() }
        )
    }

    Scaffold(
        containerColor = IceVoid,
        contentWindowInsets = WindowInsets.safeDrawing
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(IceVoid)
                .padding(innerPadding),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 520.dp)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 28.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Surface(
                        color = Color.White,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, IceOutline),
                        modifier = Modifier.size(56.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_ice_cubes_fg),
                            contentDescription = "ICE Launcher emblem",
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(7.dp),
                            contentScale = ContentScale.Fit
                        )
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        IceStatusBadge(
                            label = "${IceCoreEngine.ENGINE_NAME} ${IceCoreEngine.ENGINE_VERSION}",
                            color = IceCyan,
                            containerColor = IceDeepBlue
                        )
                        Text(
                            text = "ICE Launcher",
                            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                            color = IceTextPrimary
                        )
                        Text(
                            text = "Sign in with an Offline Username or Microsoft Account",
                            style = MaterialTheme.typography.bodySmall,
                            color = IceTextSecondary
                        )
                    }
                }

                IceSegmentedPillBar(
                    options = listOf("Username Only", "Microsoft Account"),
                    selectedIndex = selectedTab,
                    onSelect = { selectedTab = it },
                    modifier = Modifier.testTag("auth_mode_selector")
                )

                if (!bannerMessage.isNullOrBlank()) {
                    Surface(
                        color = IceAmberContainer,
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, IceAmber.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = bannerMessage ?: "",
                            style = MaterialTheme.typography.bodySmall,
                            color = IceAmber,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                AnimatedContent(targetState = selectedTab, label = "auth_tab") { tab ->
                    if (tab == 0) {
                        IcePanelCard(borderColor = IceOutline) {
                            Column(
                                modifier = Modifier.padding(20.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(IceSurfaceElevated),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Rounded.Person, contentDescription = null, tint = IceCyan)
                                    }
                                    Column {
                                        Text("Offline Player Account", style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            "Enter any player name (3–16 letters, numbers, or _)",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = IceTextSecondary
                                        )
                                    }
                                }

                                OutlinedTextField(
                                    value = usernameInput,
                                    onValueChange = { if (it.length <= 16) usernameInput = it },
                                    label = { Text("Minecraft Username") },
                                    placeholder = { Text("e.g. Steve_Devo") },
                                    singleLine = true,
                                    isError = usernameInput.isNotEmpty() && !isUsernameValid,
                                    supportingText = {
                                        if (usernameInput.isNotEmpty() && !isUsernameValid) {
                                            Text("Use 3–16 characters: A–Z, 0–9, or _")
                                        } else if (isUsernameValid) {
                                            Text(
                                                "Offline UUID: ${IceLocalRepository.offlineUuidFor(usernameInput).take(13)}...",
                                                color = IceMint
                                            )
                                        }
                                    },
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = IceCyan,
                                        unfocusedBorderColor = IceOutline,
                                        focusedContainerColor = IceSurfaceElevated,
                                        unfocusedContainerColor = IceSurfaceElevated
                                    ),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("offline_username_input")
                                )

                                IceGradientPlayButton(
                                    text = "Enter Launcher",
                                    icon = Icons.AutoMirrored.Rounded.Login,
                                    enabled = isUsernameValid,
                                    onClick = { viewModel.signInWithOfflineUsername(usernameInput) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("offline_sign_in_button")
                                )
                            }
                        }
                    } else {
                        IcePanelCard(borderColor = IceOutline) {
                            Column(
                                modifier = Modifier.padding(20.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(IceSurfaceElevated),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Rounded.VerifiedUser, contentDescription = null, tint = IceMint)
                                    }
                                    Column {
                                        Text("Microsoft Official Account", style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            "Sign in via Xbox Live to sync official skins, capes & Java license",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = IceTextSecondary
                                        )
                                    }
                                }

                                Button(
                                    onClick = { viewModel.startMicrosoftLogin() },
                                    enabled = !msBusy,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = IceCyan,
                                        contentColor = IceVoid
                                    ),
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(52.dp)
                                        .testTag("ms_auth_start_button")
                                ) {
                                    if (msBusy) {
                                        CircularProgressIndicator(modifier = Modifier.size(20.dp), color = IceVoid, strokeWidth = 2.5.dp)
                                        Spacer(Modifier.width(8.dp))
                                        Text("Completing Sign-In...", style = MaterialTheme.typography.labelLarge)
                                    } else {
                                        Icon(Icons.Rounded.AccountCircle, contentDescription = null)
                                        Spacer(Modifier.width(8.dp))
                                        Text("Sign in with Microsoft", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                                    }
                                }
                            }
                        }
                    }
                }

                if (allAccounts.isNotEmpty()) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Saved Profiles",
                            style = MaterialTheme.typography.titleSmall,
                            color = IceTextSecondary
                        )
                        LazyRow(
                            contentPadding = PaddingValues(end = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(allAccounts, key = { it.id }) { acc ->
                                val isMs = acc.type == AccountType.MICROSOFT
                                Surface(
                                    color = IceSurface,
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, if (isMs) IceCyan.copy(alpha = 0.45f) else IceOutline),
                                    modifier = Modifier
                                        .clickable { viewModel.switchActiveAccount(acc) }
                                        .testTag("saved_account_${acc.username}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (isMs) Icons.Rounded.CheckCircle else Icons.Rounded.Person,
                                            contentDescription = null,
                                            tint = if (isMs) IceMint else IceCyan,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Column {
                                            Text(acc.username, style = MaterialTheme.typography.titleSmall)
                                            Text(
                                                text = if (isMs) "Microsoft" else "Offline",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (isMs) IceMint else IceTextSecondary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
