package com.edgelighting.app

import android.app.Activity
import android.os.Handler
import android.os.Looper
import com.google.android.gms.ads.MobileAds
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Google's consent message (UMP). AdMob requires it for people in Europe and some US states;
 * elsewhere it shows nothing. Ads load only once consent allows it, and the ad SDK (with the
 * Meta Audience Network adapter, which runs inside AdMob mediation) starts only then.
 */
object AdConsent {
    private val started = AtomicBoolean(false)
    private val main = Handler(Looper.getMainLooper())
    @Volatile var canShowAds = false
        private set
    private val listeners = mutableListOf<() -> Unit>()

    /** Runs [onReady] on the main thread once ads may load (straight away if they already can). */
    fun whenReady(onReady: () -> Unit) {
        if (canShowAds) onReady() else listeners += onReady
    }

    fun gather(activity: Activity) {
        val info = UserMessagingPlatform.getConsentInformation(activity)
        val params = ConsentRequestParameters.Builder().build()
        info.requestConsentInfoUpdate(activity, params, {
            UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) { _ ->
                if (info.canRequestAds()) start(activity)
            }
        }, { _ -> if (info.canRequestAds()) start(activity) })
        // Consent given on an earlier visit lets ads start straight away.
        if (info.canRequestAds()) start(activity)
    }

    /** The "Ad privacy choices" button shows only where the law asks for it. */
    fun privacyOptionsRequired(activity: Activity): Boolean =
        UserMessagingPlatform.getConsentInformation(activity).privacyOptionsRequirementStatus ==
            ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED

    fun showPrivacyOptions(activity: Activity) =
        UserMessagingPlatform.showPrivacyOptionsForm(activity) { _ -> }

    private fun start(activity: Activity) {
        if (!started.compareAndSet(false, true)) return
        val app = activity.applicationContext
        Thread {
            runCatching { MobileAds.initialize(app) { _ -> ready() } }.onFailure { ready() }
        }.start()
    }

    private fun ready() = main.post {
        canShowAds = true
        listeners.toList().forEach { it() }
        listeners.clear()
    }
}
