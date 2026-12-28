package com.example.ui

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import java.util.Calendar
import java.util.TimeZone

object SpgCutoffNotifier {
    const val CHANNEL_CUTOFF = "spg_cutoff_channel"
    const val CHANNEL_SHIPMENT = "spg_shipment_channel"
    private const val PREFS_NAME = "spg_notifier_prefs"
    private const val KEY_AUTO_ENABLED = "auto_cutoff_enabled"
    private const val KEY_PERMISSION_PROMPTED = "cutoff_permission_prompted"
    private const val KEY_LAST_SHIPMENT_SIG = "last_shipment_sig"
    private const val REQUEST_CUTOFF_ALARM = 2600
    private const val NOTIF_ID_CUTOFF = 2601
    private const val NOTIF_ID_SHIPMENT = 2602

    fun isNotificationPermissionGranted(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun isAutoReminderEnabled(context: Context): Boolean {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_AUTO_ENABLED, true)
    }

    fun hasPromptedPermission(context: Context): Boolean {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_PERMISSION_PROMPTED, false)
    }

    fun markPermissionPrompted(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_PERMISSION_PROMPTED, true)
            .apply()
    }

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            val cutoffChannel = NotificationChannel(
                CHANNEL_CUTOFF,
                "Pengingat Batas Input SPG",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Notifikasi otomatis menjelang batas input penjualan pukul 00:00 WIB."
            }
            val shipmentChannel = NotificationChannel(
                CHANNEL_SHIPMENT,
                "Kiriman Barang Cabang",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Notifikasi saat gudang mengirim barang ke cabang SPG."
            }
            manager.createNotificationChannel(cutoffChannel)
            manager.createNotificationChannel(shipmentChannel)
        }
    }

    /**
     * Compute next reminder trigger time at 23:00 WIB (1 hour before the 00:00 WIB midnight cutoff).
     */
    fun nextCutoffReminderMillis(nowMillis: Long = System.currentTimeMillis()): Long {
        val wib = TimeZone.getTimeZone("Asia/Jakarta")
        val target = Calendar.getInstance(wib).apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (target.timeInMillis <= nowMillis) {
            target.add(Calendar.DAY_OF_YEAR, 1)
        }
        return target.timeInMillis
    }

    fun scheduleMidnightReminder(context: Context) {
        ensureChannels(context)
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_AUTO_ENABLED, true)
            .apply()

        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        val intent = Intent(context, SpgCutoffReceiver::class.java).apply {
            action = SpgCutoffReceiver.ACTION_CUTOFF_REMINDER
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            REQUEST_CUTOFF_ALARM,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val triggerAt = nextCutoffReminderMillis()
        alarmManager.setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            triggerAt,
            pendingIntent
        )
    }

    fun cancelMidnightReminder(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_AUTO_ENABLED, false)
            .apply()
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        val intent = Intent(context, SpgCutoffReceiver::class.java).apply {
            action = SpgCutoffReceiver.ACTION_CUTOFF_REMINDER
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            REQUEST_CUTOFF_ALARM,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        alarmManager.cancel(pendingIntent)
    }

    fun showCutoffNotification(context: Context) {
        if (!isNotificationPermissionGranted(context)) return
        ensureChannels(context)
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            context,
            NOTIF_ID_CUTOFF,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_CUTOFF)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Batas Input SPG · 00:00 WIB")
            .setContentText("Segera simpan laporan penjualan harian cabang RAMAYANA dkk sebelum jam 12 malam WIB.")
            .setStyle(
                NotificationCompat.BigTextStyle().bigText(
                    "Batas waktu input penjualan harian SPG berakhir pukul 00:00 WIB. Pastikan semua transaksi hari ini sudah tersimpan."
                )
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(openPending)
            .setAutoCancel(true)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(NOTIF_ID_CUTOFF, notification)
        }
    }

    fun notifyPendingShipmentIfNew(
        context: Context,
        signature: String,
        count: Int,
        totalQty: Long,
        storeSummary: String
    ) {
        if (count <= 0 || !isNotificationPermissionGranted(context)) return
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (prefs.getString(KEY_LAST_SHIPMENT_SIG, "") == signature) return
        prefs.edit().putString(KEY_LAST_SHIPMENT_SIG, signature).apply()

        ensureChannels(context)
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            context,
            NOTIF_ID_SHIPMENT,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_SHIPMENT)
            .setSmallIcon(android.R.drawable.ic_dialog_email)
            .setContentTitle("$count Kiriman Gudang Menunggu Konfirmasi")
            .setContentText("Total $totalQty pcs menuju $storeSummary. Ketuk untuk konfirmasi penerimaan.")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(openPending)
            .setAutoCancel(true)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(NOTIF_ID_SHIPMENT, notification)
        }
    }
}

class SpgCutoffReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_CUTOFF_REMINDER) {
            SpgCutoffNotifier.showCutoffNotification(context)
            // Re-schedule for tomorrow 23:00 WIB if still enabled
            if (SpgCutoffNotifier.isAutoReminderEnabled(context)) {
                SpgCutoffNotifier.scheduleMidnightReminder(context)
            }
        }
    }

    companion object {
        const val ACTION_CUTOFF_REMINDER = "com.example.ACTION_SPG_CUTOFF_REMINDER"
    }
}
