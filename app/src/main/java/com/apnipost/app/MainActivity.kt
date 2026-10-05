package com.apnipost.app

import android.graphics.Color as AndroidColor
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.core.graphics.drawable.toDrawable
import com.apnipost.app.core.navigation.AppNavHost
import com.apnipost.app.core.theme.ApniPostTheme
import com.apnipost.app.features.home.data.startup.HomeStartupRegistration
import com.apnipost.app.features.subscription.checkout.SubscriptionCheckoutBridge
import com.apnipost.app.features.subscription.checkout.SubscriptionPaymentDebug
import com.cashfree.pg.api.CFPaymentGatewayService
import com.cashfree.pg.core.api.callback.CFSubscriptionResponseCallback
import com.cashfree.pg.core.api.exception.CFException
import com.cashfree.pg.core.api.utils.CFErrorResponse
import com.cashfree.pg.core.api.utils.CFSubscriptionResponse

/** Same translucent white scrim AndroidX uses for light 3-button navigation bars. */
private val LightNavigationBarScrim = AndroidColor.argb(0xE6, 0xFF, 0xFF, 0xFF)

class MainActivity : ComponentActivity(), CFSubscriptionResponseCallback {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Always dark status/navigation icons on the white UI, even when the phone
        // is in dark mode (the default "auto" style would make them white/invisible).
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(
                AndroidColor.TRANSPARENT,
                AndroidColor.TRANSPARENT,
            ),
            navigationBarStyle = SystemBarStyle.light(
                LightNavigationBarScrim,
                LightNavigationBarScrim,
            ),
        )
        HomeStartupRegistration.install()
        if (savedInstanceState != null) {
            // Restored (rotation / process death): Splash is already popped, so it
            // will not swap the blue splash window background back to white.
            window.setBackgroundDrawable(AndroidColor.WHITE.toDrawable())
        }

        try {
            CFPaymentGatewayService.getInstance().setSubscriptionCheckoutCallback(this)
        } catch (e: CFException) {
            Log.e(TAG, "Failed to register Cashfree subscription callback", e)
        }

        setContent {
            ApniPostTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = Color.Transparent,
                ) {
                    AppNavHost()
                }
            }
        }
    }

    override fun onSubscriptionVerify(cfSubscriptionResponse: CFSubscriptionResponse) {
        SubscriptionPaymentDebug.ensureTimeline("VERIFY")
        SubscriptionPaymentDebug.log(
            "VERIFY CALLBACK RECEIVED subscriptionId=${cfSubscriptionResponse.subscriptionId}",
        )
        SubscriptionCheckoutBridge.onSubscriptionVerify(cfSubscriptionResponse)
    }

    override fun onSubscriptionFailure(cfErrorResponse: CFErrorResponse) {
        SubscriptionPaymentDebug.ensureTimeline("FAILURE")
        SubscriptionPaymentDebug.log(
            "FAILURE CALLBACK RECEIVED message=${cfErrorResponse.message}",
        )
        SubscriptionCheckoutBridge.onSubscriptionFailure(cfErrorResponse)
    }

    companion object {
        private const val TAG = "MainActivity"
    }
}
