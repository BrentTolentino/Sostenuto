package com.music.bitchord.desktop

import com.music.bitchord.data.discord.DiscordApplication
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class DesktopDiscordIdentityTest {

    @Test
    fun desktopPresenceUsesSostenutoDiscordApplication() {
        assertEquals("1586020093748580494", DesktopIdentity.DISCORD_APPLICATION_ID)
        assertNotEquals(DiscordApplication.ID, DesktopIdentity.DISCORD_APPLICATION_ID)
    }
}
