package com.umdahtech.antigravityremote.ui.scanner

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.util.Size
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.FlashlightOff
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.ui.text.input.KeyboardType
import com.umdahtech.antigravityremote.network.RemoteApiClient
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage
import com.umdahtech.antigravityremote.data.SecureProfileStore
import com.umdahtech.antigravityremote.domain.PairingParser
import com.umdahtech.antigravityremote.domain.PairingResult
import com.umdahtech.antigravityremote.domain.PcProfile
import com.umdahtech.antigravityremote.network.NostrFetchResult
import com.umdahtech.antigravityremote.network.NostrSignalingClient
import com.umdahtech.antigravityremote.ui.components.SshConfigDialog
import kotlinx.coroutines.launch
import java.util.concurrent.Executors

@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QrScannerScreen(
    profileStore: SecureProfileStore,
    onBack: () -> Unit,
    onPaired: (String) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    var torchEnabled by remember { mutableStateOf(false) }
    var camera by remember { mutableStateOf<Camera?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var isResolvingNostr by remember { mutableStateOf(false) }
    var pendingSshPromptProfile by remember { mutableStateOf<PcProfile?>(null) }
    var pendingOtpProfile by remember { mutableStateOf<PcProfile?>(null) }
    var otpChallengeId by remember { mutableStateOf("") }
    var otpCodeInput by remember { mutableStateOf("") }
    var otpDeviceName by remember { mutableStateOf("${Build.MANUFACTURER} ${Build.MODEL}".trim()) }
    var otpError by remember { mutableStateOf<String?>(null) }
    var otpBusy by remember { mutableStateOf(false) }
    var scanLocked by remember { mutableStateOf(false) }

    val scope = rememberCoroutineScope()
    val nostrClient = remember { NostrSignalingClient() }
    val pairingApiClient = remember { RemoteApiClient() }

    fun startOtpFlowForProfile(resolvedProfile: PcProfile) {
        pendingOtpProfile = resolvedProfile
        otpCodeInput = ""
        otpError = null
        otpBusy = true
        scope.launch {
            val candidates = listOf(
                resolvedProfile.tunnelUrl,
                resolvedProfile.funnelUrl,
                resolvedProfile.localUrl,
                resolvedProfile.tailscaleUrl,
                resolvedProfile.baseUrl
            ).map { it.trim().trimEnd('/') }
                .filter { it.isNotBlank() }
                .distinct()

            var lastError: Throwable? = null
            var matched = false
            for (candidateUrl in candidates) {
                val attempt = pairingApiClient.requestPairingCode(
                    candidateUrl,
                    otpDeviceName.ifBlank { "Android App" }
                )
                if (attempt.isSuccess) {
                    val res = attempt.getOrThrow()
                    pendingOtpProfile = resolvedProfile.copy(baseUrl = candidateUrl)
                    otpBusy = false
                    if (res.ok && res.challengeId.isNotBlank()) {
                        otpChallengeId = res.challengeId
                    } else {
                        otpError = res.error.ifBlank { "Failed to request code." }
                    }
                    matched = true
                    break
                } else {
                    lastError = attempt.exceptionOrNull()
                }
            }

            if (!matched) {
                otpBusy = false
                otpError = lastError?.message ?: "Unable to reach PC server."
            }
        }
    }
    val analyzerExecutor = remember { Executors.newSingleThreadExecutor() }
    val scanner = remember { BarcodeScanning.getClient() }

    DisposableEffect(Unit) {
        onDispose {
            analyzerExecutor.shutdown()
            scanner.close()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Scan PC QR Code") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            val next = !torchEnabled
                            torchEnabled = next
                            camera?.cameraControl?.enableTorch(next)
                        }
                    ) {
                        Icon(
                            imageVector = if (torchEnabled) Icons.Default.FlashlightOn else Icons.Default.FlashlightOff,
                            contentDescription = "Toggle Flashlight"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Black.copy(alpha = 0.65f),
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White,
                    actionIconContentColor = Color.White
                )
            )
        }
    ) { padding ->
        if (!hasCameraPermission) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        "Camera permission is required to scan the Antigravity Remote QR code.",
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Button(onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) }) {
                        Text("Grant Camera Permission")
                    }
                }
            }
        } else {
            Box(modifier = Modifier.fillMaxSize()) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        val previewView = PreviewView(ctx)
                        val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
                        cameraProviderFuture.addListener({
                            val cameraProvider = cameraProviderFuture.get()
                            val preview = Preview.Builder().build().also {
                                it.surfaceProvider = previewView.surfaceProvider
                            }

                            @Suppress("DEPRECATION")
                            val analysis = ImageAnalysis.Builder()
                                .setTargetResolution(Size(1280, 720))
                                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                                .build()

                            analysis.setAnalyzer(analyzerExecutor) { imageProxy ->
                                if (scanLocked) {
                                    imageProxy.close()
                                    return@setAnalyzer
                                }
                                processBarcodeFrame(
                                    imageProxy = imageProxy,
                                    scanner = scanner,
                                    onCodeFound = { rawValue ->
                                        if (scanLocked) return@processBarcodeFrame
                                        when (val result = PairingParser.parse(rawValue)) {
                                            is PairingResult.Success -> {
                                                scanLocked = true
                                                errorMessage = null
                                                if (!result.needsNostrFetch) {
                                                    if (result.requiresOtp) {
                                                        startOtpFlowForProfile(result.profile)
                                                    } else {
                                                        val saved = profileStore.saveOrUpdate(result.profile)
                                                        if (result.hasSshDetails || saved.hasSshConfig) {
                                                            onPaired(saved.id)
                                                        } else {
                                                            pendingSshPromptProfile = saved
                                                        }
                                                    }
                                                } else {
                                                    isResolvingNostr = true
                                                    scope.launch {
                                                        when (
                                                            val fetch = nostrClient.fetchAndDecryptForPairing(
                                                                pairId = result.profile.pairId,
                                                                sharedSecretHex = result.profile.sharedSecret,
                                                                relays = result.profile.relays
                                                            )
                                                        ) {
                                                            is NostrFetchResult.Success -> {
                                                                val resolved = result.profile.copy(
                                                                    baseUrl = fetch.bestUrl,
                                                                    tunnelUrl = fetch.payload.tunnelUrl.orEmpty(),
                                                                    funnelUrl = fetch.payload.funnelUrl.orEmpty(),
                                                                    localUrl = fetch.payload.localUrl.orEmpty(),
                                                                    tailscaleUrl = fetch.payload.tailscaleUrl.orEmpty()
                                                                )
                                                                isResolvingNostr = false
                                                                if (result.requiresOtp) {
                                                                    startOtpFlowForProfile(resolved)
                                                                } else {
                                                                    val saved = profileStore.saveOrUpdate(resolved)
                                                                    onPaired(saved.id)
                                                                }
                                                            }
                                                            is NostrFetchResult.Failure -> {
                                                                isResolvingNostr = false
                                                                scanLocked = false
                                                                errorMessage = "${fetch.stage} failed: ${fetch.message}"
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                            is PairingResult.Failure -> {
                                                errorMessage = result.reason
                                            }
                                        }
                                    }
                                )
                            }

                            runCatching {
                                cameraProvider.unbindAll()
                                camera = cameraProvider.bindToLifecycle(
                                    lifecycleOwner,
                                    CameraSelector.DEFAULT_BACK_CAMERA,
                                    preview,
                                    analysis
                                )
                            }
                        }, ContextCompat.getMainExecutor(ctx))
                        previewView
                    }
                )

                ViewfinderOverlay(modifier = Modifier.fillMaxSize())

                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (isResolvingNostr) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(
                                text = "Fetching & decrypting server URL from Nostr relays...",
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                            )
                        }
                    }

                    errorMessage?.let { err ->
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(
                                text = err,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                            )
                        }
                    }

                    Surface(
                        color = Color.Black.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            text = "Point camera at the QR code shown by `ag-remote`",
                            color = Color.White,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                        )
                    }
                }
            }
        }
    }

    pendingOtpProfile?.let { targetProfile ->
        AlertDialog(
            onDismissRequest = {
                pendingOtpProfile = null
                scanLocked = false
            },
            title = { Text("Enter PC Pairing Code") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Enter the 6-digit One-Time Code shown in your PC terminal.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = otpDeviceName,
                        onValueChange = { otpDeviceName = it.take(48) },
                        label = { Text("Device Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = otpCodeInput,
                        onValueChange = { v -> otpCodeInput = v.filter { it.isDigit() }.take(6) },
                        label = { Text("6-Digit Code") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                    otpError?.let { err ->
                        Text(err, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !otpBusy && otpCodeInput.length == 6 && otpChallengeId.isNotBlank(),
                    onClick = {
                        otpBusy = true
                        otpError = null
                        scope.launch {
                            pairingApiClient.verifyPairingCode(targetProfile.baseUrl, otpChallengeId, otpCodeInput)
                                .onSuccess { res ->
                                    otpBusy = false
                                    if (res.ok && res.token.isNotBlank()) {
                                        val saved = profileStore.saveOrUpdate(targetProfile.copy(apiKey = res.token))
                                        pendingOtpProfile = null
                                        onPaired(saved.id)
                                    } else {
                                        otpError = res.error.ifBlank { "Invalid pairing code." }
                                    }
                                }
                                .onFailure { err ->
                                    otpBusy = false
                                    otpError = err.message ?: "Verification failed."
                                }
                        }
                    }
                ) {
                    Text(if (otpBusy) "Verifying..." else "Verify & Pair")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(
                        enabled = !otpBusy,
                        onClick = { startOtpFlowForProfile(targetProfile) }
                    ) {
                        Text("Resend")
                    }
                    TextButton(
                        onClick = {
                            pendingOtpProfile = null
                            scanLocked = false
                        }
                    ) {
                        Text("Cancel")
                    }
                }
            }
        )
    }

    pendingSshPromptProfile?.let { savedProfile ->
        SshConfigDialog(
            initialProfile = savedProfile,
            title = "Tunnel Paired! Add SSH Details?",
            skipLabel = "Skip & Connect",
            onDismiss = {
                pendingSshPromptProfile = null
                onPaired(savedProfile.id)
            },
            onSave = { updated ->
                val finalProfile = profileStore.saveOrUpdate(updated)
                pendingSshPromptProfile = null
                onPaired(finalProfile.id)
            }
        )
    }
}

@OptIn(ExperimentalGetImage::class)
private fun processBarcodeFrame(
    imageProxy: androidx.camera.core.ImageProxy,
    scanner: com.google.mlkit.vision.barcode.BarcodeScanner,
    onCodeFound: (String) -> Unit
) {
    val mediaImage = imageProxy.image
    if (mediaImage == null) {
        imageProxy.close()
        return
    }
    val image = InputImage.fromMediaImage(mediaImage, imageProxy.imageInfo.rotationDegrees)
    scanner.process(image)
        .addOnSuccessListener { barcodes ->
            val raw = barcodes.firstOrNull { !it.rawValue.isNullOrBlank() }?.rawValue
            if (raw != null) {
                onCodeFound(raw)
            }
        }
        .addOnCompleteListener {
            imageProxy.close()
        }
}

@Composable
private fun ViewfinderOverlay(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val boxSize = size.minDimension * 0.68f
        val left = (size.width - boxSize) / 2f
        val top = (size.height - boxSize) / 2f
        val rect = Rect(Offset(left, top), androidx.compose.ui.geometry.Size(boxSize, boxSize))

        drawRect(color = Color.Black.copy(alpha = 0.55f))

        drawRoundRect(
            color = Color.Transparent,
            topLeft = rect.topLeft,
            size = rect.size,
            cornerRadius = CornerRadius(24f, 24f),
            blendMode = BlendMode.Clear
        )

        drawRoundRect(
            color = Color(0xFF7CC4FF),
            topLeft = rect.topLeft,
            size = rect.size,
            cornerRadius = CornerRadius(24f, 24f),
            style = Stroke(width = 6f)
        )
    }
}
