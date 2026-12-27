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
}
