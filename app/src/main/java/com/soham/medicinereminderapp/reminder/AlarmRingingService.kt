package com.soham.medicinereminderapp.reminder

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import com.soham.medicinereminderapp.R

class AlarmRingingService : Service() {

    companion object {
        const val ACTION_START =
            "com.soham.medicinereminderapp.START_ALARM_RINGING"

        const val ACTION_STOP =
            "com.soham.medicinereminderapp.STOP_ALARM_RINGING"

        private const val CHANNEL_ID = "medicine_alarm_sound"
        private const val NOTIFICATION_ID = 7301
        private const val TAG = "AlarmRingingService"

        private const val PREFS_NAME = "medora_alarm_preferences"
        private const val KEY_RINGTONE_URI = "selected_alarm_ringtone_uri"
    }

    private var mediaPlayer: MediaPlayer? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int
    ): Int {

        when (intent?.action) {

            ACTION_STOP -> {
                stopRinging()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }

            ACTION_START -> {
                val medicineName =
                    intent.getStringExtra("medicineName")
                        ?: "Your medicine"

                startForeground(
                    NOTIFICATION_ID,
                    buildNotification(medicineName)
                )

                startRinging()
            }
        }

        return START_NOT_STICKY
    }

    private fun startRinging() {
        // Prevent duplicate playback.
        if (mediaPlayer?.isPlaying == true) return

        stopRinging()

        try {
            val alarmUri = getSelectedRingtoneUri()

            val player = MediaPlayer()

            mediaPlayer = player

            player.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(
                        AudioAttributes.CONTENT_TYPE_SONIFICATION
                    )
                    .build()
            )

            player.setDataSource(applicationContext, alarmUri)

            player.isLooping = true

            player.setOnErrorListener { _, what, extra ->
                Log.e(
                    TAG,
                    "Alarm playback error: what=$what, extra=$extra"
                )

                stopRinging()
                true
            }

            player.setOnPreparedListener { preparedPlayer ->
                if (mediaPlayer === preparedPlayer) {
                    try {
                        preparedPlayer.start()
                    } catch (e: Exception) {
                        Log.e(TAG, "Unable to play alarm", e)
                        stopRinging()
                    }
                }
            }

            player.prepareAsync()

        } catch (e: Exception) {
            Log.e(TAG, "Unable to start alarm sound", e)
            stopRinging()
        }
    }

    private fun getSelectedRingtoneUri(): Uri {
        val preferences = getSharedPreferences(
            PREFS_NAME,
            Context.MODE_PRIVATE
        )

        val savedUri = preferences.getString(
            KEY_RINGTONE_URI,
            null
        )

        if (!savedUri.isNullOrBlank()) {
            try {
                return Uri.parse(savedUri)
            } catch (e: Exception) {
                Log.w(TAG, "Saved ringtone URI is invalid", e)
            }
        }

        return RingtoneManager.getDefaultUri(
            RingtoneManager.TYPE_ALARM
        ) ?: RingtoneManager.getDefaultUri(
            RingtoneManager.TYPE_RINGTONE
        ) ?: RingtoneManager.getDefaultUri(
            RingtoneManager.TYPE_NOTIFICATION
        ) ?: throw IllegalStateException(
            "No default alarm ringtone is available"
        )
    }

    private fun stopRinging() {
        val player = mediaPlayer
        mediaPlayer = null

        try {
            player?.setOnPreparedListener(null)
            player?.setOnErrorListener(null)

            if (player != null) {
                if (player.isPlaying) {
                    player.stop()
                }

                player.reset()
                player.release()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error while stopping alarm sound", e)
        }
    }

    private fun buildNotification(
        medicineName: String
    ): Notification {

        val stopIntent = Intent(
            this,
            AlarmRingingService::class.java
        ).apply {
            action = ACTION_STOP
        }

        val stopPendingIntent = PendingIntent.getService(
            this,
            7302,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or
                    PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Medicine alarm ringing")
            .setContentText("Time to take $medicineName")
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setOngoing(true)
            .setSilent(true)
            .addAction(
                0,
                "Stop alarm",
                stopPendingIntent
            )
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {

            val channel = NotificationChannel(
                CHANNEL_ID,
                "Medicine Alarm Sound",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description =
                    "Ongoing medicine alarm with a stop action."

                setSound(null, null)
                setShowBadge(false)
            }

            val manager = getSystemService(
                Context.NOTIFICATION_SERVICE
            ) as NotificationManager

            manager.createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        stopRinging()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}