package com.example.ui.components

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.BuildConfig
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.LoadAdError

@Composable
fun AdaptiveBannerAd(
    isAdFree: Boolean = false,
    modifier: Modifier = Modifier
) {
    val bannerUnitId = BuildConfig.ADMOB_BANNER_ID.trim()
    val context = LocalContext.current
    val isOnline = remember(context) { isDeviceOnline(context) }
    if (isAdFree || bannerUnitId.isBlank() || !isOnline) return

    var adHeight by remember { mutableStateOf(0.dp) }
    val density = LocalDensity.current

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(adHeight)
    ) {
        val widthDp = maxWidth.value.toInt().coerceAtLeast(320)
        val adaptiveSize = remember(context, widthDp) {
            runCatching {
                AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(context, widthDp)
            }.getOrDefault(AdSize.BANNER)
        }
        val expectedHeightDp = with(density) {
            val hPx = adaptiveSize.getHeightInPixels(context)
            if (hPx > 0) hPx.toDp() else adaptiveSize.height.dp
        }.coerceAtLeast(50.dp)

        AndroidView(
            modifier = Modifier.fillMaxWidth(),
            factory = { ctx ->
                AdView(ctx).apply {
                    runCatching {
                        setAdUnitId(bannerUnitId)
                        setAdSize(adaptiveSize)
                        adListener = object : AdListener() {
                            override fun onAdLoaded() {
                                super.onAdLoaded()
                                adHeight = expectedHeightDp
                            }

                            override fun onAdFailedToLoad(error: LoadAdError) {
                                super.onAdFailedToLoad(error)
                                adHeight = 0.dp
                            }
                        }
                        loadAd(AdRequest.Builder().build())
                    }
                }
            }
        )
    }
}

private fun isDeviceOnline(context: Context): Boolean {
    return runCatching {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }.getOrDefault(false)
}
