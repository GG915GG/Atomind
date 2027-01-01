package com.atomind.chat.data.model

/** Minimal mime-type table so the app can pick the right content part without a library. */
object MediaTypes {
    const val IMAGE_JPEG = "image/jpeg"
    const val IMAGE_PNG = "image/png"
    const val IMAGE_WEBP = "image/webp"
    const val IMAGE_GIF = "image/gif"
    const val AUDIO_WAV = "audio/wav"
    const val AUDIO_MP3 = "audio/mpeg"
    const val AUDIO_M4A = "audio/mp4"
    const val PDF = "application/pdf"
    const val TEXT = "text/plain"

    private val byExtension = mapOf(
        // ---- images ----
        "jpg" to IMAGE_JPEG,
        "jpeg" to IMAGE_JPEG,
        "jpe" to IMAGE_JPEG,
        "jfif" to IMAGE_JPEG,
        "png" to IMAGE_PNG,
        "webp" to IMAGE_WEBP,
        "gif" to IMAGE_GIF,
        "svg" to "image/svg+xml",
        "bmp" to "image/bmp",
        "ico" to "image/x-icon",
        "tif" to "image/tiff",
        "tiff" to "image/tiff",
        "heic" to "image/heic",
        "heif" to "image/heif",
        "avif" to "image/avif",
        // ---- audio ----
        "wav" to AUDIO_WAV,
        "mp3" to AUDIO_MP3,
        "m4a" to AUDIO_M4A,
        "flac" to "audio/flac",
        "ogg" to "audio/ogg",
        "oga" to "audio/ogg",
        "opus" to "audio/opus",
        "aac" to "audio/aac",
        "wma" to "audio/x-ms-wma",
        "amr" to "audio/amr",
        "aiff" to "audio/aiff",
        "aif" to "audio/aiff",
        "mid" to "audio/midi",
        "midi" to "audio/midi",
        // ---- video ----
        "mp4" to "video/mp4",
        "m4v" to "video/mp4",
        "mov" to "video/quicktime",
        "webm" to "video/webm",
        "mkv" to "video/x-matroska",
        "avi" to "video/x-msvideo",
        "flv" to "video/x-flv",
        "wmv" to "video/x-ms-wmv",
        "mpeg" to "video/mpeg",
        "mpg" to "video/mpeg",
        "3gp" to "video/3gpp",
        "m2ts" to "video/mp2t",
        // ---- documents ----
        "pdf" to PDF,
        "doc" to "application/msword",
        "docx" to "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
        "rtf" to "application/rtf",
        "odt" to "application/vnd.oasis.opendocument.text",
        "xls" to "application/vnd.ms-excel",
        "xlsx" to "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
        "xlsm" to "application/vnd.ms-excel.sheet.macroEnabled.12",
        "xlsb" to "application/vnd.ms-excel.sheet.binary.macroEnabled.12",
        "ods" to "application/vnd.oasis.opendocument.spreadsheet",
        "csv" to "text/csv",
        "tsv" to "text/tab-separated-values",
        "ppt" to "application/vnd.ms-powerpoint",
        "pptx" to "application/vnd.openxmlformats-officedocument.presentationml.presentation",
        "pps" to "application/vnd.ms-powerpoint",
        "ppsx" to "application/vnd.openxmlformats-officedocument.presentationml.slideshow",
        "odp" to "application/vnd.oasis.opendocument.presentation",
        // ---- text / code / config ----
        "txt" to TEXT,
        "text" to TEXT,
        "log" to TEXT,
        "md" to "text/markdown",
        "markdown" to "text/markdown",
        "json" to "application/json",
        "jsonl" to "application/jsonl",
        "xml" to "application/xml",
        "yaml" to "application/yaml",
        "yml" to "application/yaml",
        "toml" to "application/toml",
        "ini" to "text/plain",
        "cfg" to "text/plain",
        "conf" to "text/plain",
        "html" to "text/html",
        "htm" to "text/html",
        "xhtml" to "application/xhtml+xml",
        "css" to "text/css",
        "scss" to "text/x-scss",
        "less" to "text/x-less",
        "js" to "text/javascript",
        "mjs" to "text/javascript",
        "cjs" to "text/javascript",
        "jsx" to "text/jsx",
        "ts" to "text/x-typescript",
        "tsx" to "text/tsx",
        "vue" to "text/x-vue",
        "svelte" to "text/x-svelte",
        "py" to "text/x-python",
        "pyi" to "text/x-python",
        "java" to "text/x-java",
        "kt" to "text/x-kotlin",
        "kts" to "text/x-kotlin",
        "c" to "text/x-c",
        "h" to "text/x-c",
        "cpp" to "text/x-c++",
        "cc" to "text/x-c++",
        "cxx" to "text/x-c++",
        "hpp" to "text/x-c++",
        "cs" to "text/x-csharp",
        "go" to "text/x-go",
        "rs" to "text/x-rust",
        "rb" to "text/x-ruby",
        "php" to "text/x-php",
        "swift" to "text/x-swift",
        "dart" to "text/x-dart",
        "lua" to "text/x-lua",
        "pl" to "text/x-perl",
        "r" to "text/x-r",
        "scala" to "text/x-scala",
        "sh" to "text/x-sh",
        "bash" to "text/x-sh",
        "zsh" to "text/x-sh",
        "fish" to "text/x-sh",
        "bat" to "text/x-batch",
        "ps1" to "text/x-powershell",
        "sql" to "application/sql",
        "graphql" to "application/graphql",
        "proto" to "text/x-protobuf",
        "tex" to "application/x-tex",
        "latex" to "application/x-tex",
        "dockerfile" to "text/plain",
        "makefile" to "text/x-makefile",
        // ---- archives / packages ----
        "zip" to "application/zip",
        "tar" to "application/x-tar",
        "gz" to "application/gzip",
        "tgz" to "application/gzip",
        "bz2" to "application/x-bzip2",
        "xz" to "application/x-xz",
        "7z" to "application/x-7z-compressed",
        "rar" to "application/vnd.rar",
        "zst" to "application/zstd",
        "lz4" to "application/x-lz4",
        "apk" to "application/vnd.android.package-archive",
        "aab" to "application/octet-stream",
        "jar" to "application/java-archive",
        "iso" to "application/x-iso9660-image",
        "dmg" to "application/x-apple-diskimage",
        // ---- misc ----
        "ttf" to "font/ttf",
        "otf" to "font/otf",
        "woff" to "font/woff",
        "woff2" to "font/woff2",
        "wasm" to "application/wasm"
    )

    /** Maximum extension length we copy into the app-private file name. */
    private const val MAX_EXT_LENGTH = 12

    fun fromName(name: String): String {
        val ext = name.substringAfterLast('.', "").lowercase()
        return byExtension[ext] ?: "application/octet-stream"
    }

    /**
     * Lowercased extension without the dot, sanitised for use in a file name (`[a-z0-9]{1,12}`).
     * Returns an empty string when the name has no usable extension.
     */
    fun safeExtension(name: String): String {
        val base = name.substringAfterLast('/').substringAfterLast('\\')
        val dot = base.lastIndexOf('.')
        if (dot <= 0 || dot == base.length - 1) return ""
        val ext = base.substring(dot + 1).lowercase()
        if (ext.length > MAX_EXT_LENGTH || !ext.all { it in 'a'..'z' || it in '0'..'9' }) return ""
        return ext
    }

    fun isImage(mime: String) = mime.startsWith("image/")
    fun isAudio(mime: String) = mime.startsWith("audio/")
    fun isVideo(mime: String) = mime.startsWith("video/")
    fun isPdf(mime: String) = mime == PDF

    /** Canonical kind stored on [Attachment.kind]. */
    fun kindOf(mime: String): String = when {
        isImage(mime) -> "image"
        isAudio(mime) -> "audio"
        isVideo(mime) -> "video"
        else -> "file"
    }
}
