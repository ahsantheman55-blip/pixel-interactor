package uk.pixelinteractor.app.trouble

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions

object OcrReader {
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
        val image = InputImage.fromBitmap(bitmap, 0)
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        recognizer.process(image)
            .addOnSuccessListener { result ->
                val lines = result.textBlocks.flatMap { it.lines }.mapIndexed { index, line ->
                    val box = line.boundingBox
                    val place = if (box == null) "" else " at ${box.centerX()},${box.centerY()}"
                    "${index + 1}. ${line.text}$place"
                }
                done(if (lines.isEmpty()) "Text recognition found no words on the screen." else lines.take(12).joinToString(". "))
            }
            .addOnFailureListener {
                done("Text recognition failed on this screen.")
            }
    }
}
