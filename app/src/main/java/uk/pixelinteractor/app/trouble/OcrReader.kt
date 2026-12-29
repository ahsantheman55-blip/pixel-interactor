package uk.pixelinteractor.app.trouble

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions

object OcrReader {
    data class Line(val text: String, val left: Int, val top: Int, val right: Int, val bottom: Int)

    fun read(bitmap: Bitmap, done: (String) -> Unit) {
        val image = InputImage.fromBitmap(bitmap, 0)
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        recognizer.process(image)
            .addOnSuccessListener { result ->
                val text = result.text.trim()
                done(if (text.isBlank()) "Text recognition found no words on the screenshot." else text)
            }
            .addOnFailureListener {
                done("Text recognition failed on this screenshot.")
            }
    }

    fun readPositions(bitmap: Bitmap, done: (String) -> Unit) {
        readLines(bitmap) { lines ->
            done(
                if (lines.isEmpty()) "Text recognition found no words on the screen."
                else lines.take(12).mapIndexed { index, line -> "${index + 1}. ${line.text}" }.joinToString(". ")
            )
        }
    }

    fun readLines(bitmap: Bitmap, done: (List<Line>) -> Unit) {
        val image = InputImage.fromBitmap(bitmap, 0)
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        recognizer.process(image)
            .addOnSuccessListener { result ->
                done(
                    result.textBlocks.flatMap { it.lines }.map { line ->
                        val box = line.boundingBox
                        Line(line.text, box?.left ?: 0, box?.top ?: 0, box?.right ?: 0, box?.bottom ?: 0)
                    }
                )
            }
            .addOnFailureListener { done(emptyList()) }
    }
}
