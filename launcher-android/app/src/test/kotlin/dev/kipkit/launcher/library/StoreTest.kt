package dev.kipkit.launcher.library

import dev.kipkit.launcher.coreregistry.CatalogEntry
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class StoreTest {
    private fun entry(
        name: String,
        description: String? = null,
    ) = CatalogEntry("C${name.hashCode()}", "dev.test.${name.lowercase().replace(' ', '.')}", name, "1.0.0", description)

    private fun item(
        name: String,
        description: String? = null,
        installed: Boolean = false,
    ) = StoreItem("https://apps.kipkit.dev", "Kipkit", entry(name, description), installed)

    private val items =
        listOf(
            item("Rain Alert", "Weather in your pocket"),
            item("Focus Timer", "Work in short rounds", installed = true),
            item("Habit Streaks", "Keep a streak going"),
            item("Pill Reminders", "Never miss a dose", installed = true),
        )

    @Test
    fun `search matches the name or the description and every word has to match`() {
        assertEquals(listOf("Rain Alert"), filterStore(items, "rain", StoreFilter.All, StoreSort.AToZ).map { it.entry.name })
        assertEquals(listOf("Pill Reminders"), filterStore(items, "dose", StoreFilter.All, StoreSort.AToZ).map { it.entry.name })
        assertEquals(listOf("Focus Timer"), filterStore(items, "  timer  short", StoreFilter.All, StoreSort.AToZ).map { it.entry.name })
        assertEquals(emptyList<String>(), filterStore(items, "rain dose", StoreFilter.All, StoreSort.AToZ).map { it.entry.name })
    }

    @Test
    fun `filters keep installed or not installed apps and sorting is by name in both directions`() {
        assertEquals(
            listOf("Focus Timer", "Pill Reminders"),
            filterStore(items, "", StoreFilter.Installed, StoreSort.AToZ).map { it.entry.name },
        )
        assertEquals(
            listOf("Rain Alert", "Habit Streaks"),
            filterStore(items, "", StoreFilter.NotInstalled, StoreSort.ZToA).map { it.entry.name },
        )
    }

    @Test
    fun `the new row appears only for long lists and holds apps the user does not have`() {
        assertEquals(emptyList<StoreItem>(), newForYou(items))
        val long = items + item("Shared Expenses") + item("Another One") + item("More") + item("Even More") + item("Last One")
        val row = newForYou(long)
        assertEquals(NEW_ROW_MAX_APPS, row.size)
        assertEquals(true, row.none { it.isInstalled })
    }

    @Test
    fun `an app listed by two registries shows once`() {
        val shelf = { base: String -> RegistryShelf(base, CatalogState.Loaded("R", listOf(entry("Rain Alert")))) }
        assertEquals(1, storeItems(listOf(shelf("https://a.example"), shelf("https://b.example")), emptySet()).size)
    }
}
