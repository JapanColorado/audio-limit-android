package dev.russell.audiolimit.tracking

import android.content.ComponentName
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.service.notification.NotificationListenerService
import dev.russell.audiolimit.appGraph
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Exists for its notification-listener grant, which is what lets us watch every app's media sessions.
 * Reports playing packages to [PlaybackTracker] and pauses any that a rule is blocking.
 */
class MediaListenerService : NotificationListenerService() {
    private val graph by lazy { appGraph }
    private val handler = Handler(Looper.getMainLooper())
    private val callbacks = mutableMapOf<MediaController, MediaController.Callback>()
    /**
     * Sessions we've asked to pause, and when. One still playing [PAUSE_GRACE_MS] later gets stop().
     * Keyed by session token, which survives the controller rebuild on every active-session change.
     */
    private val pausedAt = mutableMapOf<MediaSession.Token, Long>()
    private val enforceAgain = Runnable { enforce() }
    private var scope: CoroutineScope? = null

    private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { list ->
        setControllers(list.orEmpty())
    }

    override fun onListenerConnected() {
        disconnect() // A reconnect without a disconnect in between must not register everything twice.
        val msm = getSystemService(MediaSessionManager::class.java)
        val component = ComponentName(this, MediaListenerService::class.java)
        msm.addOnActiveSessionsChangedListener(sessionsListener, component, handler)
        setControllers(msm.getActiveSessions(component))
        scope = MainScope().also { s ->
            s.launch { graph.enforcer.evaluation.collect { enforce() } }
        }
    }

    override fun onListenerDisconnected() = disconnect()

    // The system can destroy the service without calling onListenerDisconnected first; without this the
    // session listener, controller callbacks and evaluation collector would outlive it, and playback that
    // was in progress would never be closed out.
    override fun onDestroy() {
        disconnect()
        super.onDestroy()
    }

    private fun disconnect() {
        val s = scope ?: return
        getSystemService(MediaSessionManager::class.java).removeOnActiveSessionsChangedListener(sessionsListener)
        s.cancel()
        scope = null
        handler.removeCallbacks(enforceAgain)
        setControllers(emptyList())
    }

    private fun setControllers(controllers: List<MediaController>) {
        callbacks.forEach { (controller, callback) -> controller.unregisterCallback(callback) }
        callbacks.clear()
        for (controller in controllers) {
            val callback = object : MediaController.Callback() {
                override fun onPlaybackStateChanged(state: PlaybackState?) = update()
                override fun onSessionDestroyed() = update()
            }
            controller.registerCallback(callback, handler)
            callbacks[controller] = callback
        }
        update()
    }

    private fun update() {
        graph.tracker.setPlaying(callbacks.keys.filter { it.isPlaying }.map { it.packageName }.toSet())
        enforce()
    }

    private fun enforce() {
        val evaluation = graph.enforcer.evaluation.value
        val playing = callbacks.keys.filter { it.isPlaying }
        pausedAt.keys.retainAll(playing.map { it.sessionToken }.toSet())
        for (controller in playing) {
            val pkg = controller.packageName
            val block = evaluation.blockFor(pkg)
            if (block == null) {
                evaluation.statuses
                    .filter { it.rule.appliesTo(pkg) && it.isWarning }
                    .forEach { graph.notifier.warn(it, evaluation.dayStart) }
                continue
            }
            val now = SystemClock.elapsedRealtime()
            val askedAt = pausedAt[controller.sessionToken]
            if (askedAt == null) {
                pausedAt[controller.sessionToken] = now
                controller.transportControls.pause()
                // Come back once the grace is up even if nothing else changes by then.
                handler.removeCallbacks(enforceAgain)
                handler.postDelayed(enforceAgain, PAUSE_GRACE_MS)
            } else if (now - askedAt >= PAUSE_GRACE_MS) {
                // Still playing after being asked to pause (or an earlier stop): escalate.
                controller.transportControls.stop()
            }
            graph.notifier.paused(graph.apps.label(pkg), pkg, block)
        }
    }

    private val MediaController.isPlaying get() = playbackState?.state == PlaybackState.STATE_PLAYING

    private companion object {
        /** How long an app gets to act on pause() before stop(). Some report PLAYING briefly after pausing. */
        const val PAUSE_GRACE_MS = 2_000L
    }
}
