package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Biotech
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Medication
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import coil.compose.AsyncImage
import com.example.R
import com.example.data.attemptAutoSignIn
import com.example.data.onGoogleSignInClicked
import com.example.ui.components.GlossyPrimaryButton
import com.example.ui.theme.ClinicalBlue
import com.example.ui.theme.ClinicalGreen
import com.example.ui.theme.ClinicalRed
import com.example.ui.theme.JadeBright
import com.example.ui.theme.JadeLight
import com.example.ui.theme.JadePrimary

@Composable
fun AuthScreen(
    onAuthSuccess: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        attemptAutoSignIn(
            context = context,
            credentialManager = credentialManager,
            onAuthSuccess = onAuthSuccess,
            onUnauthenticated = {},
            scope = scope,
        )
    }

    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_auth_hero_1798330803766)
    } else null

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF06211F), Color(0xFF0B3B36), Color(0xFF061B1A))
                )
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(10.dp))

            // Hero 3D glossy card image
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .shadow(24.dp, RoundedCornerShape(28.dp), ambientColor = JadeBright.copy(alpha = 0.45f), spotColor = JadeBright.copy(alpha = 0.45f))
                    .clip(RoundedCornerShape(28.dp))
                    .border(
                        1.5.dp,
                        Brush.linearGradient(listOf(Color.White.copy(alpha = 0.55f), JadeBright.copy(alpha = 0.25f))),
                        RoundedCornerShape(28.dp),
                    )
            ) {
                AsyncImage(
                    model = R.drawable.img_auth_hero_1798330803766,
                    contentDescription = "Hình minh họa Hồ sơ sức khoẻ 3D",
                    placeholder = previewPainter,
                    error = previewPainter,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            Spacer(Modifier.height(24.dp))

            // App Brand Title
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(JadeBright)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "QUẢN LÝ SỨC KHỎE MẠN TÍNH",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = JadeBright,
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Hồ sơ sức khoẻ",
                style = MaterialTheme.typography.displaySmall,
                color = Color.White,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Theo dõi huyết áp, xét nghiệm, đơn thuốc, lịch tái khám, chi phí KCB và quét ảnh phiếu khám thông minh.",
                style = MaterialTheme.typography.bodyMedium,
                color = Color(0xFFB7DDD6),
                textAlign = TextAlign.Center,
            )

            Spacer(Modifier.height(22.dp))

            // Feature highlights 2x2 glass tiles
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AuthFeaturePill(Icons.Rounded.Favorite, "Huyết áp & Omron", ClinicalRed, Modifier.weight(1f))
                AuthFeaturePill(Icons.Rounded.Biotech, "Xét nghiệm theo giới", JadeBright, Modifier.weight(1f))
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AuthFeaturePill(Icons.Rounded.Medication, "Đơn thuốc & Hẹn khám", ClinicalGreen, Modifier.weight(1f))
                AuthFeaturePill(Icons.Rounded.ReceiptLong, "Chi phí & AI Scan", ClinicalBlue, Modifier.weight(1f))
            }

            Spacer(Modifier.height(28.dp))

            // Auth Action Card
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(26.dp))
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.White.copy(alpha = 0.14f), Color.White.copy(alpha = 0.06f))
                        )
                    )
                    .border(
                        1.2.dp,
                        Brush.linearGradient(listOf(Color.White.copy(alpha = 0.35f), JadeBright.copy(alpha = 0.18f))),
                        RoundedCornerShape(26.dp),
                    )
                    .padding(20.dp),
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = JadeBright,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "Dữ liệu sức khỏe đồng bộ riêng tư theo tài khoản Google",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFD6EEE9),
                        )
                    }
                    Spacer(Modifier.height(16.dp))

                    if (isLoading) {
                        CircularProgressIndicator(
                            color = JadeBright,
                            modifier = Modifier.size(34.dp),
                            strokeWidth = 3.dp,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text("Đang kết nối Google…", style = MaterialTheme.typography.bodySmall, color = Color.White)
                    } else {
                        GlossyPrimaryButton(
                            text = "Đăng nhập với Google",
                            icon = Icons.Rounded.AutoAwesome,
                            onClick = {
                                errorMsg = null
                                isLoading = true
                                onGoogleSignInClicked(
                                    context = context,
                                    credentialManager = credentialManager,
                                    onAuthSuccess = {
                                        isLoading = false
                                        onAuthSuccess()
                                    },
                                    onAuthError = { msg ->
                                        isLoading = false
                                        errorMsg = msg
                                    },
                                    scope = scope,
                                    onAuthCancelled = { isLoading = false },
                                )
                            },
                            modifier = Modifier.fillMaxWidth(),
                            testTag = "google_sign_in_button",
                            tintStart = JadeLight,
                            tintEnd = JadePrimary,
                        )
                    }

                    if (!errorMsg.isNullOrBlank()) {
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = errorMsg!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFFCA5A5),
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }

            Spacer(Modifier.height(18.dp))
            Text(
                text = "Gợi ý trong ứng dụng chỉ mang tính tham khảo, không thay thế tư vấn bác sĩ.",
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFF83AEA7),
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun AuthFeaturePill(
    icon: ImageVector,
    label: String,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White.copy(alpha = 0.08f))
            .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(16.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = Color.White,
            maxLines = 1,
        )
    }
}
