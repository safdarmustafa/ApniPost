package com.apnipost.app

import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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

class MainActivity : ComponentActivity(), CFSubscriptionResponseCallback {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        HomeStartupRegistration.install()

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
