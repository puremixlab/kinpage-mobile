package com.puremixlab.kinpage.android

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.net.Uri
import android.util.Base64
import androidx.exifinterface.media.ExifInterface
import java.io.ByteArrayOutputStream
import java.io.IOException
import kotlin.math.roundToInt

private const val maxPhotoSide = 1800

internal fun importPhoto(resolver: ContentResolver, uri: Uri): String = try {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw KinpageError(Issue.Photo)
    val options = BitmapFactory.Options()
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > maxPhotoSide * 2) sample *= 2
    options.inSampleSize = sample
    val decoded = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
        ?: throw KinpageError(Issue.Photo)
    val orientation = try {
        resolver.openInputStream(uri)?.use {
            ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        }
    } catch (_: IOException) {
        null
    }
    val oriented = decoded.oriented(orientation)
    if (oriented !== decoded) decoded.recycle()
    try {
        compressPhoto(oriented)
    } finally {
        oriented.recycle()
    }
} catch (_: IOException) {
    throw KinpageError(Issue.Photo)
} catch (_: SecurityException) {
    throw KinpageError(Issue.Photo)
}

private fun Bitmap.oriented(orientation: Int?): Bitmap {
    val matrix = Matrix()
    when (orientation) {
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.setScale(-1f, 1f)
        ExifInterface.ORIENTATION_ROTATE_180 -> matrix.setRotate(180f)
        ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.setScale(1f, -1f)
        ExifInterface.ORIENTATION_TRANSPOSE -> { matrix.setRotate(90f); matrix.postScale(-1f, 1f) }
        ExifInterface.ORIENTATION_ROTATE_90 -> matrix.setRotate(90f)
        ExifInterface.ORIENTATION_TRANSVERSE -> { matrix.setRotate(-90f); matrix.postScale(-1f, 1f) }
        ExifInterface.ORIENTATION_ROTATE_270 -> matrix.setRotate(-90f)
    }
    return if (matrix.isIdentity) this else Bitmap.createBitmap(this, 0, 0, width, height, matrix, true)
}

private fun compressPhoto(source: Bitmap): String {
    val longSide = maxOf(source.width, source.height)
    var side = minOf(longSide, maxPhotoSide)
    val output = ByteArrayOutputStream()
    repeat(7) {
        val scale = side.toFloat() / longSide
        val width = (source.width * scale).roundToInt().coerceAtLeast(1)
        val height = (source.height * scale).roundToInt().coerceAtLeast(1)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        try {
            Canvas(bitmap).apply {
                drawColor(Color.WHITE)
                drawBitmap(source, null, Rect(0, 0, width, height), Paint(Paint.FILTER_BITMAP_FLAG))
            }
            for (quality in listOf(90, 80, 68, 54)) {
                output.reset()
                if (bitmap.compress(Bitmap.CompressFormat.JPEG, quality, output) && output.size() <= photoLimit) {
                    return Base64.encodeToString(output.toByteArray(), Base64.NO_WRAP)
                }
            }
        } finally {
            bitmap.recycle()
        }
        side = (side * 0.8).roundToInt().coerceAtLeast(1)
    }
    throw KinpageError(Issue.Photo)
}
