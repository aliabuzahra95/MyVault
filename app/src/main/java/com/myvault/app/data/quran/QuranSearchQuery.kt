package com.myvault.app.data.quran

import java.text.Normalizer
import java.util.Locale

data class QuranSearchQuery(
    val surahs: List<SurahInfo> = emptyList(),
    val reference: Pair<Int, Int>? = null,
    val text: String? = null,
    val message: String? = null,
)

private val chapterLabel = Regex("^(?:s[ouōūû]r(?:ah|at|a|et)|chapter)\\s+|^سورة\\s+", RegexOption.IGNORE_CASE)
private val verseLabel = "(?:verse|a(?:ya|yah|yat)|آية|اية)"
private val numberedChapter = Regex("^[+-]?[0-9]+$")
private val numericReference = Regex("^([+-]?[0-9]+)(?:\\s*[:/.]\\s*|\\s+$verseLabel\\s+|\\s+)([+-]?[0-9]+)$", RegexOption.IGNORE_CASE)
private val namedReference = Regex("^(.+?)(?:\\s*[:/.]\\s*|\\s+$verseLabel\\s+|\\s+)([+-]?[0-9]+)$", RegexOption.IGNORE_CASE)
private val incompleteReference = Regex("^[+-]?[0-9]+\\s*[:/.]\\s*$")
private val marks = Regex("\\p{M}+")
private val latinSeparators = Regex("[^a-z]+")
private val repeatedLetters = Regex("([a-z])\\1+")
private val articlePrefixes = setOf("al", "an", "ar", "as", "ash", "at", "ad", "adh", "az")
private val surahsByNumber = quranCatalog.associateBy { it.num }

// Established alternatives that cannot be derived just by dropping separators or shortening vowels.
private val surahAliases = mapOf(
    3 to listOf("Al Imran", "Ali Imran", "Aal Imran"),
    9 to listOf("Bara'ah", "Tawbah", "At-Taubah"),
    17 to listOf("Bani Isra'il", "Al-Isra"),
    23 to listOf("Al Mu'minun"),
    36 to listOf("Yasin", "Yaseen", "Ya-Sin"),
    40 to listOf("Al-Mu'min", "Ghafir"),
    41 to listOf("Ha Mim Sajdah", "Fussilat"),
    69 to listOf("Al-Haqqah", "Al-Haaqqah", "Al-Haqah", "Al-Haqa"),
    76 to listOf("Ad-Dahr", "Hal Ata"),
    111 to listOf("Al-Masad", "Al-Lahab", "Tabbat"),
)

private class SurahSearchNames(val surah: SurahInfo) {
    val canonical = latinName(surah.name).joined
    val arabic = normalizeQuranArabicText(surah.arabic, expandDaggerAlif = false)
    val aliases = surahAliases[surah.num].orEmpty().map { latinName(it).joined }.toSet()
    private val forms = (listOf(surah.name) + surahAliases[surah.num].orEmpty()).map(::latinName)
    val normalized = forms.flatMap { listOf(it.joined.searchSpelling(), it.stem.searchSpelling()) }.toSet()
    val stems = forms.map { it.stem }.toSet()
}

private data class LatinName(val joined: String, val stem: String)

private fun latinName(value: String): LatinName {
    val folded = marks.replace(Normalizer.normalize(value.lowercase(Locale.ROOT), Normalizer.Form.NFKD), "")
    val words = folded.split(latinSeparators).filter(String::isNotEmpty)
    val joined = words.joinToString("")
    val stem = if (words.size > 1 && words.first() in articlePrefixes) {
        words.drop(1).joinToString("")
    } else {
        joined
    }
    return LatinName(joined, stem)
}

private fun String.searchSpelling(): String = replace("ee", "i")
    .replace("oo", "u")
    .replace(repeatedLetters, "$1")
    .let { if (it.endsWith("ah")) it.dropLast(1) else it }

private val surahNames by lazy { quranCatalog.map(::SurahSearchNames) }

internal fun resolveQuranSearch(query: String): QuranSearchQuery {
    val value = query.trim()
        .map { char -> char.digitToIntOrNull()?.let { '0' + it } ?: char }
        .joinToString("")
        .replace(chapterLabel, "")
        .trim()
    if (value.isBlank()) return QuranSearchQuery()
    if (numberedChapter.matches(value)) {
        val surah = surahsByNumber[value.toIntOrNull()]
        return if (surah != null) QuranSearchQuery(surahs = listOf(surah)) else invalidChapter()
    }
    numericReference.matchEntire(value)?.destructured?.let { (chapter, verse) ->
        return validatedReference(surahsByNumber[chapter.toIntOrNull()], verse)
    }
    if (incompleteReference.matches(value)) {
        return QuranSearchQuery(message = "Enter a verse number after the surah number.")
    }
    namedReference.matchEntire(value)?.destructured?.let { (name, verse) ->
        val candidates = matchingSurahs(name, includeSuggestions = false)
        if (candidates.size == 1) return validatedReference(candidates.single(), verse)
        if (candidates.size > 1) {
            return QuranSearchQuery(surahs = candidates, message = "Use a surah number to specify the verse.")
        }
    }
    val surahs = matchingSurahs(value, includeSuggestions = true)
    return QuranSearchQuery(surahs = surahs, text = value.takeIf { it.length >= 2 })
}

private fun invalidChapter() = QuranSearchQuery(message = "Enter a surah number from 1 to 114.")

private fun validatedReference(surah: SurahInfo?, verse: String): QuranSearchQuery {
    if (surah == null) return invalidChapter()
    val number = verse.toIntOrNull()
    if (number == null || number !in 1..surah.ayat) {
        return QuranSearchQuery(message = "${surah.name} has verses 1–${surah.ayat}. Enter a verse in that range.")
    }
    return QuranSearchQuery(reference = surah.num to number)
}

internal fun parseQuranSearchReference(query: String): Pair<Int, Int>? = resolveQuranSearch(query).reference

private fun matchingSurahs(value: String, includeSuggestions: Boolean): List<SurahInfo> {
    if (value.any { Character.UnicodeScript.of(it.code) == Character.UnicodeScript.ARABIC }) {
        val query = normalizeQuranArabicText(value, expandDaggerAlif = false)
        if (query.isBlank()) return emptyList()
        val exact = surahNames.filter { it.arabic == query }
        return (if (exact.isNotEmpty() || !includeSuggestions || query.length < 3) exact
        else surahNames.filter { query in it.arabic }).map { it.surah }
    }
    val name = latinName(value)
    if (name.joined.isBlank()) return emptyList()
    val joined = name.joined.searchSpelling()
    val stem = name.stem.searchSpelling()
    val ranked = surahNames.mapNotNull { candidate ->
        val rank = when {
            name.joined == candidate.canonical -> 0
            name.joined in candidate.aliases -> 1
            joined in candidate.normalized || stem in candidate.normalized -> 2
            !includeSuggestions -> return@mapNotNull null
            name.stem.length >= 3 && candidate.stems.any { name.stem in it } -> 3
            stem.length >= 5 && candidate.normalized.any { it.length >= 4 && isOneEditApart(stem, it) } -> 4
            else -> return@mapNotNull null
        }
        rank to candidate.surah
    }
    val best = ranked.minOfOrNull { it.first } ?: return emptyList()
    // Keep all equally plausible results. A typed reference must use a confident, unique name.
    return ranked.filter { it.first == best }.map { it.second }
}

private fun isOneEditApart(first: String, second: String): Boolean {
    if (kotlin.math.abs(first.length - second.length) > 1) return false
    val shorter = if (first.length <= second.length) first else second
    val longer = if (first.length <= second.length) second else first
    val mismatch = shorter.indices.firstOrNull { shorter[it] != longer[it] } ?: return true
    if (shorter.length != longer.length) {
        return shorter.regionMatches(mismatch, longer, mismatch + 1, shorter.length - mismatch)
    }
    if (shorter.regionMatches(mismatch + 1, longer, mismatch + 1, shorter.length - mismatch - 1)) return true
    return mismatch + 1 < shorter.length && shorter[mismatch] == longer[mismatch + 1] &&
        shorter[mismatch + 1] == longer[mismatch] &&
        shorter.regionMatches(mismatch + 2, longer, mismatch + 2, shorter.length - mismatch - 2)
}
