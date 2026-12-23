# WebDroid Browser Automation Split

Ported from [takafu/webdroid](https://github.com/takafu/webdroid), extended for Termux agent use. Forked by AdrianM269. MIT license.

## What is WebDroid?

WebDroid is an Android browser-automation app for AI agents. It runs a headless Chrome-like WebView in a floating overlay ("bubble") on top of the screen, serving workspace HTML pages served at `http://localhost:8899` (loopback) so other apps can't read private data. From Termux you drive it over HTTP on port 8765.

## Base URL

`http://localhost:8765`

The server is started by the `AutomationService` (a special-use foreground service) and serves both the original webdroid surface (kept compatible) and the agent-facing endpoints ported from AndroidHarness.

## Endpoints

### Navigation
- `POST /navigate` — navigate to a URL
- `POST /back` — go back
- `POST /forward` — go forward
- `POST /refresh` — reload page

### Information
- `GET /url` — current URL
- `GET /title` — page title
- `GET /html` — full HTML (JSON escaped)
- `GET /ping` — health check (`{"success":true,"message":"pong","status":"ok"}`)
- `GET /screenshot` — screenshot as Base64 PNG

### Interaction
- `POST /click` — click element id or selector
- `POST /type` — type text (default replaces field; `append`/`clear_first`/`submit` options)
- `POST /scroll` — scroll direction/amount
- `POST /wait_for` — condition/value/timeout_ms
- `POST /logs` — console log level/source
- `POST /diagnostics`
- `POST /eruda` — Eruda injection toggle
- `POST /ports`, `/targets`, `/capabilities`

### Output
- `GET /snapshot` — structured snapshot JSON
- `GET /workspace` — list files under shared storage (requires `POST /workspace`)

### Services
- Starts a foreground service (`AutomationService`) on O.SDK 33+ (special-use foreground); on older SDK uses plain background service.
- Restore notification (`RESTORE_OVERLAYS` broadcast) brings back the floating bubble.

## Workflow

1. Install the base APK (`Termux-Multisplit-vX.Y.Z.apk`) first.
2. Launch Termux (top-right terminal icon). In Termux run:
   ```sh
   source ~/termux-agent-launcher-prototype/.opencode/skills/termux-multisplit/local.env
   ```
   which sets the pinned Termux test keystore env vars.
3. Open the sidebar with the top-left menu icon (left = menu, right = terminal).
4. **Install/Update Splits** — select one or more feature APKs only (e.g., `feature_counter`, `feature_webdroid`, `feature_app_build`). Version codes must match the installed base version code.
5. **Open WebDroid Browser** (button appears once `feature_webdroid` is installed). This launches the floating bubble and the HTTP automation server on `http://127.0.0.1:8765`.
6. Use the client library (`source ~/termux-agent-launcher-prototype/client/browser.sh`) or curl commands to navigate, evaluate JS, take screenshots, run logs, etc.
7. When needed, grant Termux permissions:
   ```sh
   rish -c 'export PATH=/system/bin:$PATH;
     pm grant com.termux.multisplit android.permission.SYSTEM_ALERT_WINDOW allow;
     pm grant com.termux.multisplit android.permission.FOREGROUND_SERVICE allow;
     pm grant com.termux.multisplit android.permission.POST_NOTIFICATIONS allow;
     pm grant com.termux.multisplit android.permission.REQUEST_INSTALL_PACKAGES allow;
     pm grant com.termux.multisplit android.permission.MANAGE_EXTERNAL_STORAGE allow;
     pm grant com.termux.multisplit android.permission.READ_EXTERNAL_STORAGE allow;
     pm grant com.termux.multisplit android.permission.WRITE_EXTERNAL_STORAGE allow;
   '
   Then install/update splits via `pm install-create -r ... pm install-write ... pm install-commit ...`.
8. Remove a split via **Remove Split**.
9. Replace the base/appset via **Update Base Apk**.

## Client Library (bash)

```bash
source ~/termux-agent-launcher-prototype/client/browser.sh
```

Helper functions:
- `browser_goto <url>` — POST /navigate
- `browser_back`, `browser_forward`, `browser_refresh`
- `browser_url`, `browser_title`, `browser_html`
- `browser_execute <script>`, `browser_eval <script>`
- `browser_screenshot [file]`
- `browser_ping`, `browser_bubble_start`, `browser_bubble_stop`, `browser_ua_default`, `browser_ua_google`, `browser_ua_custom`
- `browser_help`

Examples:
```bash
browser_goto "https://example.com"
browser_title
browser_url
browser_eval '{"script":"document.title"}'
browser_screenshot my-screenshot.png
browser_ping
browser_bubble_start
browser_ua_default
```

## Google Login

Use `browser_ua_google` before navigating to accounts.google.com, then complete the form, then `browser_ua_default`.

## Limitations

- No file upload
- No popup windows (new window/tab)
- No downloads
