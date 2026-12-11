package com.judopay.judokit.reactnative

import android.app.Activity
import android.app.Activity.RESULT_CANCELED
import android.content.Intent
import androidx.core.content.IntentCompat
import com.facebook.react.bridge.Arguments
import com.facebook.react.bridge.BaseActivityEventListener
import com.facebook.react.bridge.Promise
import com.facebook.react.bridge.WritableMap
import com.judopay.judokit.android.JUDO_ERROR
import com.judopay.judokit.android.JUDO_RESULT
import com.judopay.judokit.android.PAYMENT_CANCELLED
import com.judopay.judokit.android.PAYMENT_ERROR
import com.judopay.judokit.android.PAYMENT_SUCCESS
import com.judopay.judokit.android.model.JudoError
import com.judopay.judokit.android.model.JudoResult
import java.lang.ref.WeakReference

const val JUDO_PAYMENT_WIDGET_REQUEST_CODE = 65520
const val JUDO_PROMISE_REJECTION_CODE = "JUDO_ERROR"

internal const val LOST_RESULT_MESSAGE =
  "JudoActivity finished, but its result never reached the app, so the transaction's outcome is " +
    "unknown. This happens when the Activity hosting React Native is recreated without its saved " +
    "state, as when MainActivity calls super.onCreate(null). Pass savedInstanceState to " +
    "super.onCreate instead (react-native-screens supports this with RNScreensFragmentFactory)."

/**
 * The outcome of a JudoActivity transaction. Kept as plain data rather than as the WritableMap sent
 * to JS, as a WritableMap can be consumed only once.
 */
internal sealed class TransactionOutcome {
  data class Success(
    val result: JudoResult?,
  ) : TransactionOutcome()

  data class Failure(
    val message: String?,
  ) : TransactionOutcome()

  /** The `{ response }` or `{ error: { code, message } }` object JS receives for a recovered result. */
  fun toRecoveredResultMap(): WritableMap =
    Arguments.createMap().apply {
      when (this@TransactionOutcome) {
        is Success -> {
          putMap("response", getMappedResult(result))
        }

        is Failure -> {
          putMap(
            "error",
            Arguments.createMap().apply {
              putString("code", JUDO_PROMISE_REJECTION_CODE)
              message?.let { putString("message", it) }
            },
          )
        }
      }
    }
}

/**
 * Delivers the result of the JudoActivity started by [startTransaction] to the transaction's promise.
 * The result comes from [JudoActivityResultLauncher] or from [onActivityResult]: for a host Activity
 * without an ActivityResultRegistry, or one recreated without its saved state. Either way, it is
 * handled once.
 *
 * Android can destroy the Activity hosting React Native while JudoActivity, or the 3DS2 challenge on
 * top of it, is showing: under memory pressure, with "Don't keep activities", or by killing the
 * process. The result then arrives at a recreated Activity, where React Native has mounted a new
 * component tree. What happens next depends on whether the app had a recovered-result listener when
 * it started the transaction (`recoversResultOnHostRecreation`):
 *
 * - With one, settling the promise would run the callbacks of the old, unmounted tree; any of their
 *   effects outside it (navigation through a global ref, store updates, analytics, the app's own
 *   order confirmation) would then happen twice, once more when the app's current screens handle
 *   the result. So the promise is left unsettled, as Expo's image picker does in the same situation,
 *   and the outcome is kept only as a recovered result: [onRecoveredResult] is called, and the app's
 *   current screens pick it up with `getRecoveredTransactionResult`.
 * - Without one, the app has no other way to learn the outcome, so the promise is settled, as it was
 *   before recovered results existed.
 *
 * When no promise is waiting at all (the process was recreated), the outcome is always kept as a
 * recovered result.
 *
 * A transaction whose JudoActivity finished without its result reaching this listener (see
 * [abandonLostTransaction]) is rejected rather than left in progress, so it can't block every later
 * transaction.
 */
class JudoActivityEventListener(
  private val onRecoveredResult: () -> Unit = {},
) : BaseActivityEventListener() {
  internal var transactionPromise: Promise? = null
    private set

  private var hostActivity: WeakReference<Activity>? = null

  /** Whether the transaction's promise is left unsettled when its host is recreated (see above). */
  private var recoversResultOnHostRecreation = false

  /** The class name of the JudoActivity started for the transaction, from its Intent. */
  private var judoActivityClassName: String? = null

  /** Whether that JudoActivity has finished, so its result can no longer arrive later. */
  private var judoActivityFinished = false

  /**
   * The request code the host's ActivityResultRegistry started JudoActivity with, if it did (see
   * [onJudoActivityLaunched]).
   */
  private var registryRequestCode: Int? = null

  /**
   * Whether the result of the JudoActivity started in this process was already handled. The same
   * result can arrive twice: through the registry, and through [onActivityResult], which React Native
   * calls for every result, including those the registry handles.
   */
  private var resultHandled = false

  @Volatile
  private var recoveredOutcome: TransactionOutcome? = null

  /** Whether a transaction started by [startTransaction] is still waiting for its result. */
  internal val isTransactionInProgress: Boolean
    get() = transactionPromise != null

  /**
   * Records the promise to settle and the Activity that starts JudoActivity for [promise]. Callers
   * check [isTransactionInProgress] first: a transaction already in progress is never replaced, as
   * its promise would then never settle.
   */
  internal fun startTransaction(
    activity: Activity,
    promise: Promise,
    judoActivityIntent: Intent,
    recoversResultOnHostRecreation: Boolean,
  ) {
    check(!isTransactionInProgress) { "A transaction is already in progress" }
    transactionPromise = promise
    hostActivity = WeakReference(activity)
    this.recoversResultOnHostRecreation = recoversResultOnHostRecreation
    judoActivityClassName = judoActivityIntent.component?.className
    judoActivityFinished = false
    registryRequestCode = null
    resultHandled = false
    // A result recovered from an earlier transaction is stale once a new one starts.
    recoveredOutcome = null
  }

  /**
   * Records the request code the host's ActivityResultRegistry started JudoActivity with. A host
   * Activity recreated without its saved state no longer recognises that code, and the result then
   * reaches [onActivityResult] with it instead of coming through the registry.
   */
  internal fun onJudoActivityLaunched(requestCode: Int?) {
    registryRequestCode = requestCode
  }

  /** Forgets the transaction recorded by [startTransaction], when JudoActivity couldn't be started. */
  internal fun cancelTransaction() {
    clearTransaction()
    registryRequestCode = null
  }

  /**
   * Called for every Activity of the app that is destroyed (see
   * [android.app.Application.ActivityLifecycleCallbacks]), to notice when the transaction's
   * JudoActivity finishes. One destroyed by the system, to be recreated later, hasn't finished.
   */
  internal fun onActivityDestroyed(activity: Activity) {
    if (isTransactionInProgress && activity.isFinishing && activity.javaClass.name == judoActivityClassName) {
      judoActivityFinished = true
    }
  }

  /**
   * Rejects the transaction in progress if its JudoActivity has finished but its result never reached
   * this listener, and returns whether it did. That happens if the result is delivered with a
   * request code this listener doesn't recognise (a host recreated without its saved state, when
   * the registry's request code couldn't be read), or if React Native drops it. Left in progress,
   * the transaction would make every later one fail with "already in progress".
   *
   * Call it only once the host Activity is resumed, or when it starts a new transaction (which it
   * can do only while resumed): Android delivers a finished Activity's result to the host before it
   * resumes, so by then a result that hasn't arrived never will.
   */
  internal fun abandonLostTransaction(): Boolean {
    val promise = transactionPromise
    if (promise == null || !judoActivityFinished) {
      return false
    }

    clearTransaction()
    promise.reject(JUDO_PROMISE_REJECTION_CODE, LOST_RESULT_MESSAGE)
    return true
  }

  private fun clearTransaction() {
    transactionPromise = null
    hostActivity = null
    judoActivityClassName = null
    judoActivityFinished = false
  }

  /** Returns the recovered result, if any, as the `{ response }` / `{ error }` map, and clears it. */
  internal fun consumeRecoveredResult(): WritableMap? {
    val outcome = recoveredOutcome ?: return null
    recoveredOutcome = null
    return outcome.toRecoveredResultMap()
  }

  /**
   * The fallback path: for a host Activity without an ActivityResultRegistry (see
   * [JudoActivityResultLauncher]), and for one recreated without its saved state, whose registry no
   * longer recognises [registryRequestCode].
   */
  override fun onActivityResult(
    activity: Activity,
    requestCode: Int,
    resultCode: Int,
    data: Intent?,
  ) {
    if (requestCode != JUDO_PAYMENT_WIDGET_REQUEST_CODE && requestCode != registryRequestCode) {
      return
    }

    onTransactionResult(activity, resultCode, data)
  }

  /**
   * Settles the transaction's promise with JudoActivity's result, delivered to [activity], or, if
   * [activity] is not the one that started the transaction, keeps it as a recovered result instead.
   * Each result goes to exactly one of the two.
   */
  internal fun onTransactionResult(
    activity: Activity,
    resultCode: Int,
    data: Intent?,
  ) {
    if (resultHandled) {
      return
    }
    resultHandled = true

    val hostWasRecreated = hostActivity?.get() !== activity

    val outcome = outcomeOf(resultCode, data)

    val promise = transactionPromise
    if (promise != null && (!hostWasRecreated || !recoversResultOnHostRecreation)) {
      when (outcome) {
        is TransactionOutcome.Success -> promise.resolve(getMappedResult(outcome.result))
        is TransactionOutcome.Failure -> promise.reject(JUDO_PROMISE_REJECTION_CODE, outcome.message)
      }
    } else {
      // The promise, if any, is dropped unsettled: its callbacks belong to the unmounted tree, and
      // the app's recovered-result listener handles the outcome instead.
      recoveredOutcome = outcome
      onRecoveredResult()
    }

    clearTransaction()
  }

  private fun outcomeOf(
    resultCode: Int,
    data: Intent?,
  ): TransactionOutcome {
    if (resultCode == RESULT_CANCELED) {
      return TransactionOutcome.Failure(JudoError.userCancelled().message)
    }

    if (data == null) {
      return TransactionOutcome.Failure("JudoActivity finished without result data (resultCode=$resultCode)")
    }

    return try {
      when (resultCode) {
        PAYMENT_ERROR, PAYMENT_CANCELLED -> {
          TransactionOutcome.Failure(IntentCompat.getParcelableExtra(data, JUDO_ERROR, JudoError::class.java)?.message)
        }

        PAYMENT_SUCCESS -> {
          TransactionOutcome.Success(IntentCompat.getParcelableExtra(data, JUDO_RESULT, JudoResult::class.java))
        }

        else -> {
          TransactionOutcome.Failure("JudoActivity finished with an unexpected result (resultCode=$resultCode)")
        }
      }
    } catch (throwable: Throwable) {
      TransactionOutcome.Failure(throwable.message)
    }
  }
}
