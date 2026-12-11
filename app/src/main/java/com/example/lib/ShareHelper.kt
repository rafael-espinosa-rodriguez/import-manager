package com.example.lib

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Base64
import androidx.core.content.FileProvider
import com.example.data.Purchase
import java.io.File
import java.io.FileOutputStream

object ShareHelper {

    private const val AUTHORITY_SUFFIX = ".fileprovider"

    private val WHATSAPP_PACKAGES = listOf("com.whatsapp", "com.whatsapp.w4b")
    private val FACEBOOK_PACKAGES = listOf("com.facebook.katana", "com.facebook.lite")

    fun buildShareText(purchase: Purchase, stockRemaining: Int? = null): String {
        purchase.marketingCopy?.takeIf { it.isNotBlank() }?.let { return it.trim() }

        val stock = stockRemaining ?: purchase.quantity
        return buildString {
            append(purchase.name.trim())
            purchase.description?.takeIf { it.isNotBlank() }?.let {
                append("\n").append(it.trim())
            }
            if (purchase.potentialSellingPriceUsd > 0) {
                append("\nPrecio: $${String.format("%.2f", purchase.potentialSellingPriceUsd)} USD")
            }
            if (stock > 0) {
                append("\nDisponibles: $stock unidades")
            }
            append("\n¡Escríbeme para tu pedido!")
        }
    }

    fun imageUriFromBase64(context: Context, base64: String?): Uri? {
        if (base64.isNullOrBlank()) return null
        return imageUrisFromBase64List(context, listOf(base64)).firstOrNull()
    }

    /**
     * Writes one cache file per image and returns their content URIs, ready to be
     * attached to an ACTION_SEND / ACTION_SEND_MULTIPLE intent.
     */
    fun imageUrisFromBase64List(context: Context, base64List: List<String>): List<Uri> {
        if (base64List.isEmpty()) return emptyList()
        val dir = File(context.cacheDir, "share").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }

        val uris = ArrayList<Uri>(base64List.size)
        for ((index, base64) in base64List.withIndex()) {
            if (base64.isBlank()) continue
            try {
                val bytes = Base64.decode(base64, Base64.DEFAULT)
                val file = File(dir, "share_image_$index.jpg")
                FileOutputStream(file).use { it.write(bytes) }
                uris.add(
                    FileProvider.getUriForFile(
                        context,
                        context.packageName + AUTHORITY_SUFFIX,
                        file
                    )
                )
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
        return uris
    }

    fun shareToWhatsApp(context: Context, text: String, imageUris: List<Uri>): Boolean =
        shareWithPackages(context, WHATSAPP_PACKAGES, text, imageUris)

    fun shareToFacebook(context: Context, text: String, imageUris: List<Uri>): Boolean =
        shareWithPackages(context, FACEBOOK_PACKAGES, text, imageUris)

    fun shareViaChooser(context: Context, text: String, imageUris: List<Uri>): Boolean {
        return try {
            val intent = buildSendIntent(text, imageUris)
            context.startActivity(Intent.createChooser(intent, "Compartir con..."))
            true
        } catch (e: ActivityNotFoundException) {
            false
        }
    }

    private fun shareWithPackages(
        context: Context,
        packages: List<String>,
        text: String,
        imageUris: List<Uri>
    ): Boolean {
        for (pkg in packages) {
            try {
                val intent = buildSendIntent(text, imageUris).setPackage(pkg)
                context.startActivity(intent)
                return true
            } catch (e: ActivityNotFoundException) {
                // App not installed, try next package
            }
        }
        return false
    }

    private fun buildSendIntent(text: String, imageUris: List<Uri>): Intent {
        return if (imageUris.size > 1) {
            Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = "image/*"
                putExtra(Intent.EXTRA_TEXT, text)
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(imageUris))
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } else {
            Intent(Intent.ACTION_SEND).apply {
                if (imageUris.isNotEmpty()) {
                    type = "image/*"
                    putExtra(Intent.EXTRA_STREAM, imageUris.first())
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                } else {
                    type = "text/plain"
                }
                putExtra(Intent.EXTRA_TEXT, text)
            }
        }
    }
}
