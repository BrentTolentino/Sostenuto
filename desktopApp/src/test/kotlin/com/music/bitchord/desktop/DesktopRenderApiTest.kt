package com.music.bitchord.desktop

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class DesktopRenderApiTest {

    @Test fun linuxUsesSoftwareWhenNothingIsSet() {
        assertEquals(
            DesktopRenderApi.SOFTWARE_FAST,
            DesktopRenderApi.miniPlayerOverride(isLinux = true, env = null, property = null),
        )
    }

    @Test fun otherPlatformsKeepTheirRenderer() {
        assertNull(DesktopRenderApi.miniPlayerOverride(isLinux = false, env = null, property = null))
    }

    @Test fun explicitEnvironmentChoiceIsRespected() {
        assertNull(
            DesktopRenderApi.miniPlayerOverride(
                isLinux = true,
                env = "OPENGL",
                property = null,
            ),
        )
        // Skiko treats an environment variable as set even when it is empty.
        assertNull(DesktopRenderApi.miniPlayerOverride(isLinux = true, env = "", property = null))
    }

    @Test fun explicitSystemPropertyChoiceIsRespected() {
        assertNull(
            DesktopRenderApi.miniPlayerOverride(
                isLinux = true,
                env = null,
                property = "SOFTWARE_COMPAT",
            ),
        )
    }

    @Test fun windowCreationSeesSoftwareAndRestoresClearedProperty() {
        val store = mutableMapOf<String, String>()
        var seen: String? = null
        val result = DesktopRenderApi.withMiniPlayerWindow(
            isLinux = true,
            env = { null },
            property = { store[DesktopRenderApi.PROPERTY] },
            setProperty = { value ->
                if (value == null) store.remove(DesktopRenderApi.PROPERTY) else store[DesktopRenderApi.PROPERTY] = value
            },
            create = {
                seen = store[DesktopRenderApi.PROPERTY]
                "window"
            },
        )
        assertEquals("window", result)
        assertEquals(DesktopRenderApi.SOFTWARE_FAST, seen)
        assertNull(store[DesktopRenderApi.PROPERTY])
    }

    @Test fun existingPropertyIsPutBackAfterCreation() {
        val store = mutableMapOf(DesktopRenderApi.PROPERTY to "SOFTWARE_COMPAT")
        var seen: String? = null
        DesktopRenderApi.withMiniPlayerWindow(
            isLinux = true,
            env = { null },
            property = { store[DesktopRenderApi.PROPERTY] },
            setProperty = { value ->
                if (value == null) store.remove(DesktopRenderApi.PROPERTY) else store[DesktopRenderApi.PROPERTY] = value
            },
            create = {
                seen = store[DesktopRenderApi.PROPERTY]
            },
        )
        assertEquals("SOFTWARE_COMPAT", seen)
        assertEquals("SOFTWARE_COMPAT", store[DesktopRenderApi.PROPERTY])
    }

    @Test fun explicitValueIsNotTouched() {
        val store = mutableMapOf(DesktopRenderApi.PROPERTY to "OPENGL")
        var setterCalls = 0
        DesktopRenderApi.withMiniPlayerWindow(
            isLinux = true,
            env = { null },
            property = { store[DesktopRenderApi.PROPERTY] },
            setProperty = { setterCalls++ },
            create = {},
        )
        assertEquals(0, setterCalls)
        assertEquals("OPENGL", store[DesktopRenderApi.PROPERTY])
    }

    @Test fun propertyIsRestoredWhenCreationFails() {
        val store = mutableMapOf<String, String>()
        assertFailsWith<IllegalStateException> {
            DesktopRenderApi.withMiniPlayerWindow(
                isLinux = true,
                env = { null },
                property = { store[DesktopRenderApi.PROPERTY] },
                setProperty = { value ->
                    if (value == null) store.remove(DesktopRenderApi.PROPERTY) else store[DesktopRenderApi.PROPERTY] = value
                },
                create = {
                    assertEquals(DesktopRenderApi.SOFTWARE_FAST, store[DesktopRenderApi.PROPERTY])
                    throw IllegalStateException("no window")
                },
            )
        }
        assertNull(store[DesktopRenderApi.PROPERTY])
    }
}
