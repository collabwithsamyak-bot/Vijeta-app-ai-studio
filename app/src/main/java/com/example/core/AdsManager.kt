package com.example.core

import android.app.Activity
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.example.BuildConfig
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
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
    private val minQuizQuestionCount: Int = 10,
    private val minTotalCompletedQuizzes: Int = 3,
    private val minQuizzesBetweenInterstitials: Int = 2
) {
    private var lastShownMs: Long = 0L
    private var sessionCount: Int = 0

    fun canShowInterstitial(
        nowMs: Long,
        questionCount: Int,
        isAdFree: Boolean,
        flagEnabled: Boolean,
        totalCompletedQuizzes: Int = minTotalCompletedQuizzes,
        quizzesSinceLastInterstitial: Int = minQuizzesBetweenInterstitials,
        persistedLastShownMs: Long = 0L
    ): Boolean {
        if (!flagEnabled || isAdFree) return false
        if (questionCount < minQuizQuestionCount) return false
        if (totalCompletedQuizzes < minTotalCompletedQuizzes) return false
        if (quizzesSinceLastInterstitial < minQuizzesBetweenInterstitials) return false
        if (sessionCount >= maxPerSession) return false
        val effectiveLastShown = maxOf(lastShownMs, persistedLastShownMs)
        if (effectiveLastShown > 0L && (nowMs - effectiveLastShown) < cooldownMs) return false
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
    @Volatile
    private var isInitialized = false
    private var interstitialAd: InterstitialAd? = null
    private var rewardedAd: RewardedAd? = null
    private var isInterstitialLoading = false
    private var isRewardedLoading = false
    private val frequencyCapPolicy = AdFrequencyCapPolicy()
    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }

    private fun runOnMainThread(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    suspend fun initialize(context: Context) {
        if (isInitialized) return
        val appContext = context.applicationContext
        withContext(Dispatchers.IO) {
            try {
                MobileAds.initialize(appContext) { status ->
                    isInitialized = true
                    Log.d(TAG, "AdMob initialized: ${status.adapterStatusMap}")
                    runOnMainThread {
                        if (FeatureFlags.ENABLE_POST_QUIZ_INTERSTITIAL) {
                            preloadInterstitial(appContext)
                        }
                        preloadRewarded(appContext)
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "AdMob initialization failed", e)
            }
        }
    }

    fun preloadInterstitial(context: Context) {
        val unitId = BuildConfig.ADMOB_INTERSTITIAL_ID.trim()
        if (unitId.isBlank()) return
        val appContext = context.applicationContext
        runOnMainThread {
            if (isInterstitialLoading || interstitialAd != null) return@runOnMainThread
            isInterstitialLoading = true
            try {
                val adRequest = AdRequest.Builder().build()
                InterstitialAd.load(
                    appContext,
                    unitId,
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
            } catch (e: Exception) {
                isInterstitialLoading = false
                Log.w(TAG, "Interstitial ad load threw exception", e)
            }
        }
    }

    fun maybeShowPostQuizInterstitial(
        activity: Activity,
        questionCount: Int,
        isAdFree: Boolean = false,
        totalCompletedQuizzes: Int = 3,
        quizzesSinceLastInterstitial: Int = 2,
        persistedLastShownMs: Long = 0L,
        onPersistLastShown: (Long) -> Unit = {}
    ) {
        val nowMs = System.currentTimeMillis()
        if (!frequencyCapPolicy.canShowInterstitial(
                nowMs = nowMs,
                questionCount = questionCount,
                isAdFree = isAdFree,
                flagEnabled = FeatureFlags.ENABLE_POST_QUIZ_INTERSTITIAL,
                totalCompletedQuizzes = totalCompletedQuizzes,
                quizzesSinceLastInterstitial = quizzesSinceLastInterstitial,
                persistedLastShownMs = persistedLastShownMs
            )
        ) {
            return
        }
        runOnMainThread {
            val ad = interstitialAd
            if (ad != null) {
                frequencyCapPolicy.recordImpression(nowMs)
                onPersistLastShown(nowMs)
                ad.fullScreenContentCallback = object : FullScreenContentCallback() {
                    override fun onAdDismissedFullScreenContent() {
                        interstitialAd = null
                        preloadInterstitial(activity)
                    }

                    override fun onAdFailedToShowFullScreenContent(error: AdError) {
                        interstitialAd = null
                        preloadInterstitial(activity)
                    }
                }
                ad.show(activity)
            } else {
                preloadInterstitial(activity)
            }
        }
    }

    fun preloadRewarded(context: Context) {
        val unitId = BuildConfig.ADMOB_REWARDED_ID.trim()
        if (unitId.isBlank()) return
        val appContext = context.applicationContext
        runOnMainThread {
            if (isRewardedLoading || rewardedAd != null) return@runOnMainThread
            isRewardedLoading = true
            try {
                val adRequest = AdRequest.Builder().build()
                RewardedAd.load(
                    appContext,
                    unitId,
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
            } catch (e: Exception) {
                isRewardedLoading = false
                Log.w(TAG, "Rewarded ad load threw exception", e)
            }
        }
    }

    fun showRewarded(
        activity: Activity,
        onRewardEarned: () -> Unit,
        onAdDismissed: () -> Unit
    ) {
        runOnMainThread {
            val ad = rewardedAd
            if (ad != null) {
                ad.fullScreenContentCallback = object : FullScreenContentCallback() {
                    override fun onAdDismissedFullScreenContent() {
                        rewardedAd = null
                        preloadRewarded(activity)
                        onAdDismissed()
                    }

                    override fun onAdFailedToShowFullScreenContent(error: AdError) {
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
}
