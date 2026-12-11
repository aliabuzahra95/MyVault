package com.myvault.app.data.quran

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QuranSearchQueryTest {
    @Test
    fun `references use validated chapter and verse numbers`() {
        listOf(
            "36:36", "36 36", "36/36", "36.36", "surah 36 verse 36",
            "36 ayah 36", "٣٦:٣٦", "۳۶/۳۶",
            "Yasin 36", "Surat Yaseen verse 36",
        ).forEach { assertEquals(it, 36 to 36, resolveQuranSearch(it).reference) }

        assertEquals(listOf(36), resolveQuranSearch("36").surahs.map { it.num })
        assertNull(resolveQuranSearch("36").text)
        assertEquals(listOf(114), resolveQuranSearch("surah 114").surahs.map { it.num })
        assertEquals(114 to 6, resolveQuranSearch("114:6").reference)
    }

    @Test
    fun `chapter and verse errors never fall through to translation or approximate matches`() {
        listOf("0", "115", "115:1", "36:0", "36:84", "36:-1", "36:", "Yasin 100", "999999999999:1")
            .forEach { spelling ->
                val result = resolveQuranSearch(spelling)
                assertNull(spelling, result.reference)
                assertNull(spelling, result.text)
                assertTrue(spelling, !result.message.isNullOrBlank())
            }
        assertNull(resolveQuranSearch("36 horses and 36 riders").reference)
    }

    @Test
    fun `aliases and systematic spelling variations find the intended surah`() {
        listOf(
            "Al Haqqah", "Al Haaqqah", "Al Haqah", "Al Haqa", "Haqqah", "Haaqqah",
            "Surat Al Haqqah", "Surah Al-Haqqah", "SÛRAH AL-ḤĀQQAH", "الحَاقَّةِ",
        ).forEach { assertEquals(it, listOf(69), resolveQuranSearch(it).surahs.map { surah -> surah.num }) }
        assertEquals(listOf(2), resolveQuranSearch("baqarah").surahs.map { it.num })
        assertEquals(listOf(55), resolveQuranSearch("Al Rahman").surahs.map { it.num })
        assertEquals(listOf(40), resolveQuranSearch("Ghafir").surahs.map { it.num })
        assertEquals(listOf(19), resolveQuranSearch("maryma").surahs.map { it.num })
        assertNull(resolveQuranSearch("maryma 1").reference)
        val ambiguous = resolveQuranSearch("rah")
        assertTrue(ambiguous.surahs.map { it.num }.containsAll(listOf(14, 55)))
        assertNull(ambiguous.reference)
        assertNull(resolveQuranSearch("rah 1").reference)
        assertTrue(resolveQuranSearch("unrelated words").surahs.isEmpty())
        quranCatalog.forEach { surah ->
            assertEquals(surah.name, surah.num, resolveQuranSearch(surah.name).surahs.first().num)
        }
    }

    @Test
    fun `Arabic forms preserve input and keep spelling alternatives apart`() {
        val original = "إِنَّ ٱلَّذِينَ ءَامَنُوا۟ ۞ وَعَمِلُوا۟"
        val forms = original.toNormalizedQuranCorpusForms()
        listOf("الذين", "ٱلَّذِينَ", "الـذين آمَنُوا", "ٱلَّذِينَ ءَامَنُوا").forEach { query ->
            assertTrue(query, forms.contains(normalizeQuranArabicText(query, expandDaggerAlif = false)))
        }
        assertEquals("الموت", normalizeQuranArabicText("ٱلْمَوْتِ", expandDaggerAlif = true))
        assertFalse("بِسۡمِ ٱللَّهِ ٱلرَّحۡمَٰنِ ٱلرَّحِيمِ".toNormalizedQuranCorpusForms().contains("الرحيم بسم"))
        assertEquals("إِنَّ ٱلَّذِينَ ءَامَنُوا۟ ۞ وَعَمِلُوا۟", original)
    }
}
