package com.example.businessos.util

import android.content.Context
import android.net.Uri
import com.example.businessos.data.local.entity.ItemEntity
import com.example.businessos.data.local.entity.ItemSizeEntity
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** One line read from a photographed list, matched (if possible) to an item and size in the shop's own stock. */
data class ScannedLine(val text: String, val item: ItemEntity?, val size: String)

/** Reads a photographed handwritten or printed list on the phone (no internet) and matches it to the stock. */
object ListScanner {

    /** The text lines found in the photo, top to bottom. */
    suspend fun readLines(context: Context, uri: Uri): List<String> = withContext(Dispatchers.Default) {
        val image = InputImage.fromFilePath(context, uri)
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        try {
            val result = Tasks.await(recognizer.process(image))
            result.textBlocks.flatMap { b -> b.lines.map { it.text.trim() } }.filter { it.isNotBlank() }
        } finally {
            recognizer.close()
        }
    }

    /** A new item's name from a scanned line: quantities and prices go, sizes such as 100ml or 5 litre stay. */
    fun nameFrom(line: String): String = line
        .replace(Regex("(?i)\\b(\\d+(?:\\.\\d+)?)\\s*(ml|litres?|ltr|l|kg|g|cm|mm|m|ft)\\b"), "$1$2")
        .split(Regex("\\s+"))
        .filterNot { it.matches(Regex("(?i)(ksh?s?\\.?|sh\\.?|@|=|x|-)?[\\d.,]*(/-|/=|=|\\.|\\)|x|pcs|pc)?")) }
        .joinToString(" ")
        .trim()

    private fun words(s: String): List<String> =
        s.lowercase().split(Regex("[^a-z0-9]+")).filter { it.isNotEmpty() }

    private fun letterWords(s: String): List<String> = words(s).filter { w -> w.any { it.isLetter() } }

    /** Same word, allowing one slipped letter on words of four letters or more (handwriting reads are rarely perfect). */
    private fun sameWord(a: String, b: String): Boolean {
        if (a == b) return true
        if (a.length < 4 || b.length < 4 || kotlin.math.abs(a.length - b.length) > 1) return false
        return editDistanceAtMostOne(a, b)
    }

    private fun editDistanceAtMostOne(a: String, b: String): Boolean {
        if (a.length == b.length) return a.indices.count { a[it] != b[it] } <= 1
        val (long, short) = if (a.length > b.length) a to b else b to a
        var i = 0; var j = 0; var skipped = 0
        while (i < long.length && j < short.length) {
            if (long[i] == short[j]) { i++; j++ } else { skipped++; i++; if (skipped > 1) return false }
        }
        return true
    }

    /** Matches each text line to the best stock item (by name words) and to one of that item's sizes. */
    fun match(lines: List<String>, items: List<ItemEntity>, sizesByItem: Map<String, List<ItemSizeEntity>>): List<ScannedLine> =
        lines.filter { l -> l.any { it.isLetter() } }.map { line ->
            val lineWords = letterWords(line)
            var best: ItemEntity? = null
            var bestScore = 0.0
            var bestWords = 0
            for (item in items) {
                val iw = letterWords(item.name)
                if (iw.isEmpty()) continue
                val hit = iw.count { w -> lineWords.any { sameWord(it, w) } }
                val score = hit.toDouble() / iw.size
                if (score >= 0.5 && (score > bestScore || (score == bestScore && iw.size > bestWords))) {
                    best = item; bestScore = score; bestWords = iw.size
                }
            }
            val size = best?.let { item ->
                val tokens = words(line).map { it.replace(" ", "") }.toSet() +
                    // "100 ml" written with a space
                    Regex("(\\d+)\\s*(ml|l|kg|g|m|ft)").findAll(line.lowercase()).map { it.groupValues[1] + it.groupValues[2] }.toSet()
                sizesByItem[item.id].orEmpty().firstOrNull { s -> s.label.lowercase().replace(" ", "") in tokens }?.label.orEmpty()
            }.orEmpty()
            ScannedLine(line, best, size)
        }
}
