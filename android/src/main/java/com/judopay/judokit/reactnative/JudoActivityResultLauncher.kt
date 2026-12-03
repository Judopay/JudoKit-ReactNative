package com.judopay.judokit.reactnative

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import java.lang.ref.WeakReference

// TODO: Replace this class with React Native's own API once the minimum supported React Native
//  version (the `react-native` peer dependency, now >=0.86) is 0.89 or later.
//  React Native 0.89 adds
//  `ReactContext.registerForActivityResult(owner, [key,] contract, callback)`, which does what
//  this class does: it registers with the current Activity's registry at any time and binds again
//  on every host resume. Earlier versions don't have it (the 0.87 and 0.88 backports were
//  declined).
//  - https://github.com/react/react-native/pull/57798 (the API, in ec2b536)
//  - https://github.com/react/react-native/pull/58752 (follow-up, in 085caf0)
//  With it, JudoActivityResultContracts from judokit-android can be passed straight in.
//  Keep the fallback for hosts recreated without their saved state (see [registeredRequestCode]):
//  React Native's API uses the same registry, so it loses the request code in that case as well.

/**
 * Starts JudoActivity through the host Activity's [androidx.activity.result.ActivityResultRegistry],
 * so its result survives the host being destroyed and recreated, including by process death.
 *
 * The registry is saved with the Activity's state. A result that arrives at a recreated Activity
 * before anything has registered for it is kept there, and is handed over as soon as [register] is
 * called for that Activity with the same key. This matters after process death: Android delivers
 * the result before React Native has started, and React Native's own `onActivityResult` forwarding
 * drops it ("context is not ready"); the registry keeps it until the module registers.
 *
 * This relies on the host Activity passing its saved state to `super.onCreate`. If it doesn't, the
 * recreated registry doesn't recognise the result; while the process lives, the result still
 * reaches [JudoActivityEventListener] by the request code [launch] returns. After process death it
 * is lost.
 *
 * React Native modules can't use `registerForActivityResult`, which must be called before the
 * Activity is STARTED, so this registers with the registry directly, under a fixed key, and
 * registers again with every new host Activity (see [register]).
 *
 * All methods must be called on the main thread.
 */
internal class JudoActivityResultLauncher(
  private val onResult: (activity: Activity, resultCode: Int, data: Intent?) -> Unit,
) {
  private var registeredActivity: WeakReference<ComponentActivity>? = null
  private var launcher: ActivityResultLauncher<Intent>? = null

  /**
   * Registers for JudoActivity results with [activity]'s registry, unless already registered with
   * it. If a result is waiting in that registry, [onResult] is called with it before this returns.
   */
  fun register(activity: ComponentActivity): ActivityResultLauncher<Intent> {
    launcher?.takeIf { registeredActivity?.get() === activity }?.let { return it }

    // The old launcher belongs to the previous Activity's registry, which goes away with it.
    // The callback is kept by the registry, so it holds the Activity weakly. The registry belongs to
    // the Activity, so a result only arrives while the Activity is alive.
    val activityRef = WeakReference(activity)
    return activity.activityResultRegistry
      .register(KEY, ActivityResultContracts.StartActivityForResult()) { result ->
        activityRef.get()?.let { onResult(it, result.resultCode, result.data) }
      }.also {
        launcher = it
        registeredActivity = activityRef
        activity.lifecycle.addObserver(ReleaseOnDestroy())
      }
  }

  /**
   * Drops [launcher] when its Activity is destroyed. This class lives as long as the React Native
   * module, and [launcher] reaches the Activity through its registry, so keeping it would leak the
   * destroyed Activity until another one registers.
   *
   * The launcher is not unregistered: the registry has already saved its state, and the recreated
   * Activity's registry hands any JudoActivity result over when [register] is called for it.
   */
  private inner class ReleaseOnDestroy : DefaultLifecycleObserver {
    override fun onDestroy(owner: LifecycleOwner) {
      owner.lifecycle.removeObserver(this)
      // Only if no newer Activity has registered since.
      if (registeredActivity?.get().let { it == null || it === owner }) {
        launcher = null
        registeredActivity = null
      }
    }
  }

  /**
   * Starts JudoActivity and returns the request code the registry started it with, or null if it
   * can't be read (see [registeredRequestCode]).
   */
  fun launch(
    activity: ComponentActivity,
    intent: Intent,
  ): Int? {
    register(activity).launch(intent)
    return registeredRequestCode(activity)
  }

  /**
   * The random request code [activity]'s registry assigned to [KEY].
   *
   * The registry matches a result to its key only by this code, and keeps the mapping only in the
   * Activity's saved state. A host Activity recreated without it (one that calls
   * `super.onCreate(null)`, as some react-native-screens setups do) doesn't recognise the code, and
   * passes the result on to `onActivityResult`. [JudoActivityEventListener] picks it up there by
   * this code.
   *
   * The registry has no getter for it, so this reads it from the registry's saved state, which lists
   * the registered keys and their codes in the same order.
   */
  private fun registeredRequestCode(activity: ComponentActivity): Int? {
    val state = Bundle().also { activity.activityResultRegistry.onSaveInstanceState(it) }
    val keys = state.getStringArrayList(REGISTERED_KEYS) ?: return null
    val requestCodes = state.getIntegerArrayList(REGISTERED_REQUEST_CODES) ?: return null
    return keys.indexOf(KEY).takeIf { it >= 0 && keys.size == requestCodes.size }?.let { requestCodes[it] }
  }

  private companion object {
    /** Identifies the JudoActivity launch in the registry's saved state across recreation. */
    const val KEY = "com.judopay.judokit.reactnative.JudoActivity"

    /** The keys `ActivityResultRegistry.onSaveInstanceState` stores its registrations under. */
    const val REGISTERED_KEYS = "KEY_COMPONENT_ACTIVITY_REGISTERED_KEYS"
    const val REGISTERED_REQUEST_CODES = "KEY_COMPONENT_ACTIVITY_REGISTERED_RCS"
  }
}
