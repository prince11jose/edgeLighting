package com.edgelighting.app

import android.content.ComponentName
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.switchmaterial.SwitchMaterial

class MainActivity : AppCompatActivity() {

    private lateinit var tvServiceStatus: TextView
    private lateinit var btnStartService: Button
    private lateinit var btnStopService: Button
    private lateinit var btnNotificationAccess: Button
    private lateinit var btnOverlayPermission: Button
    private lateinit var ivNotificationStatus: ImageView
    private lateinit var ivOverlayStatus: ImageView
    private lateinit var switchEnabled: SwitchMaterial
    private lateinit var btnTestBlue: Button
    private lateinit var btnTestGreen: Button
    private lateinit var btnTestRed: Button
    private lateinit var btnAdPrivacy: Button
    private lateinit var adContainer: FrameLayout
    private var adView: AdView? = null

    // Set while the switch is changed from code, so the listener doesn't act on it.
    private var updatingSwitch = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tvServiceStatus = findViewById(R.id.tvServiceStatus)
        btnStartService = findViewById(R.id.btnStartService)
        btnStopService = findViewById(R.id.btnStopService)
        btnNotificationAccess = findViewById(R.id.btnNotificationAccess)
        btnOverlayPermission = findViewById(R.id.btnOverlayPermission)
        ivNotificationStatus = findViewById(R.id.ivNotificationStatus)
        ivOverlayStatus = findViewById(R.id.ivOverlayStatus)
        switchEnabled = findViewById(R.id.switchEnabled)
        btnTestBlue = findViewById(R.id.btnTestBlue)
        btnTestGreen = findViewById(R.id.btnTestGreen)
        btnTestRed = findViewById(R.id.btnTestRed)
        btnAdPrivacy = findViewById(R.id.btnAdPrivacy)
        adContainer = findViewById(R.id.adContainer)

        btnStartService.setOnClickListener { setEnabled(true) }
        btnStopService.setOnClickListener { setEnabled(false) }
        btnNotificationAccess.setOnClickListener { explainNotificationAccess() }
        btnOverlayPermission.setOnClickListener { explainOverlay() }
        btnTestBlue.setOnClickListener { test(Color.BLUE) }
        btnTestGreen.setOnClickListener { test(Color.GREEN) }
        btnTestRed.setOnClickListener { test(Color.RED) }
        switchEnabled.setOnCheckedChangeListener { _, isChecked ->
            if (!updatingSwitch) setEnabled(isChecked)
        }
        btnAdPrivacy.setOnClickListener { AdConsent.showPrivacyOptions(this) }

        AdConsent.gather(this)
        AdConsent.whenReady { if (!isDestroyed) showBanner() }
    }

    override fun onDestroy() {
        adView?.destroy()
        adView = null
        super.onDestroy()
    }

    /** A Google AdMob banner as wide as the screen, below everything else. */
    private fun showBanner() {
        if (adView != null) return
        adContainer.post {
            val density = resources.displayMetrics.density
            val widthDp = (adContainer.width / density).toInt().takeIf { it > 0 }
                ?: (resources.displayMetrics.widthPixels / density).toInt()
            val ad = AdView(this).apply {
                adUnitId = BuildConfig.ADMOB_BANNER_ID
                setAdSize(AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(this@MainActivity, widthDp))
            }
            adContainer.addView(ad)
            ad.loadAd(AdRequest.Builder().build())
            adView = ad
            btnAdPrivacy.visibility =
                if (AdConsent.privacyOptionsRequired(this)) View.VISIBLE else View.GONE
        }
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun setEnabled(enabled: Boolean) {
        if (enabled && !hasAllPermissions()) {
            Toast.makeText(this, R.string.permissions_needed, Toast.LENGTH_LONG).show()
            refresh()
            return
        }
        Prefs.setEnabled(this, enabled)
        refresh()
    }

    private fun test(color: Int) {
        if (!EdgeOverlay.canDraw(this)) {
            explainOverlay()
            return
        }
        EdgeOverlay.show(this, color, 3000L)
    }

    // Prominent disclosure, shown before the user is sent to the system setting.
    private fun explainNotificationAccess() {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.permission_notification_title)
            .setMessage(R.string.permission_notification_message)
            .setPositiveButton(R.string.open_settings) { _, _ ->
                startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            }
            .setNegativeButton(R.string.not_now, null)
            .show()
    }

    private fun explainOverlay() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.permission_overlay_title)
            .setMessage(R.string.permission_overlay_message)
            .setPositiveButton(R.string.open_settings) { _, _ ->
                startActivity(
                    Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION)
                        .setData(Uri.parse("package:$packageName"))
                )
            }
            .setNegativeButton(R.string.not_now, null)
            .show()
    }

    private fun hasNotificationAccess(): Boolean {
        val me = ComponentName(this, EdgeNotificationListener::class.java).flattenToString()
        val enabled = Settings.Secure.getString(contentResolver, "enabled_notification_listeners")
        return enabled?.split(":")?.contains(me) == true
    }

    private fun hasAllPermissions(): Boolean = hasNotificationAccess() && EdgeOverlay.canDraw(this)

    private fun refresh() {
        val hasNotificationAccess = hasNotificationAccess()
        val hasOverlay = EdgeOverlay.canDraw(this)
        showStatus(ivNotificationStatus, btnNotificationAccess, hasNotificationAccess)
        showStatus(ivOverlayStatus, btnOverlayPermission, hasOverlay)

        val ready = hasNotificationAccess && hasOverlay
        val on = ready && Prefs.isEnabled(this)
        updatingSwitch = true
        switchEnabled.isChecked = on
        updatingSwitch = false
        switchEnabled.isEnabled = ready
        btnStartService.isEnabled = ready && !on
        btnStopService.isEnabled = on
        tvServiceStatus.setText(if (on) R.string.service_running else R.string.service_stopped)
    }

    private fun showStatus(icon: ImageView, button: Button, granted: Boolean) {
        icon.setImageResource(
            if (granted) android.R.drawable.ic_dialog_info else android.R.drawable.ic_dialog_alert
        )
        icon.setColorFilter(
            ContextCompat.getColor(
                this,
                if (granted) android.R.color.holo_green_dark else android.R.color.holo_red_dark
            )
        )
        button.setText(if (granted) R.string.permission_granted else R.string.grant_permission)
        button.isEnabled = !granted
    }
}
