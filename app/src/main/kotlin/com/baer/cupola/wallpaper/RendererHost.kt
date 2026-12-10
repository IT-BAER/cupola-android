package com.baer.cupola.wallpaper

import android.content.Context
import com.baer.cupola.core.render.FrameInputs
import com.baer.cupola.core.render.NativeRenderer
import com.baer.cupola.core.render.platform.ThermalHeadroomSource
import com.baer.cupola.core.render.scene.FrameScheduler
import com.baer.cupola.core.render.scene.QualityGovernor
import com.baer.cupola.data.OrbitRepository
import com.baer.cupola.feature.settings.SettingsRepository
import com.baer.cupola.orbit.OrbitModel
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** The process [RendererHost] for code without injection; in-process tests must share its renderer (one per process). */
@EntryPoint
@InstallIn(SingletonComponent::class)
internal interface RendererHostEntryPoint {
    fun rendererHost(): RendererHost
}

/**
 * One [NativeRenderer] (and so one render thread) per process, shared by every wallpaper engine
 * (home, lock, preview). Started by the first [acquire], quit after the last [release].
 * Settings are observed for the life of the process; a change redraws every session once.
 */
@Singleton
class RendererHost @Inject constructor(
    @ApplicationContext context: Context,
    settingsRepository: SettingsRepository,
    private val orbits: OrbitRepository,
) {
    private val thermal = ThermalHeadroomSource.create(context)
    private val assets = context.assets
    private val sessions = ConcurrentHashMap<Int, RenderSession>()
    private val nextId = AtomicInteger()
    private val shared = RefCounted(
        create = { NativeRenderer(::inputsFor, assets).also { renderer = it } },
        destroy = { renderer = null; it.close() },
    )

    // Read by the render thread, which must never take the RefCounted lock (destroy waits for that thread).
    @Volatile private var renderer: NativeRenderer? = null

    // Render thread only.
    private val governor = QualityGovernor(QUALITY_STEPS, QUALITY_STEPS - 1, clockNs = { governedFrameNanos }) { from, to ->
        Gate.onGovernorStep(from, to, renderScale(to, settings.maxRenderScale), lastGpuNanos, thermal.current())
    }
    private var governedFrameNanos = Long.MIN_VALUE
    private var lastGpuNanos = -1L

    private var visibleEngines = 0

    @Volatile internal var settings = RenderSettings()
        private set

    init {
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            settingsRepository.settings.map { it.toRenderSettings() }.distinctUntilChanged().collect { value ->
                settings = value
                Gate.onSettings(value)
                val r = renderer ?: return@collect
                for (id in sessions.keys) r.updateScheduler(id) {
                    stillFps = value.stillFps
                    requestFrame()
                }
            }
        }
    }

    internal fun acquire(): NativeRenderer = shared.acquire()

    internal fun release() = shared.release()

    /** A session not bound to a surface (one-shot offscreen renders). */
    internal fun detachedSession() = RenderSession(::orbit, ::settings)

    internal fun openSession(): Pair<Int, RenderSession> {
        val id = nextId.incrementAndGet()
        return id to RenderSession(::orbit, ::settings).also { sessions[id] = it; Gate.opened(id, it) }
    }

    internal fun closeSession(id: Int) {
        sessions.remove(id)
        Gate.closed(id)
    }

    /** Thermal updates run only while at least one engine is visible. */
    @Synchronized
    internal fun engineVisible(visible: Boolean) {
        if (visible) {
            if (visibleEngines++ == 0) thermal.start()
        } else if (--visibleEngines == 0) {
            thermal.stop()
        }
    }

    /** The newest valid orbit (bundled or downloaded); a volatile read after the first load. */
    private fun orbit(): OrbitModel = orbits.current().model

    private fun inputsFor(surfaceId: Int, frameTimeNanos: Long): FloatArray? {
        val session = sessions[surfaceId] ?: return null
        if (frameTimeNanos != governedFrameNanos) {
            governedFrameNanos = frameTimeNanos
            lastGpuNanos = renderer?.lastGpuTimeNanos() ?: return null
            val fps = if (session.scheduledMoving) FrameScheduler.MOVING_FPS else settings.stillFps
            if (lastGpuNanos >= 0) governor.onFrame(lastGpuNanos / 1e6, 1000.0 / fps)
            governor.onThermalHeadroom(thermal.current())
        }
        val scale = renderScale(governor.step, settings.maxRenderScale)
        Gate.onFrame(surfaceId, lastGpuNanos, scale)
        val inputs = session.nextFrameInputs()
        inputs[FrameInputs.RENDER_SCALE] = scale
        if (session.moving != session.scheduledMoving) {
            renderer?.updateScheduler(surfaceId) { session.applyMoving(this) }
        }
        return inputs
    }
}

/** Governor steps; the top one is the default. */
private const val QUALITY_STEPS = 3

/** Render scale lost per governor step below the top one. */
private const val SCALE_PER_STEP = 0.05f

/**
 * The governor step's Earth render scale: the top step is the Settings quality cap (High 0.5), each lower
 * step 0.05 less, so every step-down lowers the GPU load (High 0.5 / 0.45 / 0.4).
 */
internal fun renderScale(governorStep: Int, maxScale: Float) = maxScale - (QUALITY_STEPS - 1 - governorStep) * SCALE_PER_STEP
