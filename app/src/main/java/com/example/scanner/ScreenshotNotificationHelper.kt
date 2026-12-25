package com.example.scanner

import android.Manifest
import android.app.Notification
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
import com.example.data.local.ExpenseStatus
import com.example.data.local.MoneyUtils

object ScreenshotNotificationHelper {

    const val CHANNEL_MONITOR = "snap_ledger_monitor"
    const val CHANNEL_RECEIPT = "snap_ledger_receipt"
    const val MONITOR_NOTIFICATION_ID = 1001
    const val EXTRA_EXPENSE_ID = "extra_expense_id"

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            val monitorChannel = NotificationChannel(
                CHANNEL_MONITOR,
                context.getString(R.string.notif_channel_monitor_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = context.getString(R.string.notif_channel_monitor_desc)
                setShowBadge(false)
            }

            val receiptChannel = NotificationChannel(
                CHANNEL_RECEIPT,
                context.getString(R.string.notif_channel_receipt_name),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = context.getString(R.string.notif_channel_receipt_desc)
            }

            manager.createNotificationChannel(monitorChannel)
            manager.createNotificationChannel(receiptChannel)
        }
    }

    fun buildMonitorNotification(context: Context): Notification {
        ensureChannels(context)
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pending = PendingIntent.getActivity(
            context,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(context, CHANNEL_MONITOR)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(context.getString(R.string.notif_monitor_title))
            .setContentText(context.getString(R.string.notif_monitor_text))
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(pending)
            .build()
    }

    fun postReceiptDetectedNotification(
        context: Context,
        expenseId: Long,
        amountCents: Long,
        merchant: String,
        category: String,
        status: ExpenseStatus
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        ensureChannels(context)
        val amountStr = MoneyUtils.formatCents(amountCents)
        val (title, body) = when (status) {
            ExpenseStatus.CONFIRMED -> "已自动记账 $amountStr · $category" to "$merchant · 点击核对原图或修改"
            ExpenseStatus.REFUND -> "识别到退款 $amountStr" to "$merchant · 点击查看详情"
            else -> "识别到疑似支出 $amountStr" to "$merchant ($category) · 点击确认入账"
        }

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_EXPENSE_ID, expenseId)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            expenseId.toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_RECEIPT)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(body)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify((2000 + expenseId).toInt(), notification)
        }
    }
}
