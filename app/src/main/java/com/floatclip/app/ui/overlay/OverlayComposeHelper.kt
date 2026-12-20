package com.floatclip.app.ui.overlay

import android.content.Context
import android.view.MotionEvent
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.AbstractComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.floatclip.app.ui.theme.FloatClipTheme

/**
 * Compose needs lifecycle, saved-state, and view-model owners. An overlay
 * window has no Activity to provide them, so each overlay view owns a small
 * lifecycle that the service explicitly starts and destroys.
 */
class OverlayLifecycleOwner :
    LifecycleOwner,
    ViewModelStoreOwner,
    SavedStateRegistryOwner {

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val savedStateRegistryController = SavedStateRegistryController.create(this)

    override val lifecycle: Lifecycle
        get() = lifecycleRegistry

    override val viewModelStore: ViewModelStore = ViewModelStore()

    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateRegistryController.savedStateRegistry

    init {
        // SavedStateRegistryController requires performAttach() while the
        // lifecycle is INITIALIZED, before performRestore(). Missing this
        // breaks rememberSaveable-backed UI such as LazyColumn in overlays.
        savedStateRegistryController.performAttach()
    }

    fun onCreate() {
        if (lifecycleRegistry.currentState == Lifecycle.State.INITIALIZED) {
            savedStateRegistryController.performRestore(null)
            lifecycleRegistry.currentState = Lifecycle.State.CREATED
        }
    }

    fun onStart() {
        if (lifecycleRegistry.currentState == Lifecycle.State.CREATED) {
            lifecycleRegistry.currentState = Lifecycle.State.STARTED
        }
    }

    fun onResume() {
        if (lifecycleRegistry.currentState == Lifecycle.State.STARTED) {
            lifecycleRegistry.currentState = Lifecycle.State.RESUMED
        }
    }

    fun onPause() {
        if (lifecycleRegistry.currentState == Lifecycle.State.RESUMED) {
            lifecycleRegistry.currentState = Lifecycle.State.STARTED
        }
    }

    fun onStop() {
        if (lifecycleRegistry.currentState == Lifecycle.State.STARTED) {
            lifecycleRegistry.currentState = Lifecycle.State.CREATED
        }
    }

    fun onDestroy() {
        onPause()
        onStop()
        if (lifecycleRegistry.currentState != Lifecycle.State.DESTROYED) {
            lifecycleRegistry.currentState = Lifecycle.State.DESTROYED
        }
        viewModelStore.clear()
    }
}

class OverlayComposeView(
    context: Context,
    private val onOutsideTouch: (() -> Unit)? = null,
    private val content: @Composable () -> Unit
) : AbstractComposeView(context) {

    @Composable
    override fun Content() {
        content()
    }

    val lifecycleOwner = OverlayLifecycleOwner()

    init {
        setViewCompositionStrategy(
            ViewCompositionStrategy.DisposeOnDetachedFromWindowOrReleasedFromPool
        )
        setViewTreeLifecycleOwner(lifecycleOwner)
        setViewTreeViewModelStoreOwner(lifecycleOwner)
        setViewTreeSavedStateRegistryOwner(lifecycleOwner)
        // Restore saved state and reach CREATED before WindowManager attaches
        // the view, so the first composition sees a complete owner.
        lifecycleOwner.onCreate()
    }

    override fun onAttachedToWindow() {
        lifecycleOwner.onCreate()
        super.onAttachedToWindow()
        lifecycleOwner.onStart()
        lifecycleOwner.onResume()
    }

    override fun onDetachedFromWindow() {
        // The service calls destroy() after removing the view. Keeping the
        // lifecycle alive during detach lets Compose dispose cleanly first.
        super.onDetachedFromWindow()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_OUTSIDE) {
            onOutsideTouch?.invoke()
            return true
        }
        return super.onTouchEvent(event)
    }

    fun destroy() {
        lifecycleOwner.onPause()
        lifecycleOwner.onStop()
        runCatching { disposeComposition() }
        lifecycleOwner.onDestroy()
    }
}

object OverlayComposeHelper {

    fun createView(
        context: Context,
        onOutsideTouch: (() -> Unit)? = null,
        content: @Composable () -> Unit
    ): OverlayComposeView {
        return OverlayComposeView(context, onOutsideTouch) {
            FloatClipTheme {
                content()
            }
        }
    }

    fun destroyView(view: View?) {
        (view as? OverlayComposeView)?.destroy()
    }
}
