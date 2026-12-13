package com.example.core

import android.app.Activity
import android.content.Context
import android.util.Log
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class AdFrequencyCapPolicy(
    private val cooldownMs: Long = 10L * 60L * 1000L,
    private val maxPerSession: Int = 3,
    private val minQuizQuestionCount: Int = 10
) {
    private var lastShownMs: Long = 0L
    private var sessionCount: Int = 0

    fun canShowInterstitial(
        nowMs: Long,
        questionCount: Int,
        isAdFree: Boolean,
        flagEnabled: Boolean
    ): Boolean {
        if (!flagEnabled || isAdFree) return false
        if (questionCount < minQuizQuestionCount) return false
        if (sessionCount >= maxPerSession) return false
        if (lastShownMs > 0L && (nowMs - lastShownMs) < cooldownMs) return false
        return true
    }

    fun recordImpression(nowMs: Long) {
        lastShownMs = nowMs
        sessionCount += 1
    }

    fun getSessionCount(): Int = sessionCount
}

object AdsManager {
    private const val TAG = "AdsManager"
    private var isInitialized = false
    private var interstitialAd: InterstitialAd? = null
    private var rewardedAd: RewardedAd? = null
    private var isInterstitialLoading = false
    private var isRewardedLoading = false
    private val frequencyCapPolicy = AdFrequencyCapPolicy()

    // Test Ad Unit IDs (replace with production IDs for release if needed)
    private const val TEST_INTERSTITIAL_ID = "ca-app-pub-3940256099942544/1033173712"
    private const val TEST_REWARDED_ID = "ca-app-pub-3940256099942544/5224354917"

    suspend fun initialize(context: Context) {
        if (isInitialized) return
        withContext(Dispatchers.IO) {
            try {
                MobileAds.initialize(context) { status ->
                    isInitialized = true
                    Log.d(TAG, "AdMob initialized: ${status.adapterStatusMap}")
                }
                preloadInterstitial(context)
                preloadRewarded(context)
            } catch (e: Exception) {
                Log.e(TAG, "AdMob initialization failed", e)
            }
        }
    }

    fun preloadInterstitial(context: Context) {
        if (isInterstitialLoading || interstitialAd != null) return
        isInterstitialLoading = true
        val adRequest = AdRequest.Builder().build()
        InterstitialAd.load(
            context.applicationContext,
            TEST_INTERSTITIAL_ID,
            adRequest,
            object : InterstitialAdLoadCallback() {
                override fun onAdLoaded(ad: InterstitialAd) {
                    interstitialAd = ad
                    isInterstitialLoading = false
                    Log.d(TAG, "Interstitial ad loaded successfully.")
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    interstitialAd = null
                    isInterstitialLoading = false
                    Log.w(TAG, "Interstitial ad failed to load: ${error.message}")
                }
            }
        )
    }

    fun maybeShowPostQuizInterstitial(
        activity: Activity,
        questionCount: Int,
        isAdFree: Boolean = false,
        onPersistLastShown: (Long) -> Unit = {}
    ) {
        val nowMs = System.currentTimeMillis()
        if (!frequencyCapPolicy.canShowInterstitial(
                nowMs = nowMs,
                questionCount = questionCount,
                isAdFree = isAdFree,
                flagEnabled = FeatureFlags.ENABLE_POST_QUIZ_INTERSTITIAL
            )
        ) {
            return
        }
        val ad = interstitialAd
        if (ad != null) {
            frequencyCapPolicy.recordImpression(nowMs)
            onPersistLastShown(nowMs)
            ad.fullScreenContentCallback = object : com.google.android.gms.ads.FullScreenContentCallback() {
                override fun onAdDismissedFullScreenContent() {
                    interstitialAd = null
                    preloadInterstitial(activity)
                }

                override fun onAdFailedToShowFullScreenContent(error: com.google.android.gms.ads.AdError) {
                    interstitialAd = null
                    preloadInterstitial(activity)
                }
            }
            ad.show(activity)
        } else {
            preloadInterstitial(activity)
        }
    }

    fun showInterstitial(
        activity: Activity,
        onAdDismissed: () -> Unit
    ) {
        val ad = interstitialAd
        if (ad != null) {
            ad.fullScreenContentCallback = object : com.google.android.gms.ads.FullScreenContentCallback() {
                override fun onAdDismissedFullScreenContent() {
                    interstitialAd = null
                    preloadInterstitial(activity)
                    onAdDismissed()
                }

                override fun onAdFailedToShowFullScreenContent(error: com.google.android.gms.ads.AdError) {
                    interstitialAd = null
                    preloadInterstitial(activity)
                    onAdDismissed()
                }
            }
            ad.show(activity)
        } else {
            preloadInterstitial(activity)
            onAdDismissed()
        }
    }

    fun preloadRewarded(context: Context) {
        if (isRewardedLoading || rewardedAd != null) return
        isRewardedLoading = true
        val adRequest = AdRequest.Builder().build()
        RewardedAd.load(
            context.applicationContext,
            TEST_REWARDED_ID,
            adRequest,
            object : RewardedAdLoadCallback() {
                override fun onAdLoaded(ad: RewardedAd) {
                    rewardedAd = ad
                    isRewardedLoading = false
                    Log.d(TAG, "Rewarded ad loaded successfully.")
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    rewardedAd = null
                    isRewardedLoading = false
                    Log.w(TAG, "Rewarded ad failed to load: ${error.message}")
                }
            }
        )
    }

    fun showRewarded(
        activity: Activity,
        onRewardEarned: () -> Unit,
        onAdDismissed: () -> Unit
    ) {
        val ad = rewardedAd
        if (ad != null) {
            ad.fullScreenContentCallback = object : com.google.android.gms.ads.FullScreenContentCallback() {
                override fun onAdDismissedFullScreenContent() {
                    rewardedAd = null
                    preloadRewarded(activity)
                    onAdDismissed()
                }

                override fun onAdFailedToShowFullScreenContent(error: com.google.android.gms.ads.AdError) {
                    rewardedAd = null
                    preloadRewarded(activity)
                    onAdDismissed()
                }
            }
            ad.show(activity) { reward ->
                Log.d(TAG, "User earned reward: ${reward.type} ${reward.amount}")
                onRewardEarned()
            }
        } else {
            preloadRewarded(activity)
            onAdDismissed()
        }
    }
}
