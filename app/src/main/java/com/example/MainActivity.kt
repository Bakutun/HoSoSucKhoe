package com.example

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Biotech
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Medication
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.rounded.Biotech
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Medication
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.AiDocumentScanner
import com.example.data.AppThemeMode
import com.example.data.AvatarStorage
import com.example.data.FollowUpReminderScheduler
import com.example.data.HealthRepository
import com.example.data.PreferencesManager
import com.example.data.PrescriptionRecord
import com.example.data.UiState
import com.example.data.configureAppCheck
import com.example.data.signOutUser
import com.example.ui.components.AmbientHealthBackground
import com.example.ui.components.Glossy3DCard
import com.example.ui.components.GlossyBottomBar
import com.example.ui.components.NavTabItem
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.BloodPressureScreen
import com.example.ui.screens.CostScanPreviewDialog
import com.example.ui.screens.CostScreen
import com.example.ui.screens.FollowUpAppointmentsDialog
import com.example.ui.screens.LabScanPreviewDialog
import com.example.ui.screens.LabScreen
import com.example.ui.screens.OverviewScreen
import com.example.ui.screens.PrescriptionScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.RxScanPreviewDialog
import com.example.ui.theme.ClinicalRed
import com.example.ui.theme.HoSoThanTheme
import com.example.ui.theme.JadePrimary
import com.example.ui.viewmodel.HealthViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch
import java.time.LocalDate

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        enableEdgeToEdge()

        setContent {
            val context = LocalContext.current
            val prefs = remember(context) { PreferencesManager(context.applicationContext) }
            val themeMode by prefs.themeMode.collectAsStateWithLifecycle(initialValue = AppThemeMode.SYSTEM)

            HoSoThanTheme(themeMode = themeMode) {
                AppRoot(prefs = prefs)
            }
        }
    }
}

@Composable
private fun AppRoot(prefs: PreferencesManager) {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth -> currentUser = auth.currentUser }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    if (currentUser == null) {
        AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
    } else {
        val uid = currentUser!!.uid
        key(uid) {
            AuthenticatedHealthApp(
                uid = uid,
                userEmail = currentUser!!.email,
                prefs = prefs,
            )
        }
    }
}

@Composable
private fun AuthenticatedHealthApp(
    uid: String,
    userEmail: String?,
    prefs: PreferencesManager,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: HealthViewModel = viewModel(
        key = uid,
        factory = viewModelFactory {
            initializer {
                HealthViewModel(
                    uid = uid,
                    repository = HealthRepository(context.applicationContext),
                    aiScanner = AiDocumentScanner(),
                    prefs = prefs,
                )
            }
        },
    )

    val snapshotState by viewModel.snapshotState.collectAsStateWithLifecycle()
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val aiSummary by viewModel.aiSummary.collectAsStateWithLifecycle()
    val scanLoading by viewModel.scanLoading.collectAsStateWithLifecycle()
    val pendingLabScan by viewModel.pendingLabScan.collectAsStateWithLifecycle()
    val pendingCostScan by viewModel.pendingCostScan.collectAsStateWithLifecycle()
    val pendingRxScan by viewModel.pendingRxScan.collectAsStateWithLifecycle()
    val avatarVersion by viewModel.avatarVersion.collectAsStateWithLifecycle()
    val rxFilesVersion by viewModel.rxFilesVersion.collectAsStateWithLifecycle()

    val avatarFile = remember(uid, avatarVersion) {
        AvatarStorage.existingAvatarFile(context, uid)
    }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(viewModel) {
        viewModel.toast.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val tabs = remember {
        listOf(
            NavTabItem(0, "Tổng quan", Icons.Outlined.Dashboard, Icons.Rounded.Dashboard, "tab_overview"),
            NavTabItem(1, "Huyết áp", Icons.Outlined.FavoriteBorder, Icons.Rounded.Favorite, "tab_bp"),
            NavTabItem(2, "Xét nghiệm", Icons.Outlined.Biotech, Icons.Rounded.Biotech, "tab_lab"),
            NavTabItem(3, "Đơn thuốc", Icons.Outlined.Medication, Icons.Rounded.Medication, "tab_rx"),
            NavTabItem(4, "Chi phí", Icons.Outlined.ReceiptLong, Icons.Rounded.ReceiptLong, "tab_cost"),
        )
    }
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { tabs.size })
    var showingProfile by remember { mutableStateOf(false) }
    var showAppointmentsDialog by remember { mutableStateOf(false) }
    var pendingReminderRx by remember { mutableStateOf<PrescriptionRecord?>(null) }

    val notifPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val rx = pendingReminderRx
        pendingReminderRx = null
        if (granted && rx != null && !rx.followUpDate.isNullOrBlank()) {
            viewModel.setFollowUpReminder(context, rx.id, rx.followUpDate, true)
        } else if (!granted) {
            viewModel.notify("Vui lòng cấp quyền thông báo để bật nhắc hẹn tái khám.")
        }
    }

    val handleReminderToggle: (PrescriptionRecord, Boolean) -> Unit = { rx, enable ->
        val fuDate = rx.followUpDate
        if (!fuDate.isNullOrBlank()) {
            if (enable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                !FollowUpReminderScheduler.hasNotificationPermission(context)
            ) {
                pendingReminderRx = rx
                notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                viewModel.setFollowUpReminder(context, rx.id, fuDate, enable)
            }
        }
    }

    val currentSnapshotData = (snapshotState as? UiState.Success)?.data
    val conditionLabel = currentSnapshotData?.profile?.condition?.ifBlank { "Bệnh thận mạn" } ?: "Bệnh mạn tính"
    val todayIso = LocalDate.now().toString()
    val latestRx = currentSnapshotData?.prescriptions?.maxByOrNull { it.date }
    val latestActiveFollowUp = latestRx?.takeIf {
        !it.followUpDate.isNullOrBlank() && it.followUpDate >= todayIso
    }
    val upcomingAppointmentsCount = if (latestActiveFollowUp != null) 1 else 0
    val hasActiveReminder = latestActiveFollowUp?.reminderEnabled == true

    val topTitle = if (showingProfile) "Hồ sơ & Cân nặng" else when (pagerState.currentPage) {
        0 -> "Hồ sơ sức khoẻ"
        1 -> "Huyết áp & Nhịp tim"
        2 -> "Kết quả xét nghiệm"
        3 -> "Đơn thuốc"
        else -> "Chi phí KCB"
    }

    AmbientHealthBackground {
        Scaffold(
            containerColor = Color.Transparent,
            snackbarHost = {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier.padding(bottom = if (showingProfile) 12.dp else 84.dp),
                )
            },
            bottomBar = {
                if (!showingProfile) {
                    GlossyBottomBar(
                        tabs = tabs,
                        selectedIndex = pagerState.currentPage,
                        onSelect = { idx ->
                            scope.launch { pagerState.animateScrollToPage(idx) }
                        },
                    )
                }
            },
        ) { _ ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(top = 6.dp),
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    if (!showingProfile) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = topTitle,
                                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onBackground,
                                )
                                Text(
                                    text = "Theo dõi: $conditionLabel",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            // Follow-up reminder yellow bell button (slashed when no active reminder)
                            val bellTint = Color(0xFFEAB308)
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("follow_up_button")
                                    .clip(CircleShape)
                                    .background(bellTint.copy(alpha = 0.14f))
                                    .border(1.2.dp, bellTint.copy(alpha = 0.48f), CircleShape)
                                    .clickable { showAppointmentsDialog = true },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = if (hasActiveReminder) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsOff,
                                    contentDescription = if (hasActiveReminder) "Lịch hẹn tái khám (đang bật nhắc)" else "Lịch hẹn tái khám (chưa có nhắc hẹn)",
                                    tint = bellTint,
                                    modifier = Modifier.size(23.dp),
                                )
                                if (upcomingAppointmentsCount > 0) {
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .align(Alignment.TopEnd)
                                            .padding(2.dp)
                                            .clip(CircleShape)
                                            .background(ClinicalRed),
                                    )
                                }
                            }
                            Spacer(Modifier.width(8.dp))
                            // Profile avatar button
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("profile_button")
                                    .clip(CircleShape)
                                    .background(JadePrimary.copy(alpha = 0.14f))
                                    .border(1.5.dp, JadePrimary.copy(alpha = 0.5f), CircleShape)
                                    .clickable { showingProfile = true },
                                contentAlignment = Alignment.Center,
                            ) {
                                if (avatarFile != null) {
                                    AsyncImage(
                                        model = ImageRequest.Builder(context)
                                            .data(avatarFile)
                                            .memoryCacheKey("avatar_$avatarVersion")
                                            .diskCacheKey("avatar_$avatarVersion")
                                            .crossfade(true)
                                            .build(),
                                        contentDescription = "Hồ sơ và cài đặt",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.Person,
                                        contentDescription = "Hồ sơ và cài đặt",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(24.dp),
                                    )
                                }
                            }
                        }
                    }

                    when (val state = snapshotState) {
                        is UiState.Loading -> {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                                    Spacer(Modifier.height(10.dp))
                                    Text("Đang đồng bộ hồ sơ…", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                        is UiState.Error -> {
                            Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                                Glossy3DCard {
                                    Text("Không thể tải dữ liệu", style = MaterialTheme.typography.titleMedium)
                                    Spacer(Modifier.height(6.dp))
                                    Text(state.message, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                        is UiState.Success -> {
                            val snap = state.data
                            if (showingProfile) {
                                ProfileScreen(
                                    snapshot = snap,
                                    userEmail = userEmail,
                                    avatarFile = avatarFile,
                                    avatarVersion = avatarVersion,
                                    themeMode = themeMode,
                                    onSetThemeMode = viewModel::setThemeMode,
                                    onSaveProfile = viewModel::saveProfile,
                                    onPickAvatar = { uri -> viewModel.updateAvatar(context, uri) },
                                    onSaveWeight = viewModel::saveWeight,
                                    onDeleteWeight = viewModel::deleteWeight,
                                    onExportJson = viewModel::exportBackupJson,
                                    onRestoreJson = viewModel::restoreFromJson,
                                    onSignOut = {
                                        signOutUser(credentialManager, scope)
                                    },
                                    onNotify = viewModel::notify,
                                    onBack = { showingProfile = false },
                                )
                            } else {
                                HorizontalPager(
                                    state = pagerState,
                                    modifier = Modifier.weight(1f),
                                ) { page ->
                                    when (page) {
                                        0 -> OverviewScreen(
                                            snapshot = snap,
                                            aiSummary = aiSummary,
                                            onGenerateAiSummary = viewModel::generateAiSummary,
                                            onNavigateTab = { target ->
                                                scope.launch { pagerState.animateScrollToPage(target) }
                                            },
                                            onOpenProfile = { showingProfile = true },
                                        )
                                        1 -> BloodPressureScreen(
                                            snapshot = snap,
                                            onAddBp = viewModel::addBp,
                                            onDeleteBp = viewModel::deleteBp,
                                            onImportOmron = { uri -> viewModel.importOmronCsv(context, uri) },
                                            onNotify = viewModel::notify,
                                        )
                                        2 -> LabScreen(
                                            snapshot = snap,
                                            onSaveLab = viewModel::saveLab,
                                            onDeleteLab = viewModel::deleteLab,
                                            onScanLabFile = { uri -> viewModel.scanLabFile(context, uri) },
                                        )
                                        3 -> PrescriptionScreen(
                                            uid = uid,
                                            rxFilesVersion = rxFilesVersion,
                                            snapshot = snap,
                                            onAddRx = { d, t, days, fu -> viewModel.addPrescription(d, t, days, fu) },
                                            onUpdateDays = viewModel::updateRxDays,
                                            onToggleReminder = handleReminderToggle,
                                            onDeleteRx = { id, dateIso -> viewModel.deletePrescription(context, id, dateIso) },
                                            onScanRxFile = { uri -> viewModel.scanPrescriptionFile(context, uri) },
                                            onAttachRxFile = { dateIso, uri -> viewModel.attachPrescriptionFile(context, dateIso, uri) },
                                            onDeleteRxFile = viewModel::deletePrescriptionFile,
                                        )
                                        else -> CostScreen(
                                            snapshot = snap,
                                            onSaveCostLine = viewModel::saveCostLine,
                                            onDeleteCostVisit = viewModel::deleteCostVisit,
                                            onSaveVisitDays = viewModel::saveVisitDays,
                                            onScanCostFile = { uri -> viewModel.scanCostFile(context, uri) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // AI Document Scan Overlay
                scanLoading?.let { msg ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.45f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = MaterialTheme.colorScheme.surface,
                            tonalElevation = 12.dp,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 24.dp, vertical = 20.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                            ) {
                                CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.5.dp)
                                Spacer(Modifier.width(14.dp))
                                Text(msg, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAppointmentsDialog && currentSnapshotData != null) {
        FollowUpAppointmentsDialog(
            prescriptions = currentSnapshotData.prescriptions,
            onToggleReminder = handleReminderToggle,
            onDismiss = { showAppointmentsDialog = false },
        )
    }

    pendingLabScan?.let { batch ->
        LabScanPreviewDialog(
            batch = batch,
            onConfirm = viewModel::confirmLabScan,
            onDismiss = viewModel::dismissLabScan,
        )
    }
    pendingCostScan?.let { batch ->
        CostScanPreviewDialog(
            batch = batch,
            onConfirm = viewModel::confirmCostScan,
            onDismiss = viewModel::dismissCostScan,
        )
    }
    pendingRxScan?.let { scan ->
        val existingRxDates = currentSnapshotData?.prescriptions?.map { it.date }?.toSet().orEmpty()
        RxScanPreviewDialog(
            scan = scan,
            existingDates = existingRxDates,
            onConfirm = { dateIso, daysRaw, followUpDateIso, text ->
                viewModel.confirmRxScan(context, dateIso, daysRaw, followUpDateIso, text)
            },
            onDismiss = viewModel::dismissRxScan,
        )
    }
}
