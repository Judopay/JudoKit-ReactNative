package com.judopay.judokit.reactnative

import android.app.Activity
import android.app.Application
import android.os.Bundle
import androidx.activity.ComponentActivity
import com.facebook.react.bridge.LifecycleEventListener
import com.facebook.react.bridge.Promise
import com.facebook.react.bridge.ReactApplicationContext
import com.facebook.react.bridge.ReadableMap
import com.facebook.react.bridge.UiThreadUtil
import com.facebook.react.common.LifecycleState
import com.judopay.judokit.android.Judo
import com.judopay.judokit.android.api.factory.JudoApiServiceFactory
import com.judopay.judokit.android.api.model.response.JudoApiCallResult
import com.judopay.judokit.android.api.model.response.Receipt
import com.judopay.judokit.android.api.model.response.toJudoResult
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response

class JudoKitReactNativeModuleImpl(
  private val reactContext: ReactApplicationContext,
) {
  private val listener =
    JudoActivityEventListener(onRecoveredResult = {
      if (reactContext.hasActiveReactInstance()) {
        reactContext.emitDeviceEvent(RECOVERED_TRANSACTION_RESULT_EVENT, null)
      }
    })

  private val resultLauncher =
    JudoActivityResultLauncher { activity, resultCode, data ->
      listener.onTransactionResult(activity, resultCode, data)
    }

  private val lifecycleEventListener =
    object : LifecycleEventListener {
      override fun onHostResume() {
        registerWithCurrentActivity()
        // Any result of a finished JudoActivity has been delivered by now (see
        // abandonLostTransaction), so a transaction still waiting for one never gets it.
        listener.abandonLostTransaction()
      }

      override fun onHostPause() = Unit

      override fun onHostDestroy() = Unit
    }

  /** Tells the listener when the transaction's JudoActivity finishes. */
  private val activityLifecycleCallbacks =
    object : Application.ActivityLifecycleCallbacks {
      override fun onActivityDestroyed(activity: Activity) {
        listener.onActivityDestroyed(activity)
        // A finishing Activity is destroyed after the one below it resumes, so if the host is
        // resumed already, JudoActivity's result has been delivered by now if it ever will be.
        // Otherwise onHostResume checks.
        if (reactContext.lifecycleState == LifecycleState.RESUMED) {
          listener.abandonLostTransaction()
        }
      }

      override fun onActivityCreated(
        activity: Activity,
        savedInstanceState: Bundle?,
      ) = Unit

      override fun onActivityStarted(activity: Activity) = Unit

      override fun onActivityResumed(activity: Activity) = Unit

      override fun onActivityPaused(activity: Activity) = Unit

      override fun onActivityStopped(activity: Activity) = Unit

      override fun onActivitySaveInstanceState(
        activity: Activity,
        outState: Bundle,
      ) = Unit
    }

  private val application = reactContext.applicationContext as? Application

  init {
    reactContext.addActivityEventListener(listener)
    // Every new host Activity (recreated, or after process death) may hold a JudoActivity result
    // in its registry: registering with it hands the result over. Also called right away if the
    // host is already resumed when this module is created, as it is after process death.
    reactContext.addLifecycleEventListener(lifecycleEventListener)
    application?.registerActivityLifecycleCallbacks(activityLifecycleCallbacks)
  }

  /** Called when the module is invalidated (e.g. a reload), so a new instance doesn't double up. */
  fun invalidate() {
    reactContext.removeActivityEventListener(listener)
    reactContext.removeLifecycleEventListener(lifecycleEventListener)
    application?.unregisterActivityLifecycleCallbacks(activityLifecycleCallbacks)
  }

  /** Must be called on the main thread. */
  private fun registerWithCurrentActivity() {
    (reactContext.currentActivity as? ComponentActivity)?.let { resultLauncher.register(it) }
  }

  fun invokeTransaction(
    currentActivity: Activity?,
    options: ReadableMap,
    promise: Promise,
  ) {
    try {
      val judo = getTransactionConfiguration(options)
      startJudoActivity(currentActivity, judo, options, promise)
    } catch (error: Exception) {
      promise.reject(JUDO_PROMISE_REJECTION_CODE, error.localizedMessage, error)
    }
  }

  fun invokeGooglePay(
    currentActivity: Activity?,
    options: ReadableMap,
    promise: Promise,
  ) {
    try {
      val judo = getGoogleTransactionConfiguration(options)
      startJudoActivity(currentActivity, judo, options, promise)
    } catch (error: Exception) {
      promise.reject(JUDO_PROMISE_REJECTION_CODE, error.localizedMessage, error)
    }
  }

  fun invokePaymentMethodScreen(
    currentActivity: Activity?,
    options: ReadableMap,
    promise: Promise,
  ) {
    try {
      val judo = getPaymentMethodsConfiguration(options)
      startJudoActivity(currentActivity, judo, options, promise)
    } catch (error: Exception) {
      promise.reject(JUDO_PROMISE_REJECTION_CODE, error.localizedMessage, error)
    }
  }

  fun performTokenTransaction(
    currentActivity: Activity?,
    options: ReadableMap,
    promise: Promise,
  ) {
    if (options.cardToken.isNullOrEmpty()) {
      promise.reject(
        JUDO_PROMISE_REJECTION_CODE,
        "No card token provided, please make sure you provide it when invoking performTokenTransaction.",
      )
      return
    }

    try {
      val judo = getTokenTransactionConfiguration(options)
      startJudoActivity(currentActivity, judo, options, promise)
    } catch (error: Exception) {
      promise.reject(JUDO_PROMISE_REJECTION_CODE, error.localizedMessage, error)
    }
  }

  fun fetchTransactionDetails(
    options: ReadableMap,
    promise: Promise,
  ) {
    try {
      val judo = getJudoConfigurationForApiService(options)
      val receiptId = options.receiptId ?: ""

      val service = JudoApiServiceFactory.create(reactContext, judo)

      service.fetchTransactionWithReceiptId(receiptId).enqueue(
        object : Callback<JudoApiCallResult<Receipt>> {
          override fun onResponse(
            call: Call<JudoApiCallResult<Receipt>>,
            response: Response<JudoApiCallResult<Receipt>>,
          ) {
            when (val result = response.body()) {
              is JudoApiCallResult.Success -> {
                val receipt = result.data
                if (receipt != null) {
                  val judoResult = receipt.toJudoResult()
                  promise.resolve(getMappedResult(judoResult))
                } else {
                  promise.reject(
                    JUDO_PROMISE_REJECTION_CODE,
                    REQUEST_FAILED_MESSAGE,
                  )
                }
              }

              is JudoApiCallResult.Failure -> {
                val message = result.error?.message ?: REQUEST_FAILED_MESSAGE
                promise.reject(JUDO_PROMISE_REJECTION_CODE, message)
              }

              else -> {
                promise.reject(
                  JUDO_PROMISE_REJECTION_CODE,
                  REQUEST_FAILED_MESSAGE,
                )
              }
            }
          }

          override fun onFailure(
            call: Call<JudoApiCallResult<Receipt>>,
            throwable: Throwable,
          ) {
            promise.reject(JUDO_PROMISE_REJECTION_CODE, throwable.localizedMessage, throwable)
          }
        },
      )
    } catch (error: Exception) {
      promise.reject(JUDO_PROMISE_REJECTION_CODE, error.localizedMessage, error)
    }
  }

  /**
   * Resolves the result of a transaction whose screens were destroyed and recreated while it ran
   * (see [JudoActivityEventListener]), as `{ response }` or `{ error: { code, message } }`, or null
   * if there is none. A result is returned only once.
   */
  fun getRecoveredTransactionResult(promise: Promise) {
    // Registering first collects a result still waiting in the host Activity's registry, so it is
    // returned here rather than only announced by an event.
    UiThreadUtil.runOnUiThread {
      registerWithCurrentActivity()
      promise.resolve(listener.consumeRecoveredResult())
    }
  }

  fun isApplePayAvailableWithConfiguration(
    params: ReadableMap,
    promise: Promise,
  ) = promise.reject(JUDO_PROMISE_REJECTION_CODE, APPLE_PAY_UNSUPPORTED)

  fun invokeApplePay(
    params: ReadableMap,
    promise: Promise,
  ) = promise.reject(JUDO_PROMISE_REJECTION_CODE, APPLE_PAY_UNSUPPORTED)

  private fun startJudoActivity(
    currentActivity: Activity?,
    judo: Judo,
    options: ReadableMap,
    promise: Promise,
  ) {
    val recoversResultOnHostRecreation = options.recoversResultOnHostRecreation

    if (currentActivity == null) {
      promise.reject(JUDO_PROMISE_REJECTION_CODE, "No current activity available")
      return
    }

    // On the main thread, as the registry requires. The callers' try/catch doesn't reach here.
    UiThreadUtil.runOnUiThread {
      // Checked here, on the thread that starts and settles transactions. Refusing the new one keeps
      // the first promise able to settle (e.g. on a double tap of Pay). A transaction whose result
      // was lost is rejected first, so it doesn't block this one.
      listener.abandonLostTransaction()
      if (listener.isTransactionInProgress) {
        promise.reject(JUDO_PROMISE_REJECTION_CODE, TRANSACTION_IN_PROGRESS_MESSAGE)
        return@runOnUiThread
      }

      try {
        val intent = judo.toJudoActivityIntent(currentActivity)
        listener.startTransaction(currentActivity, promise, intent, recoversResultOnHostRecreation)
        if (currentActivity is ComponentActivity) {
          listener.onJudoActivityLaunched(resultLauncher.launch(currentActivity, intent))
        } else {
          // No ActivityResultRegistry: the result comes through onActivityResult, and is lost if
          // the process dies while JudoActivity shows.
          currentActivity.startActivityForResult(intent, JUDO_PAYMENT_WIDGET_REQUEST_CODE)
        }
      } catch (error: Exception) {
        listener.cancelTransaction()
        promise.reject(JUDO_PROMISE_REJECTION_CODE, error.localizedMessage, error)
      }
    }
  }

  companion object {
    const val REQUEST_FAILED_MESSAGE = "The request was unsuccessful."
    const val JUDO_PROMISE_REJECTION_CODE = "JUDO_ERROR"
    const val APPLE_PAY_UNSUPPORTED = "Apple Pay is not supported on Android."
    const val TRANSACTION_IN_PROGRESS_MESSAGE = "A transaction is already in progress."
    const val NAME = "JudoKitReactNative"

    /** Emitted, without a payload, when a recovered transaction result becomes available. */
    const val RECOVERED_TRANSACTION_RESULT_EVENT = "JudoKitRecoveredTransactionResult"
  }
}
