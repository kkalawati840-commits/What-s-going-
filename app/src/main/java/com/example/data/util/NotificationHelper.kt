package com.example.data.util

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

class NotificationHelper(private val context: Context) {
    private val appContext = context.applicationContext

    init {
        ensureChannels()
    }

    private fun ensureChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = appContext.getSystemService(NotificationManager::class.java) ?: return
        val channels = listOf(
            NotificationChannel(
                CHANNEL_MESSAGES,
                appContext.getString(R.string.notif_channel_messages),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Incoming end-to-end encrypted messages"
            },
            NotificationChannel(
                CHANNEL_CALLS,
                appContext.getString(R.string.notif_channel_calls),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Incoming voice and video calls"
            },
            NotificationChannel(
                CHANNEL_REQUESTS,
                appContext.getString(R.string.notif_channel_requests),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "New friend requests"
            }
        )
        channels.forEach { nm.createNotificationChannel(it) }
    }

    private fun canNotify(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    private fun launchIntent(): PendingIntent {
        val intent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            appContext,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun showMessageAlert(senderName: String, preview: String, hidePreview: Boolean) {
        if (!canNotify()) return
        val text = if (hidePreview) "New encrypted message" else preview
        val notification = NotificationCompat.Builder(appContext, CHANNEL_MESSAGES)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(senderName)
            .setContentText(text)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(launchIntent())
            .build()
        runCatching {
            NotificationManagerCompat.from(appContext).notify(senderName.hashCode(), notification)
        }
    }

    fun showIncomingCallAlert(callerName: String, isVideo: Boolean) {
        if (!canNotify()) return
        val kind = if (isVideo) "video" else "voice"
        val notification = NotificationCompat.Builder(appContext, CHANNEL_CALLS)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Incoming $kind call")
            .setContentText("$callerName · End-to-end encrypted")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setAutoCancel(true)
            .setContentIntent(launchIntent())
            .build()
        runCatching {
            NotificationManagerCompat.from(appContext).notify(CALL_NOTIF_ID, notification)
        }
    }

    fun showFriendRequestAlert(fromName: String, fromHandle: String) {
        if (!canNotify()) return
        val notification = NotificationCompat.Builder(appContext, CHANNEL_REQUESTS)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("New friend request")
            .setContentText("$fromName (@$fromHandle) wants to connect")
            .setAutoCancel(true)
            .setContentIntent(launchIntent())
            .build()
        runCatching {
            NotificationManagerCompat.from(appContext).notify(fromHandle.hashCode() + 1000, notification)
        }
    }

    companion object {
        const val CHANNEL_MESSAGES = "cipherchat_messages"
        const val CHANNEL_CALLS = "cipherchat_calls"
        const val CHANNEL_REQUESTS = "cipherchat_requests"
        private const val CALL_NOTIF_ID = 777001
    }
}
