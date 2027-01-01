package com.atomind.chat.ui.chat

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.atomind.chat.R
import java.util.Locale

/**
 * File-format glyphs ported from DeepSeek Harness (DSH) for PrismChat's chat file cards.
 *
 * DSH renders traditional categories as a 28x28 inline-SVG file glyph coloured per category
 * (with a white fold and a white category mark or lettering) and code/config files as a
 * full-colour 20x20 rounded-square artwork. PrismChat has no SVG renderer at runtime, so all
 * artwork was pre-rasterised to 96x96 transparent PNGs in `res/drawable-nodpi` and is shown
 * through [painterResource] (bitmap, no vector support library needed).
 *
 * Classification mirrors DSH's `classifyFileType` (code-file-types.ts + FileTypeIcon.tsx):
 * exact code filenames, then code filename prefixes/suffixes, then code extensions, then the
 * README/CHANGELOG/CONTRIBUTING markdown names, then traditional document/media extensions.
 * PrismChat adds two DSH-style categories that DSH itself does not have: [audio] (music note
 * mark, teal) and [archive] (zipper mark, slate). Unknown or empty names fall back to [other].
 *
 * All lookups are pure and allocation-light; callers may invoke [classify] once per card.
 */
object DshFileIcons {

    // ---- Traditional DSH categories -------------------------------------------------------
    const val CODE = "code"
    const val EXCEL = "excel"
    const val HTML = "html"
    const val IMAGE = "image"
    const val MARKDOWN = "markdown"
    const val OTHER = "other"
    const val PDF = "pdf"
    const val PPT = "ppt"
    const val VIDEO = "video"
    const val WORD = "word"

    // ---- PrismChat additions (DSH-style glyph language) -----------------------------------
    const val AUDIO = "audio"
    const val ARCHIVE = "archive"

    /**
     * DSH code/configuration types (`CODE_FILE_TYPES`, 48 entries) whose glyph is the
     * full-colour square artwork. Swift is included via `swift-square-icon`, Flutter is
     * only reachable with a project context DSH passes in (we cannot read one from a file
     * name alone) but is still in the table below for completeness.
     */
    private val CODE_TYPES: Set<String> = hashSetOf(
        "angular", "c", "clojure", "cmake", "cpp", "csharp", "css", "dart", "docker",
        "elixir", "env", "erlang", "flutter", "git", "go", "graphql", "haskell", "ini",
        "java", "javascript", "json", "kotlin", "lua", "makefile", "node", "objective-c",
        "perl", "php", "powershell", "protobuf", "python", "r", "react", "ruby", "rust",
        "scala", "shell", "solidity", "sql", "svelte", "swift", "toml", "typescript",
        "vue", "wasm", "xml", "yaml", "zig",
    )

    /** Exact lowercase basenames -> code type (DSH `FILE_NAME_TYPES`). */
    private val NAME_TYPES: Map<String, String> = mapOf(
        ".bash_profile" to "shell",
        ".bashrc" to "shell",
        ".env" to "env",
        ".gitattributes" to "git",
        ".gitconfig" to "git",
        ".gitignore" to "git",
        ".gitmodules" to "git",
        ".mailmap" to "git",
        ".profile" to "shell",
        ".zprofile" to "shell",
        ".zshrc" to "shell",
        "bsdmakefile" to "makefile",
        "cmakelists.txt" to "cmake",
        "commit_editmsg" to "git",
        "compose.yaml" to "docker",
        "compose.yml" to "docker",
        "docker-compose.yaml" to "docker",
        "docker-compose.yml" to "docker",
        "dockerfile" to "docker",
        "gemfile" to "ruby",
        "gnumakefile" to "makefile",
        "guardfile" to "ruby",
        "makefile" to "makefile",
        "npm-shrinkwrap.json" to "node",
        "package-lock.json" to "node",
        "package.json" to "node",
        "podfile" to "ruby",
        "rakefile" to "ruby",
    )

    /** Lowercase filename prefixes -> code type (DSH `FILE_NAME_PREFIX_TYPES`). */
    private val NAME_PREFIX_TYPES: List<Pair<String, String>> = listOf(
        "dockerfile." to "docker",
        ".env." to "env",
    )

    /** Lowercase filename suffixes -> code type (DSH `FILE_NAME_SUFFIX_TYPES`). */
    private val NAME_SUFFIX_TYPES: List<Pair<String, String>> = listOf(
        ".component.ts" to "angular",
        ".component.html" to "angular",
        ".directive.ts" to "angular",
        ".service.ts" to "angular",
        ".module.ts" to "angular",
        ".pipe.ts" to "angular",
        ".guard.ts" to "angular",
        ".interceptor.ts" to "angular",
        ".dockerfile" to "docker",
    )

    /** Lowercase extension (without dot) -> code type (DSH `EXTENSION_TYPES` in code-file-types.ts). */
    private val CODE_EXTENSIONS: Map<String, String> = buildMap(160) {
        put("bash", "shell"); put("c", "c"); put("c++", "cpp"); put("cc", "cpp"); put("cfg", "ini")
        put("cjs", "javascript"); put("clj", "clojure"); put("cljc", "clojure"); put("cljs", "clojure")
        put("cmake", "cmake"); put("cpp", "cpp"); put("cs", "csharp"); put("csh", "shell"); put("css", "css")
        put("csx", "csharp"); put("cts", "typescript"); put("cxx", "cpp"); put("dart", "dart")
        put("dtd", "xml"); put("edn", "clojure"); put("env", "env"); put("erl", "erlang")
        put("es6", "javascript"); put("escript", "erlang"); put("ex", "elixir"); put("exs", "elixir")
        put("fish", "shell"); put("gemspec", "ruby"); put("go", "go"); put("gql", "graphql")
        put("graphql", "graphql"); put("h", "c"); put("h++", "cpp"); put("hh", "cpp"); put("hpp", "cpp")
        put("hrl", "erlang"); put("hs", "haskell"); put("hxx", "cpp"); put("ini", "ini"); put("ipp", "cpp")
        put("java", "java"); put("js", "javascript"); put("json", "json"); put("json5", "json")
        put("jsonc", "json"); put("jsx", "react"); put("ksh", "shell"); put("kt", "kotlin")
        put("kts", "kotlin"); put("lhs", "haskell"); put("lua", "lua"); put("m", "objective-c")
        put("mak", "makefile"); put("mjs", "javascript"); put("mk", "makefile"); put("mm", "objective-c")
        put("mts", "typescript"); put("node", "node"); put("pch", "objective-c"); put("php", "php")
        put("php3", "php"); put("php4", "php"); put("php5", "php"); put("phps", "php"); put("phtml", "php")
        put("pl", "perl"); put("plist", "xml"); put("pm", "perl"); put("pod", "perl"); put("proto", "protobuf")
        put("ps1", "powershell"); put("psd1", "powershell"); put("psm1", "powershell"); put("py", "python")
        put("pyi", "python"); put("pyw", "python"); put("pyx", "python"); put("r", "r"); put("rake", "ruby")
        put("rb", "ruby"); put("rmd", "r"); put("rs", "rust"); put("sc", "scala"); put("scala", "scala")
        put("sh", "shell"); put("sol", "solidity"); put("sql", "sql"); put("svelte", "svelte")
        put("swift", "swift"); put("t", "perl"); put("tcsh", "shell"); put("toml", "toml"); put("tpp", "cpp")
        put("ts", "typescript"); put("tsx", "react"); put("vue", "vue"); put("wasm", "wasm")
        put("wast", "wasm"); put("wat", "wasm"); put("xml", "xml"); put("xsd", "xml"); put("xsl", "xml")
        put("xslt", "xml"); put("yaml", "yaml"); put("yml", "yaml"); put("zig", "zig"); put("zsh", "shell")
    }

    /** Exact lowercase basenames -> traditional category (DSH `NAME_TYPES` in FileTypeIcon.tsx). */
    private val MARKDOWN_NAMES: Set<String> = hashSetOf("changelog", "contributing", "readme")

    /**
     * Lowercase extension -> traditional category. DSH's entries are kept verbatim
     * (FileTypeIcon.tsx `EXTENSION_TYPES`), extended with aliases that belong to the same
     * families (e.g. .jpe/.jfif images, .webp/.m4a, .sheet .pptx variants) plus the two
     * PrismChat-only families: audio and archive.
     */
    private val TRADITIONAL_EXTENSIONS: Map<String, String> = buildMap(140) {
        // DSH: code-ish extensions that use the generic `code` glyph
        put("scss", CODE); put("sass", CODE); put("less", CODE); put("vue", CODE); put("svelte", CODE)
        put("astro", CODE); put("bat", CODE); put("cmd", CODE)
        // DSH: excel / spreadsheet
        put("csv", EXCEL); put("tsv", EXCEL); put("xls", EXCEL); put("xlsx", EXCEL); put("xlsm", EXCEL)
        put("xlsb", EXCEL); put("xlt", EXCEL); put("xltx", EXCEL); put("xltm", EXCEL); put("ods", EXCEL)
        put("ots", EXCEL); put("fods", EXCEL); put("numbers", EXCEL); put("et", EXCEL)
        // DSH: html
        put("html", HTML); put("htm", HTML); put("xhtml", HTML)
        // DSH: image
        put("png", IMAGE); put("jpg", IMAGE); put("jpeg", IMAGE); put("gif", IMAGE); put("svg", IMAGE)
        put("webp", IMAGE); put("avif", IMAGE); put("bmp", IMAGE); put("ico", IMAGE); put("tif", IMAGE)
        put("tiff", IMAGE); put("heic", IMAGE); put("heif", IMAGE); put("jfif", IMAGE); put("jpe", IMAGE)
        put("jxl", IMAGE)
        // DSH: markdown
        put("md", MARKDOWN); put("mdx", MARKDOWN); put("markdown", MARKDOWN)
        // DSH: pdf
        put("pdf", PDF)
        // DSH: ppt / keynote
        put("ppt", PPT); put("pptx", PPT); put("key", PPT); put("pps", PPT); put("ppsx", PPT); put("pot", PPT)
        put("potx", PPT); put("odp", PPT)
        // DSH: video
        put("mp4", VIDEO); put("mov", VIDEO); put("m4v", VIDEO); put("webm", VIDEO); put("mkv", VIDEO)
        put("avi", VIDEO); put("mpg", VIDEO); put("mpeg", VIDEO); put("3gp", VIDEO); put("flv", VIDEO)
        put("wmv", VIDEO); put("m2ts", VIDEO)
        // NOTE: .ts / .mts stay code files (TypeScript) because DSH checks code extensions first.
        // DSH: word
        put("doc", WORD); put("docx", WORD); put("rtf", WORD); put("odt", WORD); put("pages", WORD)
        put("wps", WORD); put("dot", WORD); put("dotx", WORD)
        // PrismChat additions: audio (music note file glyph, teal)
        put("mp3", AUDIO); put("wav", AUDIO); put("m4a", AUDIO); put("flac", AUDIO); put("ogg", AUDIO)
        put("oga", AUDIO); put("opus", AUDIO); put("aac", AUDIO); put("wma", AUDIO); put("amr", AUDIO)
        put("aiff", AUDIO); put("aif", AUDIO); put("ape", AUDIO); put("mid", AUDIO); put("midi", AUDIO)
        put("weba", AUDIO); put("mka", AUDIO); put("alac", AUDIO); put("m4b", AUDIO)
        // PrismChat additions: archive (zipper file glyph, slate)
        put("zip", ARCHIVE); put("rar", ARCHIVE); put("7z", ARCHIVE); put("tar", ARCHIVE); put("gz", ARCHIVE)
        put("tgz", ARCHIVE); put("bz2", ARCHIVE); put("xz", ARCHIVE); put("zst", ARCHIVE); put("lz4", ARCHIVE)
        put("lz", ARCHIVE); put("cab", ARCHIVE); put("iso", ARCHIVE); put("dmg", ARCHIVE); put("jar", ARCHIVE)
        put("war", ARCHIVE); put("apk", ARCHIVE); put("aab", ARCHIVE); put("xapk", ARCHIVE);
        put("z", ARCHIVE); put("tbz2", ARCHIVE); put("txz", ARCHIVE); put("zipx", ARCHIVE)
    }

    /**
     * Classify a file name, path (either `/` or `\` separator) or bare extension into one of
     * the 60 icon kinds. Matching is case-insensitive. Never throws; unknown/blank -> [OTHER].
     *
     * @return a lowercase kind string (DSH code type, traditional category, audio, or archive).
     */
    fun classify(name: String): String {
        val base = basename(name).lowercase(Locale.ROOT)
        if (base.isEmpty()) return OTHER
        val dot = base.lastIndexOf('.')
        val ext = if (dot < 0) "" else base.substring(dot + 1)

        // 1. DSH code-file rules: exact name -> prefix -> suffix -> extension
        NAME_TYPES[base]?.let { return it }
        for ((prefix, type) in NAME_PREFIX_TYPES) {
            if (base.startsWith(prefix)) return type
        }
        for ((suffix, type) in NAME_SUFFIX_TYPES) {
            if (base.endsWith(suffix)) return type
        }
        CODE_EXTENSIONS[ext]?.let { return it }

        // 2. DSH special markdown names (README, CHANGELOG, CONTRIBUTING without extension)
        if (base in MARKDOWN_NAMES) return MARKDOWN

        // 3. Traditional DSH categories + PrismChat audio/archive aliases
        TRADITIONAL_EXTENSIONS[ext]?.let { return it }

        // 4. Fallback
        return OTHER
    }

    private fun basename(path: String): String {
        val cut = maxOf(path.lastIndexOf('/'), path.lastIndexOf('\\'))
        return if (cut >= 0) path.substring(cut + 1) else path
    }

    /** @return the drawable resource for [kind]; unknown kinds map to the "other" glyph. */
    @DrawableRes
    fun resourceFor(kind: String): Int = when (kind) {
        // ----- DSH full-colour code icons (48) -----
        "angular" -> R.drawable.dsh_file_icon_angular
        "c" -> R.drawable.dsh_file_icon_c
        "clojure" -> R.drawable.dsh_file_icon_clojure
        "cmake" -> R.drawable.dsh_file_icon_cmake
        "cpp" -> R.drawable.dsh_file_icon_cpp
        "csharp" -> R.drawable.dsh_file_icon_csharp
        "css" -> R.drawable.dsh_file_icon_css
        "dart" -> R.drawable.dsh_file_icon_dart
        "docker" -> R.drawable.dsh_file_icon_docker
        "elixir" -> R.drawable.dsh_file_icon_elixir
        "env" -> R.drawable.dsh_file_icon_env
        "erlang" -> R.drawable.dsh_file_icon_erlang
        "flutter" -> R.drawable.dsh_file_icon_flutter
        "git" -> R.drawable.dsh_file_icon_git
        "go" -> R.drawable.dsh_file_icon_go
        "graphql" -> R.drawable.dsh_file_icon_graphql
        "haskell" -> R.drawable.dsh_file_icon_haskell
        "ini" -> R.drawable.dsh_file_icon_ini
        "java" -> R.drawable.dsh_file_icon_java
        "javascript" -> R.drawable.dsh_file_icon_javascript
        "json" -> R.drawable.dsh_file_icon_json
        "kotlin" -> R.drawable.dsh_file_icon_kotlin
        "lua" -> R.drawable.dsh_file_icon_lua
        "makefile" -> R.drawable.dsh_file_icon_makefile
        "node" -> R.drawable.dsh_file_icon_node
        "objective-c" -> R.drawable.dsh_file_icon_objective_c
        "perl" -> R.drawable.dsh_file_icon_perl
        "php" -> R.drawable.dsh_file_icon_php
        "powershell" -> R.drawable.dsh_file_icon_powershell
        "protobuf" -> R.drawable.dsh_file_icon_protobuf
        "python" -> R.drawable.dsh_file_icon_python
        "r" -> R.drawable.dsh_file_icon_r
        "react" -> R.drawable.dsh_file_icon_react
        "ruby" -> R.drawable.dsh_file_icon_ruby
        "rust" -> R.drawable.dsh_file_icon_rust
        "scala" -> R.drawable.dsh_file_icon_scala
        "shell" -> R.drawable.dsh_file_icon_shell
        "solidity" -> R.drawable.dsh_file_icon_solidity
        "sql" -> R.drawable.dsh_file_icon_sql
        "svelte" -> R.drawable.dsh_file_icon_svelte
        "swift" -> R.drawable.dsh_file_icon_swift
        "toml" -> R.drawable.dsh_file_icon_toml
        "typescript" -> R.drawable.dsh_file_icon_typescript
        "vue" -> R.drawable.dsh_file_icon_vue
        "wasm" -> R.drawable.dsh_file_icon_wasm
        "xml" -> R.drawable.dsh_file_icon_xml
        "yaml" -> R.drawable.dsh_file_icon_yaml
        "zig" -> R.drawable.dsh_file_icon_zig
        // ----- DSH traditional file glyphs (10) -----
        CODE -> R.drawable.dsh_file_icon_code
        EXCEL -> R.drawable.dsh_file_icon_excel
        HTML -> R.drawable.dsh_file_icon_html
        IMAGE -> R.drawable.dsh_file_icon_image
        MARKDOWN -> R.drawable.dsh_file_icon_markdown
        PDF -> R.drawable.dsh_file_icon_pdf
        PPT -> R.drawable.dsh_file_icon_ppt
        VIDEO -> R.drawable.dsh_file_icon_video
        WORD -> R.drawable.dsh_file_icon_word
        // ----- PrismChat-added DSH-style glyphs -----
        AUDIO -> R.drawable.dsh_file_icon_audio
        ARCHIVE -> R.drawable.dsh_file_icon_archive
        // ----- fallback -----
        else -> R.drawable.dsh_file_icon_other
    }
}

/**
 * Renders a DeepSeek Harness file-format icon for a file [name] (a basename or a full path).
 *
 * The icon is a square, full-colour glyph with transparent corners, so it sits cleanly on
 * light and dark cards. Uses [painterResource] + [ContentScale.Fit]; no SVG dependency.
 *
 * @param name file name or path; classified by [DshFileIcons.classify]. Blank/unknown -> "other".
 * @param modifier layout modifier (default size = [size]); apply padding/clipping here if needed.
 * @param size square edge length of the icon (default 28.dp, matching DSH's 28px glyph).
 */
@Composable
fun DshFileTypeIcon(
    name: String,
    modifier: Modifier = Modifier,
    size: Dp = 28.dp,
) {
    val kind = DshFileIcons.classify(name)
    Image(
        painter = painterResource(DshFileIcons.resourceFor(kind)),
        contentDescription = null,
        contentScale = ContentScale.Fit,
        modifier = modifier.size(size),
    )
}

/** Convenience overload: render an already-resolved kind (e.g. from [DshFileIcons.classify]). */
@Composable
fun DshFileTypeIconByKind(
    kind: String,
    modifier: Modifier = Modifier,
    size: Dp = 28.dp,
) {
    Image(
        painter = painterResource(DshFileIcons.resourceFor(kind)),
        contentDescription = null,
        contentScale = ContentScale.Fit,
        modifier = modifier.size(size),
    )
}
