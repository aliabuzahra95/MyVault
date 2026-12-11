package com.myvault.app.ui.quran

import android.appwidget.AppWidgetManager
import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.myvault.app.data.quran.QuranCanonicalSource
import com.myvault.app.data.quran.QuranTextRepository
import com.myvault.app.data.quran.quranCatalog
import com.myvault.app.data.quran.resolveQuranSearch
import com.myvault.app.data.quran.toQuranAyahSearchIndex
import com.myvault.app.widget.note.QuickNoteWidgetProvider
import com.myvault.app.widget.quran.QuranSearchWidgetProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class QuranSearchDeviceTest {
    @Test
    fun searchesBundledCanonicalCorpusAndRetainsOriginalArabic() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val repository = QuranTextRepository(context)
        val original = QuranCanonicalSource.json(context).toQuranAyahSearchIndex()
        assertEquals(114, original.keys.map { it.substringBefore(':') }.toSet().size)
        assertEquals(quranCatalog.sumOf { it.ayat }, original.size)

        val arabicResults = measure("first Arabic corpus query") {
            repository.searchVerses(resolveQuranSearch("الذين"))
        }
        assertTrue(arabicResults.isNotEmpty())
        assertTrue(arabicResults.all { it.arabicText == original[it.verseKey] })
        val plain = measure("warm Arabic phrase") {
            repository.searchVerses(resolveQuranSearch("الصراط المستقيم"))
        }
        val marked = repository.searchVerses(resolveQuranSearch("ٱلصِّرَٰطَ ٱلۡمُسۡتَقِيمَ"))
        assertEquals(plain.map { it.verseKey }, marked.map { it.verseKey })
        assertEquals("1:6", plain.first().verseKey)
        val reference = measure("warm numeric lookup") {
            repository.searchVerses(resolveQuranSearch("36/36")).single()
        }
        assertEquals("36:36", reference.verseKey)
        assertEquals(original["36:36"], reference.arabicText)
        assertTrue(repository.searchVerses(resolveQuranSearch("36:84")).isEmpty())
        assertTrue(repository.searchVerses(resolveQuranSearch("there is no deity"))
            .any { it.translation.contains("there is no deity", ignoreCase = true) })
    }

    @Test
    fun bothWidgetProvidersTargetOneCellAndContentWidgetsRemainRegistered() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val widgets = AppWidgetManager.getInstance(context).installedProviders
            .filter { it.provider.packageName == context.packageName }
            .associateBy { it.provider.className }
        listOf(QuickNoteWidgetProvider::class.java, QuranSearchWidgetProvider::class.java).forEach { type ->
            val info = widgets.getValue(type.name)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                assertEquals(1, info.targetCellWidth)
                assertEquals(1, info.targetCellHeight)
            }
            assertTrue(info.minWidth > 0)
        }
        assertTrue(widgets.keys.any { it.endsWith(".QuranWidgetProvider") })
        assertTrue(widgets.keys.any { it.endsWith(".NoteWidgetProvider") })
    }

    private inline fun <T> measure(label: String, block: () -> T): T {
        val start = SystemClock.elapsedRealtime()
        return block().also {
            Log.i("MyVaultSearchMetrics", "$label: ${SystemClock.elapsedRealtime() - start} ms")
        }
    }
}
