package io.github.takafu.webdroid.agent

import android.content.Context
import android.webkit.WebResourceResponse
import androidx.webkit.WebViewAssetLoader
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream

/**
 * Serves workspace HTML files to the WebView through [WebViewAssetLoader] under
 * the fixed https origin `https://webdroid.workspace/ws/<relative-path>`.
 *
 * Why an interception origin instead of a `file://` URL: a real http(s) origin
 * means relative links, form submits, CSS/JS/image assets, and back/forward
 * history all behave like a normal site. Loading a file:// page instead gives a
 * null origin, so relative scripts resolve against the filesystem, localStorage
 * is partitioned oddly, and many dev setups simply refuse to run.
 *
 * Termux writes into the shared `workspace/` directory; this class reads from
 * there directly, no sockets and no health checks to fail.
 */
class WorkspacePathHandler(
    private val context: Context,
    private val workspaceDir: File,
    private val rootDocProvider: () -> String? = { "index.html" },
) : WebViewAssetLoader.PathHandler {

    /**
     * Maps a request path to a workspace file. The synthetic "ws/" prefix is
     * stripped so both /ws/index.html and root-relative /style.css resolve from
     * the workspace root. Blank paths resolve to the workspace index, never to
     * the currently loaded document. Traversal is rejected.
     */
    override fun handle(path: String): WebResourceResponse? {
        if (!workspaceDir.isDirectory) {
            return notFound(
                "Workspace directory is not available: ${workspaceDir.absolutePath}. " +
                    "Set it with POST /workspace."
            )
        }
        // Android 11+ blocks reading another app's private data outright. That
        // is a configuration problem, not a missing file, and the two must not
        // look the same or every request appears as "not found".
        if (!workspaceDir.canRead()) {
            return notFound(
                "Workspace directory is not readable by this app: " +
                    "${workspaceDir.absolutePath}. Android does not allow reading " +
                    "another app's private data (e.g. Termux home). Use shared " +
                    "storage, or serve the files over http://localhost and preview " +
                    "them by port."
            )
        }
        val rel = sanitizeRelPath(path, rootDocProvider())
            ?: return notFound("Invalid path: /$path")
        val file = resolveFile(rel) ?: return notFound("Not found: /$rel")
        val stream = runCatching { FileInputStream(file) }.getOrNull()
            ?: return notFound("Read failed: /$rel")
        return WebResourceResponse(mimeFor(rel), null, stream)
    }

    /** Resolves a workspace-relative path to a real file, honouring the index fallback. */
    fun resolveFile(rel: String): File? {
        val direct = File(workspaceDir, rel)
        if (direct.isFile) return direct
        val asDir = File(direct, "index.html")
        if (asDir.isFile) return asDir
        return null
    }

    companion object {
        /** Hostname under which workspace pages are served. Pure marker, never resolves. */
        const val HOST = "webdroid.workspace"
        const val PATH_PREFIX = "/ws/"

        /**
         * Normalizes a request path to a workspace-relative file path.
         *
         * Traversal is rejected rather than clamped: a preview hub that serves
         * `/data/data/com.termux/files/home/.ssh/id_rsa` for a crafted path is
         * a remote file-read primitive, and the agent driving it is exactly the
         * caller that will try `../../..`.
         */
        fun sanitizeRelPath(path: String, rootDoc: String?): String? {
            var rel = path.trim().removePrefix("/")
            if (rel == "ws" || rel.startsWith("ws/")) {
                rel = rel.removePrefix("ws").removePrefix("/")
            }
            if (rel.isBlank()) {
                rel = rootDoc?.takeIf { it.isNotBlank() } ?: "index.html"
            }
            val segments = mutableListOf<String>()
            for (seg in rel.split('/')) {
                when (seg) {
                    "", "." -> {}
                    "..", "\\" -> return null
                    // A NUL byte can truncate the path in native layer APIs.
                    else -> if (seg.contains('\u0000')) return null else segments.add(seg)
                }
            }
            if (segments.isEmpty()) return null
            return segments.joinToString("/")
        }

        /** Builds the stable served URL for a workspace-relative file. */
        fun localFileUrl(rel: String): String {
            val normalized = rel.trim().removePrefix("/")
            if (sanitizeRelPath(normalized, null) == null) return "about:blank"
            val served = normalized.split('/').joinToString("/") { seg ->
                java.net.URLEncoder.encode(seg, "UTF-8")
            }
            return "https://$HOST$PATH_PREFIX$served"
        }

        fun mimeFor(rel: String): String = when (rel.substringAfterLast('.', "").lowercase()) {
            "html", "htm" -> "text/html"
            "css" -> "text/css"
            "js", "mjs" -> "application/javascript"
            "json" -> "application/json"
            "png" -> "image/png"
            "jpg", "jpeg" -> "image/jpeg"
            "gif" -> "image/gif"
            "svg" -> "image/svg+xml"
            "ico" -> "image/x-icon"
            "woff" -> "font/woff"
            "woff2" -> "font/woff2"
            "ttf" -> "font/ttf"
            "txt", "md" -> "text/plain"
            "wasm" -> "application/wasm"
            "webmanifest" -> "application/manifest+json"
            else -> "application/octet-stream"
        }

        private fun notFound(message: String) = WebResourceResponse(
            "text/plain",
            "utf-8",
            404,
            "Not Found",
            mapOf("Cache-Control" to "no-store"),
            ByteArrayInputStream(message.toByteArray(Charsets.UTF_8)),
        )
    }
}