# No Agenda Archive Player (`NAPlayer`)

A dedicated Android podcast player built exclusively for the complete **No Agenda Show** archive (`https://noagendashow.net/podcast/all/` — Episodes 1 through 1916, 2007–2026).

## Download & Install on Android

1. Tap **[Download NoAgendaArchive-v1.1.2.apk](https://github.com/m1keyn/NAPlayer/raw/main/releases/NoAgendaArchive-v1.1.2.apk)** on your Android phone.
2. Tap the downloaded APK in your browser/Files app.
3. If Android prompts you, enable **Install unknown apps** for your browser or Files app, then tap **Install**.

### Enabling in Android Auto (for sideloaded APKs)
Because Android Auto hides non-Play-Store apps by default until enabled once:
1. Open **Android Auto** settings on your phone (**Settings → Connected devices → Connection preferences → Android Auto**).
2. Scroll to the bottom and tap **Version** 10 times to unlock Developer settings.
3. Tap the top-right **⋮ menu → Developer settings** and check **Unknown sources**.
4. Reconnect to your car — **No Agenda Archive** will appear right in your Android Auto media launcher!

## Key Features

- **Home Screen Widget (1-Row & 2-Row Responsive)**: Resizes all the way down to a sleek 1-row (`4×1`) player bar or stretches to a full 2-row (`4×2`) card with Show Notes button — featuring live episode & Podcasting 2.0 chapter art, progress bar, Play/Pause with cold-start resume, and Skip Back/Forward.
- **Android Auto Ready**: Full Media3 `MediaLibraryService` car browse tree (*Continue Listening*, *Latest Episodes*, *Downloads*, *Up Next Queue*, *Browse by Year 2007–2026*, *Favorites*), episode completion progress badges, Google Assistant voice search, auto-resume on tap, and steering-wheel skip intervals.
- **Complete 1,917-Episode Archive**: Syncs all episodes from `noagendashow.net/podcast/all/` (including `.5` / `.6` specials) into a fast local Room database with year filtering, binge order (`1 → 1916` or `1916 → 1`), and quick **Jump to Episode #**.
- **Exact Resume on Launch**: Remembers the last played episode and exact millisecond position (plus progress for every episode) and restores it automatically on launch, with configurable Smart Rewind and optional Auto-Play.
- **Flagship Podcast Engine (Media3 ExoPlayer)**: Background `MediaLibraryService`, lock-screen & Bluetooth controls, variable speed (`0.5x–2.5x`), **Skip Silence**, **Voice Boost (+6.5 dB)**, customizable skip intervals, **Sleep Timer** (minutes, End of Chapter, End of Episode), **Up Next Queue**, timestamped **Bookmarks**, and offline **Downloads**.
- **Show Notes Integration**: Direct link to the No Agenda Show Notes website (`<code>.noagendanotes.com` / `adam.curry.com`) on every episode plus a native collapsible in-app show notes viewer with clickable clip sources.
- **Album Art & Podcasting 2.0**: High-res episode art, **dynamic per-chapter artwork** from `podcast:chapters` JSON (with ID3 `CHAP` fallback), zoomable artwork viewer, synced searchable `.srt` transcripts (with Adam Curry MCP transcript fallback for vintage episodes), `podcast:person`, `podcast:value` Lightning splits, `podcast:funding`, and `podcast:podroll`.
- **Built-in BingIt.io & Adam Curry MCP Search**: Search every spoken word across 19 years via `search.noagendashow.net` (`bingit.io`) and Adam Curry's public MCP server (`https://askmyclanker.com/adam` — `search`, `ask`, `thread`, `notes`, `recommends`, `listening`), with one-tap jump to the exact timestamp inside the player.
- **No Agenda Universe Hub**: Direct access to Value 4 Value splits & `noagendadonations.com`, Adam's live MCP recommendations, VoidZero Stream & Community, Art Generator, Glossary, Meetups, Jingles, Animated No Agenda, Noagendle, Dvorak's Hub, and sister shows.

## Building from Source

```bash
./gradlew testDebugUnitTest assembleDebug
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`.
