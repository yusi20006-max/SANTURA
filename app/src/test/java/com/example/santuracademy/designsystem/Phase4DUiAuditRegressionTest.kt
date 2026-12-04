package com.example.santuracademy.designsystem

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Phase 4-D static UI audit regression suite.
 *
 * These checks read the production sources and resources directly, so they run on every platform
 * (including environments where Robolectric cannot execute) and gate the fixed requirements of
 * issue #5:
 *
 *  - Dastkhat is the single bundled font family; no alternate font path and no Nastaliq.
 *  - Persian RTL is enforced globally and no absolute left-to-right layout construct exists.
 *  - Numbers never depend on the device locale (Latin digits stay stable).
 *  - Every `.clickable` control enforces a 48dp minimum touch target.
 *
 * Failures print the exact file and line so the violation can be fixed rather than tolerated.
 */
class Phase4DUiAuditRegressionTest {

    private val moduleDir: File = generateSequence(File(System.getProperty("user.dir")!!).absoluteFile) { it.parentFile }
        .firstOrNull { dir -> File(dir, "src/main/java").isDirectory && File(dir, "build.gradle.kts").isFile }
        ?: error("Could not locate the app module from ${System.getProperty("user.dir")}")

    private val mainSourceRoot = File(moduleDir, "src/main/java")
    private val resRoot = File(moduleDir, "src/main/res")
    private val mainSources: List<File> = mainSourceRoot.walkTopDown()
        .filter { it.isFile && it.extension == "kt" }
        .toList()

    private fun relative(file: File): String = file.relativeTo(moduleDir).path

    private fun violations(header: String, entries: List<String>): String =
        buildString {
            appendLine(header)
            entries.forEach { appendLine("  - $it") }
        }

    private fun sourceLines(file: File): List<String> = file.readText(Charsets.UTF_8).lines()

    // ---------------------------------------------------------------- typography

    @Test
    fun `Dastkhat is the only font family referenced by production code`() {
        val wrongFamily = mutableListOf<String>()
        val fontCallSites = mutableListOf<String>()
        val fontResourceRefs = mutableListOf<String>()
        val forbiddenTokens = listOf(
            "FontFamily.Default", "FontFamily.SansSerif", "FontFamily.Serif",
            "FontFamily.Monospace", "FontFamily.Cursive",
            "createFromAsset", "nastaliq", "Nastaliq", "nastaleeq", "نستعلیق"
        )

        mainSources.forEach { file ->
            sourceLines(file).forEachIndexed { index, line ->
                val location = "${relative(file)}:${index + 1}"
                if (line.trimStart().startsWith("import")) return@forEachIndexed

                val familyAssignment = Regex("""fontFamily\s*=\s*(\w+)""").find(line)
                if (familyAssignment != null && familyAssignment.groupValues[1] != "SanturAppFontFamily") {
                    wrongFamily += "$location -> ${familyAssignment.groupValues[1]}"
                }
                if (Regex("""\bFont\(""").containsMatchIn(line)) fontCallSites += location
                Regex("""R\.font\.(\w+)""").findAll(line).forEach { match ->
                    if (!match.groupValues[1].startsWith("dastkhat_")) fontResourceRefs += "$location -> ${match.groupValues[1]}"
                }
                forbiddenTokens.forEach { token ->
                    if (line.contains(token)) wrongFamily += "$location -> forbidden token '$token'"
                }
            }
        }

        val outsideTheme = fontCallSites.filter { !it.contains("designsystem/SanturTheme.kt") }
        val messages = wrongFamily + outsideTheme.map { "Font(...) must stay inside SanturTheme.kt: $it" } +
            fontResourceRefs.map { "non-Dastkhat font resource: $it" }
        assertTrue(
            violations("Only the bundled Dastkhat family may be used:", messages),
            messages.isEmpty()
        )
    }

    @Test
    fun `every bundled font resource is a Dastkhat weight and no font is shipped through assets`() {
        val fontDir = File(resRoot, "font")
        val expected = setOf(
            "dastkhat_light.ttf", "dastkhat_regular.ttf", "dastkhat_medium.ttf",
            "dastkhat_semibold.ttf", "dastkhat_bold.ttf", "dastkhat_extrabold.ttf"
        )
        val actual = fontDir.listFiles()?.filter { it.isFile }?.map { it.name }?.toSet() ?: emptySet()
        assertTrue(
            "Expected exactly the Dastkhat weights in res/font, found: $actual",
            actual == expected
        )

        val assetFonts = File(moduleDir, "src/main/assets").walkTopDown()
            .filter { it.isFile && (it.extension == "ttf" || it.extension == "otf") }
            .map { relative(it) }
            .toList()
        assertTrue(
            violations("Fonts must only be bundled as res/font Dastkhat weights, not as assets:", assetFonts),
            assetFonts.isEmpty()
        )
    }

    @Test
    fun `every Material typography slot is bound to the shared Dastkhat family`() {
        val themeFile = mainSources.single { relative(it).endsWith("designsystem/SanturTheme.kt") }
        val text = themeFile.readText(Charsets.UTF_8)
        val textStyleCount = Regex("""\bTextStyle\(""").findAll(text).count()
        val familyCount = Regex("""fontFamily\s*=\s*SanturAppFontFamily""").findAll(text).count()
        assertTrue(
            "SanturTheme.kt defines $textStyleCount TextStyle blocks but only $familyCount bind SanturAppFontFamily",
            textStyleCount > 0 && textStyleCount == familyCount
        )
    }

    // ---------------------------------------------------------------- RTL & layout direction

    @Test
    fun `manifest enables RTL and the theme forces Persian layout direction`() {
        val manifest = File(moduleDir, "src/main/AndroidManifest.xml")
        assertTrue("AndroidManifest.xml is missing", manifest.isFile)
        val manifestText = manifest.readText(Charsets.UTF_8)
        assertTrue(
            "AndroidManifest.xml must declare android:supportsRtl=\"true\"",
            manifestText.contains("android:supportsRtl=\"true\"")
        )

        val themeText = mainSources.single { relative(it).endsWith("designsystem/SanturTheme.kt") }
            .readText(Charsets.UTF_8)
        assertTrue(
            "SanturTheme.kt must provide CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl)",
            themeText.contains("LocalLayoutDirection provides LayoutDirection.Rtl")
        )
    }

    @Test
    fun `no absolute left-to-right construct or bidi control character is used`() {
        val forbidden = listOf(
            "absolutePadding(", "AbsoluteAlignment", "Arrangement.Absolute",
            "TextAlign.Left", "TextAlign.Right", "TextDirection.Ltr", "TextDirection.Rtl",
            "LayoutDirection.Ltr",
            // Bidi control characters (LRM/RLM, LRE/RLE/PDF/LRO/RLO, LRI/RLI/FSI/PDI)
            "‏", "‎", "‪", "‫", "‬",
            "⁦", "⁧", "⁨", "⁩"
        )
        val hits = mutableListOf<String>()
        mainSources.forEach { file ->
            sourceLines(file).forEachIndexed { index, line ->
                if (line.trimStart().startsWith("import")) return@forEachIndexed
                forbidden.forEach { token ->
                    if (line.contains(token)) hits += "${relative(file)}:${index + 1} -> '$token'"
                }
            }
        }
        assertTrue(
            violations("Absolute/LTR or bidi-control constructs are not allowed in a forced-RTL UI:", hits),
            hits.isEmpty()
        )
    }

    @Test
    fun `numeric formatting never depends on the device locale`() {
        val hits = mutableListOf<String>()
        mainSources.forEach { file ->
            val text = file.readText(Charsets.UTF_8)
            var searchFrom = 0
            while (true) {
                val start = text.indexOf("String.format(", searchFrom)
                if (start < 0) break
                // Capture the argument list of this call, which may span a few lines.
                var depth = 0
                var end = start
                while (end < text.length && end < start + 400) {
                    val char = text[end]
                    if (char == '(') depth++
                    if (char == ')') {
                        depth--
                        if (depth == 0) break
                    }
                    end++
                }
                val arguments = text.substring(start, end + 1)
                if (!arguments.contains("Locale.")) {
                    val line = text.substring(0, start).count { it == '\n' } + 1
                    hits += "${relative(file)}:$line -> $arguments"
                }
                searchFrom = end + 1
            }
        }
        assertTrue(
            violations("String.format must pin an explicit Locale so digits never shift with the device locale:", hits),
            hits.isEmpty()
        )
    }

    // ---------------------------------------------------------------- touch targets

    @Test
    fun `every clickable control enforces a 48dp minimum touch target`() {
        // CI measured nodes guarded only by minimumInteractiveComponentSize() at 34dp/33dp:
        // that modifier coerces its own reported size upward but passes the original constraints
        // down, so the tagged/clickable node itself keeps the content size. Only constraint
        // propagation (widthIn/heightIn before testTag/clickable) guarantees the real target.
        val heightFloors = listOf(
            "heightIn(min = 48",
            "heightIn(minHeight = 48",
            "height(48.dp)",
            "size(48.dp)",
            "defaultMinSize"
        )
        val widthFloors = listOf(
            "widthIn(min = 48",
            "widthIn(minWidth = 48",
            "width(48.dp)",
            "size(48.dp)",
            "fillMaxWidth()",
            "weight(",
            "defaultMinSize"
        )
        val dimensionGuard = Regex("""\b(height|width|size)\((\d+(?:\.\d+)?)\.dp\)""")
        val violationsFound = mutableListOf<String>()

        mainSources.forEach { file ->
            val lines = sourceLines(file)
            lines.forEachIndexed { index, line ->
                if (!line.contains(".clickable")) return@forEachIndexed
                if (line.trimStart().startsWith("import")) return@forEachIndexed

                val chain = modifierChain(lines, index)
                val explicitDimensions = dimensionGuard.findAll(chain)
                    .filter { it.groupValues[2].toDouble() >= 48.0 }
                    .map { it.groupValues[1] }
                    .toList()
                val hasHeightFloor = heightFloors.any { chain.contains(it) } ||
                    explicitDimensions.any { it == "height" || it == "size" }
                val hasWidthFloor = widthFloors.any { chain.contains(it) } ||
                    explicitDimensions.any { it == "width" || it == "size" }
                if (!hasHeightFloor || !hasWidthFloor) {
                    val missing = listOfNotNull(
                        "height".takeUnless { hasHeightFloor },
                        "width".takeUnless { hasWidthFloor }
                    ).joinToString(" and ")
                    violationsFound += "${relative(file)}:${index + 1} (missing $missing floor)\n" +
                        chain.trimEnd().lines().joinToString("\n") { "      $it" }
                }
            }
        }

        assertTrue(
            violations(
                "Every .clickable must propagate >=48dp minimum constraints in BOTH dimensions " +
                    "(widthIn(min = 48.dp)/heightIn(min = 48.dp) before testTag/clickable, " +
                    "or height/width/size(48.dp), fillMaxWidth(), weight(), defaultMinSize):",
                violationsFound
            ),
            violationsFound.isEmpty()
        )
    }

    /**
     * Walks upwards from the `.clickable` line to the line that opens the modifier chain
     * (the nearest line containing `Modifier` / `modifier`), returning the chain text.
     */
    private fun modifierChain(lines: List<String>, clickableIndex: Int): String {
        val collected = ArrayDeque<String>()
        var index = clickableIndex
        var steps = 0
        while (index >= 0 && steps < 24) {
            val line = lines[index]
            collected.addFirst(line)
            steps++
            if (line.contains("Modifier")) break
            index--
        }
        return collected.joinToString("\n")
    }
}
