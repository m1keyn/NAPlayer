package com.noagenda.archive

import com.noagenda.archive.data.remote.AdamCurryMcpClient
import com.noagenda.archive.data.remote.ArchiveHtmlParser
import com.noagenda.archive.data.remote.BingItClient
import com.noagenda.archive.data.remote.ChaptersAndTranscriptParser
import com.noagenda.archive.data.remote.RssPodcast20Parser
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ParsersAndClientsTest {

    @Test
    fun parseArchiveHtml_filtersEmptyCodesHandlesDecimalsAndInfersYear() {
        val html = """
            <div class="archive-list">
              <a href="/listen/1916" class="episode">
                <span>1916: The Final Episode</span>
                <span>October 30th</span>
              </a>
              <a href="/listen/" class="episode">
                <span>: 1861 - &quot;Cone of Uncertainty</span>
                <span>April 19th</span>
              </a>
              <a href="/listen/776.5" class="episode">
                <span>776.5: No Agenda Funnies</span>
                <span>November 26th, 2015</span>
              </a>
              <a href="/listen/1" class="episode">
                <span>1: No Agenda 001</span>
                <span>October 26th, 2007</span>
              </a>
            </div>
        """.trimIndent()

        val episodes = ArchiveHtmlParser.parseArchiveHtml(html, defaultCurrentYear = 2026)
        assertEquals(3, episodes.size)

        assertEquals("1916", episodes[0].code)
        assertEquals("The Final Episode", episodes[0].title)
        assertEquals(2026, episodes[0].year)
        assertEquals("October 30th, 2026", episodes[0].dateDisplay)
        assertEquals("http://1916.noagendanotes.com", episodes[0].shownotesUrl)

        assertEquals("776.5", episodes[1].code)
        assertEquals(776.5, episodes[1].numericCode, 0.001)
        assertEquals(2015, episodes[1].year)

        assertEquals("1", episodes[2].code)
        assertEquals(2007, episodes[2].year)
        assertNull(episodes[2].shownotesUrl)
    }

    @Test
    fun parseEpisodePage_resolvesRelativeAudioAndCoverUrls() {
        val html = """
            <section class="episode-hero">
              <a href="/media/episodes/na-1.mp3"
                 data-play-metadata-value="{&quot;code&quot;:&quot;1&quot;,&quot;src&quot;:&quot;/media/episodes/na-1.mp3&quot;,&quot;duration&quot;:2268,&quot;publishedAt&quot;:&quot;2007-10-26&quot;,&quot;cover&quot;:&quot;/build/images/placeholder_large.jpg&quot;}">
              </a>
            </section>
        """.trimIndent()

        val details = ArchiveHtmlParser.parseEpisodePage("1", html)
        assertEquals("https://noagendashow.net/media/episodes/na-1.mp3", details.audioUrl)
        assertEquals("https://noagendashow.net/build/images/placeholder_large.jpg", details.coverLargeUrl)
        assertEquals(2268, details.durationSeconds)
        assertEquals("2007-10-26", details.publishedDateIso)
    }

    @Test
    fun parseShownotesPage_extractsAdamCurryLinkAndCollapsibleTree() {
        val html = """
            <a href="http://adam.curry.com/html/NoAgendaEpisode1916T-Uny5qiyV4RQKOdVDGj9AtK.html" class="btn">View Shownotes on adam.curry.com</a>
            <div data-controller="shownotes">
              <div class="shownotes">
                <details>
                  <summary>00 BRACE FOR IMPACT</summary>
                  <div class="shownotes">
                    <div class="outline">Clips — 10</div>
                    <details>
                      <summary>01 Clip One</summary>
                      <div class="shownotes">
                        <div class="outline"><a href="https://youtube.com/watch?v=abc">Source</a></div>
                      </div>
                    </details>
                  </div>
                </details>
              </div>
            </div>
        """.trimIndent()

        val doc = ArchiveHtmlParser.parseShownotesPage("1916", html)
        assertTrue(doc.available)
        assertEquals("http://adam.curry.com/html/NoAgendaEpisode1916T-Uny5qiyV4RQKOdVDGj9AtK.html", doc.externalUrl)
        assertEquals(1, doc.sections.size)
        assertEquals("00 BRACE FOR IMPACT", doc.sections[0].title)
        assertEquals(1, doc.sections[0].children.size)
        assertEquals("https://youtube.com/watch?v=abc", doc.sections[0].children[0].links[0].url)
    }

    @Test
    fun parseRssFeed_extractsPodcast20ChaptersValuePeopleAndPodroll() {
        val xml = """
            <rss xmlns:itunes="http://www.itunes.com/dtds/podcast-1.0.dtd" xmlns:podcast="https://podcastindex.org/namespace/1.0">
              <channel>
                <title>No Agenda Show</title>
                <podcast:funding url="https://noagendadonations.com">Support the Show!</podcast:funding>
                <podcast:podroll>
                  <podcast:remoteItem feedGuid="abc" feedUrl="https://mp3s.nashownotes.com/catkrss.xml"/>
                </podcast:podroll>
                <item>
                  <title>1916 "The Final Episode"</title>
                  <link>http://1916.noagendanotes.com</link>
                  <enclosure url="https://op3.dev/e/mp3s.nashownotes.com/NA-1916-2026-10-29-Final.mp3" type="audio/mpeg" length="100"/>
                  <itunes:duration>20956</itunes:duration>
                  <itunes:image href="https://noagendaassets.com/enc/1916.jpg"/>
                  <podcast:chapters url="https://reflex.livewire.io/chapters/podcast/guid/item/http://1916.noagendanotes.com/chapters/https://mp3s.nashownotes.com/NA-1916-Chapters.json" type="application/json"/>
                  <podcast:transcript url="https://mp3s.nashownotes.com/NA-1916-Captions.srt" type="application/srt"/>
                  <podcast:person role="host" group="cast">Adam Curry</podcast:person>
                  <podcast:value type="lightning" method="keysend">
                    <podcast:valueRecipient name="No Agenda Show" type="lnaddress" address="no_agenda_show@strike.me" split="59"/>
                  </podcast:value>
                </item>
              </channel>
            </rss>
        """.trimIndent()

        val channel = RssPodcast20Parser.parseFeed(xml)
        assertEquals("https://noagendadonations.com", channel.fundingUrl)
        assertEquals(1, channel.podroll.size)
        assertEquals("Curry and The Keeper", channel.podroll[0].title)
        assertEquals(1, channel.items.size)

        val item = channel.items[0]
        assertEquals("1916", item.code)
        assertEquals("https://mp3s.nashownotes.com/NA-1916-Chapters.json", item.chaptersUrl)
        assertEquals("https://mp3s.nashownotes.com/NA-1916-Captions.srt", item.transcriptUrl)
        assertEquals("https://noagendaassets.com/enc/1916.jpg", item.coverLargeUrl)
        assertEquals(1, item.people.size)
        assertNotNull(item.valueInfo)
        assertEquals(59, item.valueInfo!!.recipients[0].split)
    }

    @Test
    fun parseChaptersAndSrt_extractsTimestampsAndArtwork() {
        val chaptersJson = """
            {
              "version": "1.2.0",
              "chapters": [
                {"startTime": 0.0, "title": "Opening", "img": "https://example.com/art1.jpg"},
                {"startTime": 106.7, "title": "Andrew Horowitz", "img": "https://example.com/art2.jpg"}
              ]
            }
        """.trimIndent()
        val chapters = ChaptersAndTranscriptParser.parseChaptersJson(chaptersJson)
        assertEquals(2, chapters.size)
        assertEquals(106_700L, chapters[1].startTimeMs)
        assertEquals("https://example.com/art2.jpg", chapters[1].imgUrl)

        val srt = """
            1
            00:00:00,080 --> 00:00:04,470
            In the morning everybody!

            2
            00:01:02,500 --> 00:01:05,000
            This is No Agenda.
        """.trimIndent()
        val cues = ChaptersAndTranscriptParser.parseSrt(srt)
        assertEquals(2, cues.size)
        assertEquals(80L, cues[0].startTimeMs)
        assertEquals(62_500L, cues[1].startTimeMs)
        assertEquals("This is No Agenda.", cues[1].text)
    }

    @Test
    fun parseBingItHtml_extractsEpisodeAndTimestampedSnippets() {
        val html = """
            <p>Found 1890 episodes for "in the morning"</p>
            <div id="search-results">
              <article class="card">
                <img src="/media/assets/abc/images/artwork_large.webp" />
                <time>Sun 20 Apr 2025</time>
                <h2><a href="/episode/1757-word-veto?q=in+the+morning">1757: Word Veto</a></h2>
                <a href="/episode/1757-word-veto?q=in+the+morning&amp;t=3%3A30%3A10" class="snippet-item">
                  <span class="badge">3:30:10</span>
                  <p>In the morning everybody!</p>
                </a>
              </article>
            </div>
        """.trimIndent()

        val resp = BingItClient.parseSearchHtml("in the morning", html)
        assertEquals(1, resp.results.size)
        val first = resp.results[0]
        assertEquals("1757", first.episodeCode)
        assertEquals("https://search.noagendashow.net/media/assets/abc/images/artwork_large.webp", first.artworkUrl)
        assertEquals(1, first.matches.size)
        assertEquals(((3 * 3600L) + (30 * 60L) + 10L) * 1000L, first.matches[0].startTimeMs)
    }

    @Test
    fun parseMcpHits_extractsNoAgendaEpisodeCodeAndSeconds() {
        val arrJson = """
            [
              {
                "item_id": "na-1063",
                "anchor": "t00:59:18-00:59:21",
                "title": "No Agenda 1063",
                "date": "2018-08-26T12:00:00Z",
                "original_url": "https://www.noagendashow.net/listen/1063",
                "type": "episode",
                "start_seconds": 3558.0,
                "snippet": "[M5M]? What's [M5M]?"
              }
            ]
        """.trimIndent()

        val arr = Json.parseToJsonElement(arrJson).jsonArray
        val hits = AdamCurryMcpClient.parseHitsFromArray(arr)
        assertEquals(1, hits.size)
        assertEquals("1063", hits[0].episodeCode)
        assertEquals(3_558_000L, hits[0].startTimeMs)
        assertEquals("M5M? What's M5M?", hits[0].snippet)
    }
}
