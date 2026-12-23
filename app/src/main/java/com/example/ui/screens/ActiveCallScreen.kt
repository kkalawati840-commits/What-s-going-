package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.model.CallRecord
import com.example.ui.components.CipherAvatar
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.StatusDanger
import kotlinx.coroutines.delay
import java.util.Locale

@Composable
fun ActiveCallScreen(
    currentUid: String,
    call: CallRecord?,
    onEndCall: (durationSec: Long) -> Unit,
    onToggleVideo: (durationSec: Long, toVideo: Boolean) -> Unit
) {
    BackHandler { /* Require explicit End Call button */ }

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var isMuted by remember { mutableStateOf(false) }
    var isSpeaker by remember { mutableStateOf(true) }
    var useFrontCamera by remember { mutableStateOf(true) }
    var elapsedSec by remember { mutableIntStateOf(0) }
    var isVideoActive by remember(call?.callType) { mutableStateOf(call?.callType == "VIDEO") }

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { perms ->
        hasCameraPermission = perms[Manifest.permission.CAMERA] == true
    }

    LaunchedEffect(Unit) {
        if (isVideoActive && !hasCameraPermission) {
            permLauncher.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
        }
    }

    LaunchedEffect(call?.status) {
        if (call?.status == "ENDED" || call?.status == "DECLINED") {
            onEndCall(elapsedSec.toLong())
        }
    }

    LaunchedEffect(Unit) {
        while (true) {
            delay(1000L)
            elapsedSec += 1
        }
    }

    val isOutgoing = call?.callerId == currentUid
    val peerName = if (isOutgoing) call?.calleeName ?: "Cipher Contact" else call?.callerName ?: "Cipher Contact"
    val peerColor = if (isOutgoing) call?.calleeAvatarColor ?: "#10B981" else call?.callerAvatarColor ?: "#10B981"

    val pulse = rememberInfiniteTransition(label = "call_pulse")
    val ringScale by pulse.animateFloat(
        initialValue = 1f,
        targetValue = 1.28f,
        animationSpec = infiniteRepeatable(tween(1100), RepeatMode.Reverse),
        label = "ring_scale"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF041410), Color(0xFF081F1A), Color(0xFF030B09))
                )
            )
    ) {
        if (isVideoActive && hasCameraPermission) {
            AndroidView(
                factory = { ctx ->
                    PreviewView(ctx).apply {
                        scaleType = PreviewView.ScaleType.FILL_CENTER
                    }
                },
                update = { previewView ->
                    val providerFuture = ProcessCameraProvider.getInstance(context)
                    providerFuture.addListener({
                        runCatching {
                            val provider = providerFuture.get()
                            val preview = Preview.Builder().build().also {
                                it.setSurfaceProvider(previewView.surfaceProvider)
                            }
                            val selector = if (useFrontCamera) {
                                CameraSelector.DEFAULT_FRONT_CAMERA
                            } else {
                                CameraSelector.DEFAULT_BACK_CAMERA
                            }
                            provider.unbindAll()
                            provider.bindToLifecycle(lifecycleOwner, selector, preview)
                        }
                    }, ContextCompat.getMainExecutor(context))
                },
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.25f))
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = Color.Black.copy(alpha = 0.45f)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Default.Lock, null, tint = Color(0xFF10D98F), modifier = Modifier.size(14.dp))
                    Text(
                        "End-to-end encrypted ${if (isVideoActive) "video" else "voice"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White
                    )
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (!isVideoActive || !hasCameraPermission) {
                    Box(contentAlignment = Alignment.Center) {
                        Box(
                            modifier = Modifier
                                .size(152.dp)
                                .scale(ringScale)
                                .clip(CircleShape)
                                .border(2.dp, Color(0xFF10D98F).copy(alpha = 0.35f), CircleShape)
                        )
                        CipherAvatar(peerName, peerColor, size = 116.dp)
                    }
                    Spacer(Modifier.height(22.dp))
                }
                Text(peerName, style = MaterialTheme.typography.headlineMedium, color = Color.White)
                Spacer(Modifier.height(6.dp))
                Text(
                    text = when (call?.status) {
                        "RINGING" -> "Ringing securely..."
                        "ACCEPTED" -> String.format(Locale.US, "%02d:%02d", elapsedSec / 60, elapsedSec % 60)
                        else -> "Connecting..."
                    },
                    fontFamily = JetBrainsMonoFontFamily,
                    style = MaterialTheme.typography.titleMedium,
                    color = Color(0xFF6EE7B7)
                )
            }

            Surface(
                shape = RoundedCornerShape(30.dp),
                color = Color(0xCC0D1E1A),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { isMuted = !isMuted },
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(if (isMuted) Color.White else Color.White.copy(alpha = 0.14f))
                    ) {
                        Icon(
                            if (isMuted) Icons.Default.MicOff else Icons.Default.Mic,
                            contentDescription = "Mute toggle",
                            tint = if (isMuted) Color.Black else Color.White
                        )
                    }
                    IconButton(
                        onClick = {
                            val next = !isVideoActive
                            isVideoActive = next
                            if (next && !hasCameraPermission) {
                                permLauncher.launch(arrayOf(Manifest.permission.CAMERA))
                            }
                            call?.id?.let { onToggleVideo(elapsedSec.toLong(), next) }
                        },
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(if (isVideoActive) Color.White else Color.White.copy(alpha = 0.14f))
                    ) {
                        Icon(
                            if (isVideoActive) Icons.Default.Videocam else Icons.Default.VideocamOff,
                            contentDescription = "Toggle video",
                            tint = if (isVideoActive) Color.Black else Color.White
                        )
                    }
                    if (isVideoActive) {
                        IconButton(
                            onClick = { useFrontCamera = !useFrontCamera },
                            modifier = Modifier
                                .size(52.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.14f))
                        ) {
                            Icon(Icons.Default.Cameraswitch, contentDescription = "Switch camera", tint = Color.White)
                        }
                    } else {
                        IconButton(
                            onClick = { isSpeaker = !isSpeaker },
                            modifier = Modifier
                                .size(52.dp)
                                .clip(CircleShape)
                                .background(if (isSpeaker) Color.White else Color.White.copy(alpha = 0.14f))
                        ) {
                            Icon(
                                Icons.Default.VolumeUp,
                                contentDescription = "Speaker toggle",
                                tint = if (isSpeaker) Color.Black else Color.White
                            )
                        }
                    }
                    IconButton(
                        onClick = { onEndCall(elapsedSec.toLong()) },
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(StatusDanger)
                            .testTag("end_call_button")
                    ) {
                        Icon(Icons.Default.CallEnd, contentDescription = "End call", tint = Color.White)
                    }
                }
            }
        }
    }
}
