package com.galmerom.karmielnow

import com.galmerom.karmielnow.domain.Protocol
import com.galmerom.karmielnow.domain.protocolLinks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import kotlin.io.path.readText

/** Task 111 / version 1.1.1 part 3: protocols card, yard waste, info banners. */
class Kn111Part3Test {
    private fun mainRoot(): Path {
        val roots = listOf(Paths.get("src/main/java"), Paths.get("app/src/main/java"))
        return roots.first { Files.isDirectory(it) }
    }

    private fun mainSource(relative: String): String =
        mainRoot().resolve("com/galmerom/karmielnow/$relative").readText()

    private fun info(): String = mainSource("ui/InfoScreen.kt")

    private fun slice(source: String, from: String, to: String): String =
        source.substringAfter(from).substringBefore(to)

    private fun protocolRow(): String = slice(info(), "private fun ProtocolRow", "fun ServiceFeedCard")

    @Test
    fun r111_1_expansionPillAboveDocs() {
        val source = info()
        assertTrue(source.contains("fun ExpansionPill"))
        assertTrue(source.contains("\"⌄ הצג הרחבה\""))
        assertTrue(source.contains("\"⌃ הסתר הרחבה\""))
        val row = protocolRow()
        assertTrue(row.contains("if (lines.isNotEmpty())"))
        val pillAt = row.indexOf("ExpansionPill(expanded, onToggle)")
        val docsAt = row.indexOf("links.forEach")
        assertTrue(pillAt >= 0)
        assertTrue(docsAt > pillAt)
    }

    @Test
    fun r111_2_documentPillsOneRow() {
        val both = Protocol(fileUrl = "https://files/short.pdf", transcriptUrl = "https://files/full.pdf")
        assertEquals(
            listOf("פרוטוקול קצר" to "https://files/short.pdf", "תמלול מלא" to "https://files/full.pdf"),
            protocolLinks(both),
        )
        assertEquals(
            listOf("פרוטוקול קצר"),
            protocolLinks(Protocol(fileUrl = "https://files/only.pdf")).map { it.first },
        )
        assertTrue(protocolLinks(Protocol()).isEmpty())
        val row = protocolRow()
        assertTrue(row.contains("Row("))
        assertTrue(row.contains("Arrangement.spacedBy(8.dp)"))
        assertTrue(row.contains("icon = Icons.Outlined.Description"))
        assertTrue(row.contains("Modifier.weight(1f)"))
        assertFalse(row.contains("לפרוטוקול הקצר"))
        assertFalse(row.contains("לתמלול המלא"))
    }

    @Test
    fun r111_3_expandedTintedBox() {
        val row = protocolRow()
        assertTrue(row.contains("primaryContainer.copy(alpha = 0.35f)"))
        assertTrue(row.contains(".width(4.dp)"))
        assertTrue(row.contains(".fillMaxHeight()"))
        assertTrue(row.contains("background(MaterialTheme.colorScheme.primary)"))
        assertTrue(row.contains("RoundedCornerShape(12.dp)"))
        // Accent bar is composed before the text column, so it sits on the right in RTL.
        assertTrue(row.indexOf(".width(4.dp)") < row.indexOf("Column(Modifier.weight(1f).padding(10.dp))"))
    }

    @Test
    fun r111_4_protocolHideIconTopLeft() {
        val row = protocolRow()
        assertTrue(row.contains("trailing = {"))
        assertTrue(row.contains("Icons.Outlined.VisibilityOff"))
        assertTrue(row.contains("Icons.Outlined.Visibility"))
        assertTrue(row.contains("contentDescription = if (hiddenOnly) \"בטל הסתרה\" else \"הסתר\""))
        assertTrue(row.contains("onSurfaceVariant"))
        assertFalse(row.contains("CardFeedActions("))
    }

    @Test
    fun r111_5_neighborhoodClearsStreet() {
        val yard = slice(info(), "fun YardWastePage", "fun TeremPage")
        val pickAt = yard.indexOf("model.saveNeighborhood(item.name)")
        val clearAt = yard.indexOf("streetQuery = \"\"")
        assertTrue(pickAt >= 0)
        assertTrue(clearAt > pickAt)
    }

    @Test
    fun r111_6_yardWasteControls() {
        val yard = slice(info(), "fun YardWastePage", "fun TeremPage")
        assertTrue(yard.contains("OutlinedButton("))
        assertTrue(yard.contains("Icons.Outlined.KeyboardArrowDown"))
        assertTrue(yard.contains("RoundedCornerShape(50)"))
        assertTrue(yard.contains("Icons.Outlined.CalendarMonth"))
        assertTrue(yard.contains("הוספת תזכורת שבועית ליומן"))
        assertTrue(yard.contains("הנחיות פינוי גזם"))
        assertTrue(yard.contains("if (rulesOpen) \"⌃\" else \"⌄\""))
        assertFalse(yard.contains("הצגת כל ההנחיות"))
        assertFalse(yard.contains("yard.site"))
    }

    @Test
    fun r111_7_infoBanners() {
        val source = info()
        assertTrue(source.contains("fun InfoBanner"))
        assertTrue(source.contains("aspectRatio(16f / 9f)"))
        assertTrue(source.contains("ContentScale.Crop"))
        val screens = listOf(
            Triple("fun BloodInfoPage", "fun ProtocolsPage", "banner_blood_donation"),
            Triple("fun TeremPage", "fun PharmacyPage", "banner_terem"),
            Triple("fun PharmacyPage", "fun ShabbatServicePage", "banner_pharmacies"),
            Triple("fun VetPage", "private fun DialButton", "banner_vet"),
            Triple("fun ShabbatInfoPage", "fun LibraryInfoPage", "banner_shabbat"),
            Triple("fun LibraryInfoPage", "fun BloodInfoPage", "banner_library"),
            Triple("fun YardWastePage", "fun TeremPage", "banner_yard_waste"),
        )
        val resRoots = listOf(Paths.get("src/main/res"), Paths.get("app/src/main/res"))
        val resRoot = resRoots.first { Files.isDirectory(it) }
        for ((from, to, banner) in screens) {
            assertTrue(banner, slice(source, from, to).contains("R.drawable.$banner"))
            assertTrue(banner, Files.isRegularFile(resRoot.resolve("drawable-nodpi/$banner.jpg")))
        }
        // No banner on the protocols screen or the main info menu.
        assertFalse(slice(source, "fun ProtocolsPage", "private fun ProtocolRow").contains("InfoBanner"))
        assertFalse(slice(source, "fun InfoMenu", "fun ShabbatMenu").contains("InfoBanner"))
    }

    @Test
    fun r111_8_noCrossIcons() {
        val forbidden = listOf(
            "Icons.Outlined.LocalPharmacy",
            "Icons.Filled.LocalPharmacy",
            "MedicalServices",
            "LocalHospital",
        )
        Files.walk(mainRoot()).use { stream ->
            stream.filter { it.toString().endsWith(".kt") }.forEach { file ->
                val text = file.readText()
                for (name in forbidden) {
                    assertFalse("$file references $name", text.contains(name))
                }
            }
        }
        assertTrue(info().contains("R.drawable.ic_capsule"))
        val resRoots = listOf(Paths.get("src/main/res"), Paths.get("app/src/main/res"))
        val resRoot = resRoots.first { Files.isDirectory(it) }
        assertTrue(Files.isRegularFile(resRoot.resolve("drawable/ic_capsule.xml")))
    }

    @Test
    fun r111_9_version111() {
        val candidates = listOf(Paths.get("app/build.gradle.kts"), Paths.get("build.gradle.kts"))
        val gradle = candidates.first { Files.isRegularFile(it) }.readText()
        assertTrue(gradle.contains("versionName = \"1.1.1\""))
        assertTrue(gradle.contains("versionCode = 13"))
        assertTrue(gradle.contains("keystore.properties"))
        assertTrue(mainSource("ui/DrawerSheet.kt").contains("גרסה \${BuildConfig.VERSION_NAME}"))
    }
}
