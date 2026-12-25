# Sample config: custom URL tiles and channel lists

Heim can show dock tiles that open a web page, a direct stream, or a channel picker.
None are included by default. Add them in code and rebuild.

## URL tiles

Edit `UrlShortcuts.all` in
`app/src/main/java/com/navadeep/kanso/tv/launcher/data/UrlShortcut.kt`.
Each entry needs an id starting with `url:`, a label, and short tile text.

```kotlin
object UrlShortcuts {
    val all = listOf(
        // A web page, opened in an app that handles links or in the built-in WebView.
        UrlShortcut(
            id = "url:example-news",
            label = "Example News",
            tileText = "NEWS",
            url = "https://news.example.com/live/",
        ),
        // A direct HLS stream, played in the native full-screen player, with the web page as fallback.
        UrlShortcut(
            id = "url:example-stream",
            label = "Example Stream",
            tileText = "LIVE",
            url = "https://streams.example.com/live/master.m3u8",
            kind = ShortcutKind.Stream,
            streamUrl = "https://streams.example.com/live/master.m3u8",
        ),
        // Opens the channel picker, which lists the channels below.
        UrlShortcut(
            id = "url:example-channels",
            label = "Example Channels",
            tileText = "CH",
            url = "https://tv.example.com/live/",
            kind = ShortcutKind.ChannelPicker,
        ),
    )
}
```

Optional fields: `banner` (a 16:9 drawable shown as tile art), `preferredPackage`, and `accent`.
Shortcut tiles can be moved in the dock, and their position is saved.

## Channel list

The channel picker reads `app/src/main/assets/thai_channels.json`, which ships with a few
placeholder entries pointing at `example.com`. Replace it with your own list in the same format
(see `channels.sample.json` in this folder): an array of objects with `nanoid`, `name`,
`sources.streams`, and optional `isGeoBlocked`. Entries without a stream are dropped.

The picker can also refresh from a Famelack-format country list. The source URL is
`SOURCE_URL` in
`app/src/main/java/com/navadeep/kanso/tv/launcher/data/ThaiChannels.kt`.

## Default dock

`DefaultDock.packages` in `app/src/main/java/com/navadeep/kanso/tv/launcher/data/DefaultDock.kt`
lists the apps put in the dock on first launch. URL tiles are added after them.
