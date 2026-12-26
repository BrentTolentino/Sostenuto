package com.music.bitchord.data.innertube

import com.music.bitchord.data.model.BrowseType
import com.music.bitchord.data.model.SearchResult
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals

class ArtistBrowseIdParserTest {

    private fun json(text: String): JsonObject = Json.parseToJsonElement(text).jsonObject

    private fun column(text: String) = """
        { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [
          { "text": "$text" }
        ] } } }"""

    private fun artistEndpoint(browseId: String, pageType: String = "MUSIC_PAGE_TYPE_ARTIST") = """
        { "browseEndpoint": {
          "browseId": "$browseId",
          "browseEndpointContextSupportedConfigs": { "browseEndpointContextMusicConfig": {
            "pageType": "$pageType"
          } }
        } }"""

    @Test
    fun searchArtistRow_usesChannelId() {
        val page = json(
            """
            { "contents": [ { "musicResponsiveListItemRenderer": {
              "flexColumns": [ ${column("Radiohead")}, ${column("Artist")} ],
              "navigationEndpoint": ${artistEndpoint("MPLAUCr_iyUANcn9OX_yy9piYoLw")}
            } } ] }
            """,
        )

        val result = InnertubeParser.parseSearchPage(page).rows.single() as SearchResult.Browse
        assertEquals(BrowseType.ARTIST, result.item.type)
        assertEquals("UCr_iyUANcn9OX_yy9piYoLw", result.item.browseId)
    }

    @Test
    fun searchArtistCard_andItsSongRows_useChannelId() {
        val page = json(
            """
            { "contents": [ { "musicCardShelfRenderer": {
              "onTap": ${artistEndpoint("MPLAUCcardArtist")},
              "title": { "runs": [ { "text": "Radiohead" } ] },
              "subtitle": { "runs": [ { "text": "Artist" } ] },
              "contents": [ { "musicResponsiveListItemRenderer": {
                "playlistItemData": { "videoId": "cardvid" },
                "flexColumns": [
                  ${column("Creep")},
                  { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [
                    { "text": "Song" }, { "text": " • 3:58" }
                  ] } } }
                ]
              } } ]
            } } ] }
            """,
        )

        val rows = InnertubeParser.parseSearchPage(page).rows
        val card = rows.filterIsInstance<SearchResult.Browse>().single()
        assertEquals("UCcardArtist", card.item.browseId)
        val song = rows.filterIsInstance<SearchResult.Track>().single().song
        assertEquals("UCcardArtist", song.artistId)
        assertEquals("Radiohead", song.artist)
    }

    @Test
    fun searchSongCredits_useChannelId() {
        val page = json(
            """
            { "contents": [ { "musicResponsiveListItemRenderer": {
              "playlistItemData": { "videoId": "trackvid" },
              "flexColumns": [
                ${column("Street Spirit")},
                { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [
                  { "text": "Song" },
                  { "text": " • " },
                  { "text": "Radiohead", "navigationEndpoint": ${artistEndpoint("MPLAUCr_iyUANcn9OX_yy9piYoLw")} }
                ] } } }
              ]
            } } ] }
            """,
        )

        val song = InnertubeParser.parseSearchPage(page).rows
            .filterIsInstance<SearchResult.Track>()
            .single()
            .song
        assertEquals("UCr_iyUANcn9OX_yy9piYoLw", song.artistId)
        assertEquals(listOf("UCr_iyUANcn9OX_yy9piYoLw"), song.artists.mapNotNull { it.browseId })
    }

    @Test
    fun libraryArtistRowsAndCards_useChannelId() {
        val page = json(
            """
            { "contents": [
              { "musicResponsiveListItemRenderer": {
                "flexColumns": [ ${column("Radiohead")}, ${column("Artist")} ],
                "navigationEndpoint": ${artistEndpoint("MPLAUCr_iyUANcn9OX_yy9piYoLw")}
              } },
              { "musicTwoRowItemRenderer": {
                "title": { "runs": [ { "text": "Thom Yorke" } ] },
                "subtitle": { "runs": [ { "text": "Artist" } ] },
                "navigationEndpoint": ${artistEndpoint("MPLAUCthom")}
              } }
            ] }
            """,
        )

        val ids = InnertubeParser.parseLibraryItemPage(page).items.map { it.browseId }.toSet()
        assertEquals(setOf("UCr_iyUANcn9OX_yy9piYoLw", "UCthom"), ids)
    }

    @Test
    fun chartArtistRow_usesChannelId() {
        val page = json(
            """
            { "contents": { "singleColumnBrowseResultsRenderer": { "tabs": [ {
              "tabRenderer": { "content": { "sectionListRenderer": { "contents": [ {
                "musicCarouselShelfRenderer": {
                  "header": { "musicCarouselShelfBasicHeaderRenderer": {
                    "title": { "runs": [ { "text": "Top artists" } ] }
                  } },
                  "contents": [ { "musicResponsiveListItemRenderer": {
                    "flexColumns": [ ${column("Radiohead")}, ${column("206M monthly audience")} ],
                    "navigationEndpoint": ${artistEndpoint("MPLAUCr_iyUANcn9OX_yy9piYoLw")}
                  } } ]
                }
              } ] } } }
            } ] } } }
            """,
        )

        val item = InnertubeParser.parseHome(page).single().items.single()
        assertEquals("UCr_iyUANcn9OX_yy9piYoLw", item.browseId)
    }
}
