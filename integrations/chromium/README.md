# Optional Chromium media bridge (macOS)

The extension shares metadata from a media tab that you explicitly select. It has no history or all-site permissions, makes no network requests itself, and does not read page content beyond media session metadata and playback state. It assumes Chrome/Chromium-style extension APIs and Python 3 on macOS. Browser playback controls, pages without Media Session metadata, and cross-origin embedded players are not supported by this bridge. Artwork is optional and limited to the exact Spotify and SoundCloud image URL formats already accepted by Aperture.

1. In Chrome, open Extensions → Manage extensions and enable Developer mode. Choose Load unpacked and select this directory.
2. Copy the extension ID shown by Chrome. Create the native messaging host manifest `~/Library/Application Support/Google/Chrome/NativeMessagingHosts/why.nully.aperture.media.json` using this template (replace the absolute executable path and extension ID). Create the directory if needed. Other Chromium-based browsers have their own native host manifest directory.
3. Make the host script executable (`chmod u+x /absolute/path/to/host.py`), and ensure Python 3 is available to the browser. The script must be kept in the path used by the manifest.

```json
{
  "name": "why.nully.aperture.media",
  "description": "Aperture local media metadata bridge",
  "path": "/absolute/path/to/host.py",
  "type": "stdio",
  "allowed_origins": ["chrome-extension://REPLACE_WITH_EXTENSION_ID/"]
}
```

Open a tab already playing media, then click the Aperture Media extension icon once. Click it again to stop sharing; the connection also stops on tab closure or navigation. No permissions or extensions are installed by Aperture itself. The host writes only an owner-readable current-media snapshot in `~/Library/Caches/ApertureBrowserMedia`, removes it when the session closes, and Aperture ignores snapshots older than five seconds. The browser bridge is read-only.
