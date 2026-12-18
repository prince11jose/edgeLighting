package com.edgelighting.app

import android.app.Notification
import android.app.NotificationManager
import android.os.Build
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import androidx.palette.graphics.Palette

class EdgeNotificationListener : NotificationListenerService() {

    companion object {
        private const val TAG = "EdgeNotificationListener"
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        super.onNotificationPosted(sbn)
        
        sbn?.let { notification ->
            processNotification(notification)
        }
    }

    private fun processNotification(sbn: StatusBarNotification) {
        // Only the posting app's name and the notification's colour or icon are used.
        // The title and text are never read, kept or sent anywhere.
        val packageName = sbn.packageName
        if (packageName == this.packageName) return
        if (!Prefs.isEnabled(this)) return
        if (!EdgeOverlay.canDraw(this)) return

        val notification = sbn.notification
        // Skip ongoing ones (music, downloads, navigation) and group summaries,
        // which would otherwise light up the edges over and over.
        if (sbn.isOngoing) return
        if (notification.flags and Notification.FLAG_GROUP_SUMMARY != 0) return

        // Skip silent and low-importance notifications.
        val ranking = NotificationListenerService.Ranking()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N &&
            currentRanking?.getRanking(sbn.key, ranking) == true &&
            ranking.importance < NotificationManager.IMPORTANCE_DEFAULT
        ) return

        val color = extractNotificationColor(notification, packageName)
        EdgeOverlay.show(this, color)
    }

    private fun extractNotificationColor(notification: Notification, packageName: String): Int {
        // Try to get color from notification
        var color = notification.color
        
        // If no color set, try to extract from large icon
        if (color == Notification.COLOR_DEFAULT) {
            color = extractColorFromIcon(notification)
        }
        
        // If still no color, use package-specific default colors
        if (color == Notification.COLOR_DEFAULT) {
            color = ColorUtils.getPackageColor(packageName)
        }

        return visibleOnScreen(color)
    }

    /** A black or almost black light can't be seen, so very dark colours become a soft white. */
    private fun visibleOnScreen(color: Int): Int {
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(color, hsv)
        if (hsv[2] < 0.3f) return 0xFFE8EAF6.toInt()
        if (hsv[2] < 0.6f) hsv[2] = 0.6f
        return android.graphics.Color.HSVToColor(255, hsv)
    }

    private fun extractColorFromIcon(notification: Notification): Int {
        try {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return Notification.COLOR_DEFAULT
            val largeIcon = notification.getLargeIcon()
            if (largeIcon != null) {
                val drawable = largeIcon.loadDrawable(this)
                if (drawable is BitmapDrawable) {
                    var bitmap = drawable.bitmap ?: return Notification.COLOR_DEFAULT
                    // Palette can't read the pixels of a hardware bitmap, so copy it first.
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                        bitmap.config == Bitmap.Config.HARDWARE
                    ) {
                        bitmap = bitmap.copy(Bitmap.Config.ARGB_8888, false)
                            ?: return Notification.COLOR_DEFAULT
                    }
                    return extractDominantColor(bitmap)
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to extract color from icon", e)
        }
        return Notification.COLOR_DEFAULT
    }

    private fun extractDominantColor(bitmap: Bitmap): Int {
        return try {
            val palette = Palette.from(bitmap).generate()
            palette.dominantSwatch?.rgb 
                ?: palette.vibrantSwatch?.rgb 
                ?: palette.darkVibrantSwatch?.rgb 
                ?: Notification.COLOR_DEFAULT
        } catch (e: Exception) {
            Log.w(TAG, "Failed to generate palette", e)
            Notification.COLOR_DEFAULT
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        super.onNotificationRemoved(sbn)
        // Handle notification removal if needed
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        Log.d(TAG, "Notification listener connected")
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        Log.d(TAG, "Notification listener disconnected")
    }
}
