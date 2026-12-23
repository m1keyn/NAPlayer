package com.noagenda.archive.data

import com.noagenda.archive.data.model.UniverseCategory
import com.noagenda.archive.data.model.UniverseResource

object UniverseCatalog {
    val resources: List<UniverseResource> = listOf(
        // Core & Show Notes
        UniverseResource(
            title = "No Agenda Show Archive",
            subtitle = "Official archive of all 1,917 episodes (2007–2026)",
            url = "https://noagendashow.net/podcast/all/",
            category = UniverseCategory.CORE,
            badge = "Official"
        ),
        UniverseResource(
            title = "No Agenda Shownotes Archive",
            subtitle = "Complete historical show notes & producer clip sources",
            url = "http://archive.noagendanotes.com",
            category = UniverseCategory.CORE,
            badge = "Notes"
        ),
        UniverseResource(
            title = "Dvorak's No Agenda Hub",
            subtitle = "John C. Dvorak's show portal, newsletter & commentary",
            url = "https://dvorak.org/na/",
            category = UniverseCategory.CORE
        ),
        UniverseResource(
            title = "Dvorak Substack",
            subtitle = "John C. Dvorak's writing and media criticism",
            url = "https://dvorak.substack.com/",
            category = UniverseCategory.CORE
        ),

        // Search, BingIt & MCP
        UniverseResource(
            title = "BingIt.io (search.noagendashow.net)",
            subtitle = "Full-text AI transcript & clip search across the entire archive",
            url = "https://search.noagendashow.net/",
            category = UniverseCategory.SEARCH_AI,
            badge = "Built-in"
        ),
        UniverseResource(
            title = "Ask My Clanker — Adam Curry MCP",
            subtitle = "Adam Curry's public MCP server & directory (askmyclanker.com/adam)",
            url = "https://askmyclanker.com/",
            category = UniverseCategory.SEARCH_AI,
            badge = "MCP"
        ),
        UniverseResource(
            title = "PodcastIndex.org",
            subtitle = "Open podcast directory & Podcasting 2.0 namespace co-founded by Adam Curry",
            url = "https://podcastindex.org/",
            category = UniverseCategory.SEARCH_AI,
            badge = "PC 2.0"
        ),

        // Value 4 Value & Podcasting 2.0
        UniverseResource(
            title = "No Agenda Donations",
            subtitle = "Hit the hosts in the mouth — Value 4 Value producer support",
            url = "https://www.noagendadonations.com/",
            category = UniverseCategory.V4V,
            badge = "V4V"
        ),
        UniverseResource(
            title = "Value4Value.info",
            subtitle = "The Value 4 Value model & Lightning boostagram ecosystem",
            url = "https://value4value.info/",
            category = UniverseCategory.V4V
        ),
        UniverseResource(
            title = "No Agenda Shop",
            subtitle = "Official No Agenda gear, hoodies, pins, and producer swag",
            url = "https://noagendashop.com/",
            category = UniverseCategory.V4V
        ),

        // Community & Live
        UniverseResource(
            title = "VoidZero Stream & Community",
            subtitle = "The No Agenda live stream & Troll Room community successor",
            url = "https://voidzero.stream/community/",
            category = UniverseCategory.COMMUNITY,
            badge = "Live"
        ),
        UniverseResource(
            title = "No Agenda Meetups",
            subtitle = "Find local producer meetups around the world",
            url = "https://noagendameetups.com/",
            category = UniverseCategory.COMMUNITY
        ),
        UniverseResource(
            title = "No Agenda Fun",
            subtitle = "Community portal, tools, clips, and producer projects",
            url = "https://noagendafun.com/",
            category = UniverseCategory.COMMUNITY
        ),

        // Art, Clips & Reference
        UniverseResource(
            title = "No Agenda Art Generator",
            subtitle = "Browse & submit legendary producer episode album artwork",
            url = "https://noagendaartgenerator.com/",
            category = UniverseCategory.ART_FUN,
            badge = "Art"
        ),
        UniverseResource(
            title = "The No Agenda Glossary",
            subtitle = "In The Morning, M5M, Karma, Dimes, Boots on the Ground & more",
            url = "https://noagendaglossary.com/",
            category = UniverseCategory.ART_FUN,
            badge = "Wiki"
        ),
        UniverseResource(
            title = "Show Summaries (blugs.com/na)",
            subtitle = "Detailed written episode summaries across the archive",
            url = "https://www.blugs.com/na/",
            category = UniverseCategory.ART_FUN
        ),
        UniverseResource(
            title = "Animated No Agenda",
            subtitle = "Classic show moments animated by Dame Jennifer",
            url = "https://www.youtube.com/c/AnimatedNoAgenda",
            category = UniverseCategory.ART_FUN
        ),
        UniverseResource(
            title = "Jingle Catalog by Phoneboy",
            subtitle = "Play and download iconic No Agenda jingles & ringtones",
            url = "https://phoneboy.com/noagenda-ringtones",
            category = UniverseCategory.ART_FUN
        ),
        UniverseResource(
            title = "Noagendle",
            subtitle = "Daily No Agenda word puzzle game",
            url = "http://noagendle.com/",
            category = UniverseCategory.ART_FUN
        ),
        UniverseResource(
            title = "Gitmo List",
            subtitle = "Community tracker of show lore & references",
            url = "https://gitmolist.org/",
            category = UniverseCategory.ART_FUN
        ),
        UniverseResource(
            title = "No Agenda Torrents",
            subtitle = "Community-seeded archive torrents for permanent preservation",
            url = "https://www.noagendatorrents.com/",
            category = UniverseCategory.ART_FUN
        ),

        // Sister Shows / Podroll
        UniverseResource(
            title = "Party Line Show",
            subtitle = "Successor live call-in & media show from the No Agenda universe",
            url = "https://www.partylineshow.com/",
            category = UniverseCategory.PODROLL
        ),
        UniverseResource(
            title = "Curry and The Keeper",
            subtitle = "Adam & Tina Curry — life, love, and wine (on official podroll)",
            url = "https://www.curryandthekeeper.com/",
            category = UniverseCategory.PODROLL
        ),
        UniverseResource(
            title = "DH Unplugged",
            subtitle = "John C. Dvorak & Andrew Horowitz on markets & tech",
            url = "https://dhunplugged.com/",
            category = UniverseCategory.PODROLL
        ),
        UniverseResource(
            title = "Podcasting 2.0",
            subtitle = "Adam Curry & Dave Jones building open podcast standards",
            url = "https://podcastindex.org/",
            category = UniverseCategory.PODROLL
        )
    )
}
