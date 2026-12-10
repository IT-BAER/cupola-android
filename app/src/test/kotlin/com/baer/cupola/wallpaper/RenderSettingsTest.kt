package com.baer.cupola.wallpaper

import com.baer.cupola.core.render.FrameInputs
import com.baer.cupola.core.render.scene.RestView
import com.baer.cupola.core.render.scene.SceneInputs
import com.baer.cupola.core.render.scene.toSceneState
import com.baer.cupola.feature.settings.Quality
import com.baer.cupola.feature.settings.RestDirection
import com.baer.cupola.feature.settings.Settings
import com.baer.cupola.orbit.OrbitModel
import com.baer.cupola.orbit.OrbitState
import com.baer.cupola.orbit.frames.Frames
import com.baer.cupola.orbit.frames.Geodetic
import com.baer.cupola.orbit.tle.Tle
import java.io.File
import java.time.Instant
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class RenderSettingsTest {
    @Test
    fun settingsMapToRenderSettings() {
        val r = Settings(
            restDirection = RestDirection.NADIR,
            lookAroundStrength = 0.25f,
            idleFloat = false,
            bloom = true,
            windowGlare = false,
            reflections = true,
            dust = false,
            cameraLook = false,
        ).toRenderSettings()
        assertEquals(RestView.NADIR, r.rest)
        assertEquals(0.25, r.lookStrength, 1e-6)
        assertFalse(r.idleFloat)
        assertEquals(RenderSettings.BLOOM or RenderSettings.REFLECTIONS, r.effects)
    }

    /** G-PR F4: the camera look (grain, vignette) is off by default (owner, 16 Nov) and maps to EFFECT_CAMERA. */
    @Test
    fun cameraLookMapsToTheCameraBit() {
        assertEquals(0, Settings().toRenderSettings().effects and RenderSettings.CAMERA)
        assertEquals(0, RenderSettings().effects and RenderSettings.CAMERA)
        assertEquals(RenderSettings.CAMERA, Settings(cameraLook = true).toRenderSettings().effects and RenderSettings.CAMERA)
        assertEquals(FrameInputs.EFFECT_CAMERA, RenderSettings.CAMERA)
    }

    @Test
    fun fieldOfViewMapsToRenderSettingsAndDefaultsToTheRestLens() {
        assertEquals(75.0, Settings(fieldOfViewDeg = 75f).toRenderSettings().fovLongDeg, 1e-6)
        assertEquals(SceneInputs.DEFAULT_FOV_LONG_DEG, Settings().toRenderSettings().fovLongDeg, 0.01)
        assertEquals(SceneInputs.DEFAULT_FOV_LONG_DEG, RenderSettings().fovLongDeg, 0.01)
    }

    @Test
    fun stillFpsMapsToRenderSettingsAndDefaultsTo15() {
        assertEquals(15, Settings().toRenderSettings().stillFps)
        assertEquals(15, RenderSettings().stillFps)
        assertEquals(5, Settings(stillFps = 5).toRenderSettings().stillFps)
    }

    @Test
    fun qualityCapsTheRenderScale() {
        // High 0.5 (owner, 16 Nov: G-PERF at 0.6 had 0.54 % of frames above 33.4 ms and GPU p95 16.99 ms on the A35).
        assertEquals(0.5f, Settings().toRenderSettings().maxRenderScale)
        assertEquals(0.45f, Settings(quality = Quality.MEDIUM).toRenderSettings().maxRenderScale)
        assertEquals(0.4f, Settings(quality = Quality.LOW).toRenderSettings().maxRenderScale)
        // The thermal governor can still go below the cap, never above it.
        assertEquals(0.4f, renderScale(governorStep = 2, maxScale = 0.4f))
        assertEquals(0.5f, renderScale(governorStep = 2, maxScale = 0.5f))
    }

    @Test
    fun everyGovernorStepLowersTheScaleUnderEachQuality() {
        for (cap in listOf(0.5f, 0.45f, 0.4f)) {
            val scales = (0 until 3).map { renderScale(it, cap) }
            assertEquals("cap $cap: $scales", 3, scales.distinct().size)
            assertEquals("cap $cap: $scales", scales.sorted(), scales)
        }
        // High keeps its measured range (G-PERF): 0.4 at the lowest step, 0.5 at the top.
        assertEquals(0.4f, renderScale(governorStep = 0, maxScale = 0.5f), 1e-6f)
    }

    @Test
    fun cloudsSwitchMapsToRenderSettings() {
        assertEquals(true, Settings().toRenderSettings().clouds)
        assertEquals(true, RenderSettings().clouds)
        assertFalse(Settings(clouds = false).toRenderSettings().clouds)
    }

    @Test
    fun interiorMapsToRenderSettings() {
        assertEquals(true, Settings().toRenderSettings().interior)
        assertFalse(Settings(interior = false).toRenderSettings().interior)
    }

    /** P6.7: the home city's position comes from its id (CityEntry.id: name|country|lat|lon, three decimals). */
    @Test
    fun homeCityPositionComesFromItsId() {
        assertEquals(48.209 to 16.372, Settings(homeCityId = "Vienna|AT|48.209|16.372").toRenderSettings().homeCity)
        assertEquals(-33.869 to 151.209, Settings(homeCityId = "Sydney|AU|-33.869|151.209").toRenderSettings().homeCity)
        assertEquals(null, Settings(homeCityId = null).toRenderSettings().homeCity)
        assertEquals(null, Settings(homeCityId = "broken").toRenderSettings().homeCity)
        assertEquals(null, Settings(homeCityId = "X|YY|95.0|10.0").toRenderSettings().homeCity)
    }

    /** The session hands the home city to the shader as an ECEF ground point (HOME_CITY, w = 1), or w = 0. */
    @Test
    fun sessionWritesTheHomeCity() {
        val lines = File("src/main/assets/orbit/iss.tle").readLines().filter { it.isNotBlank() }
        val orbit = OrbitModel(Tle.parse(lines[lines.size - 2], lines[lines.size - 1]))
        val vienna = RenderSession(orbit, { RenderSettings(homeCity = 48.209 to 16.372) }).nextFrameInputs()
        val expected = Frames.geodeticToEcef(Geodetic(Math.toRadians(48.209), Math.toRadians(16.372), 0.0))
        assertArrayEquals(floatArrayOf(expected.x.toFloat(), expected.y.toFloat(), expected.z.toFloat(), 1f),
            vienna.copyOfRange(FrameInputs.HOME_CITY, FrameInputs.HOME_CITY + 4), 1e-3f)
        assertEquals(0f, RenderSession(orbit, { RenderSettings() }).nextFrameInputs()[FrameInputs.HOME_CITY + 3])
    }

    @Test
    fun defaultsMatchTheSettingsDefaults() {
        assertEquals(Settings().toRenderSettings(), RenderSettings())
    }

    @Test
    fun sessionUsesTheRestViewOfTheCurrentSettings() {
        val lines = File("src/main/assets/orbit/iss.tle").readLines().filter { it.isNotBlank() }
        val orbit = OrbitModel(Tle.parse(lines[lines.size - 2], lines[lines.size - 1]))
        var settings = RenderSettings(rest = RestView.DIAGONAL, idleFloat = false)
        val session = RenderSession(orbit, { settings })
        val instant = Instant.now()
        val back = { inputs: FloatArray -> inputs.copyOfRange(FrameInputs.CAMERA_BACK, FrameInputs.CAMERA_BACK + 3) }

        val diagonal = back(session.nextFrameInputs())
        settings = RenderSettings(rest = RestView.NADIR, idleFloat = false)
        val nadir = back(session.nextFrameInputs())

        val state = (orbit.stateAt(instant) as OrbitState).toSceneState()
        val expected = FrameInputs.empty().also { SceneInputs.build(state, RestView.NADIR, 0.0, 0.0).write(it) }
        // The orbit moves about 8 m per ms; the camera axes change by far less than 1e-3 between the two instants.
        assertArrayEquals(back(expected), nadir, 1e-3f)
        assertFalse(diagonal.zip(nadir).all { (a, b) -> kotlin.math.abs(a - b) < 1e-3f })
    }
}
