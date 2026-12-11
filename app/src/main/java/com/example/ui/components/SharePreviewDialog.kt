package com.example.ui.components

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.PromoVariantWithImages
import com.example.lib.ShareHelper

private val WhatsAppGreen = Color(0xFF25D366)
private val FacebookBlue = Color(0xFF1877F2)

@Composable
fun SharePreviewDialog(
    productName: String,
    initialText: String,
    photoBase64: String?,
    variants: List<PromoVariantWithImages> = emptyList(),
    onDismiss: () -> Unit,
    onNotify: (String) -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    // 0 = default product promo, 1..n = alternative promotions
    var selectedIndex by remember { mutableStateOf(0) }
    var text by remember(initialText) { mutableStateOf(initialText) }

    fun copyFor(index: Int): String {
        if (index == 0) return initialText
        val variant = variants.getOrNull(index - 1)?.variant ?: return initialText
        return variant.copy?.takeIf { it.isNotBlank() }?.trim() ?: initialText
    }

    fun imagesFor(index: Int): List<String> {
        if (index == 0) return listOfNotNull(photoBase64)
        return variants.getOrNull(index - 1)?.images?.map { it.photoBase64 }.orEmpty()
    }

    LaunchedEffect(selectedIndex) {
        text = copyFor(selectedIndex)
    }

    val currentImages = imagesFor(selectedIndex)
    val currentBitmaps = remember(currentImages) {
        currentImages.mapNotNull { b64 ->
            try {
                val decoded = Base64.decode(b64, Base64.DEFAULT)
                BitmapFactory.decodeByteArray(decoded, 0, decoded.size)
            } catch (e: Exception) {
                null
            }
        }
    }

    fun doShare(target: String) {
        val imageUris = ShareHelper.imageUrisFromBase64List(context, currentImages)
        val shareText = text.trim().ifBlank { initialText }
        val installed = when (target) {
            "whatsapp" -> ShareHelper.shareToWhatsApp(context, shareText, imageUris)
            else -> ShareHelper.shareToFacebook(context, shareText, imageUris)
        }
        if (installed) {
            onDismiss()
            return
        }
        val fallback = ShareHelper.shareViaChooser(context, shareText, imageUris)
        if (fallback) {
            onNotify("App no instalada. Se abrió el selector de compartir.")
            onDismiss()
        } else {
            onNotify("No se encontró ninguna app para compartir.")
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Default.Share,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = "Compartir producto",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = productName,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2
                )

                if (variants.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Elige la promoción:",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        VariantChip(
                            text = "Principal",
                            selected = selectedIndex == 0,
                            onClick = { selectedIndex = 0 }
                        )
                        variants.forEachIndexed { idx, item ->
                            VariantChip(
                                text = item.variant.label?.takeIf { it.isNotBlank() }
                                    ?: "Promo ${idx + 1}",
                                selected = selectedIndex == idx + 1,
                                onClick = { selectedIndex = idx + 1 }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("Texto a compartir (editable)") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline
                    ),
                    shape = RoundedCornerShape(12.dp)
                )

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (currentBitmaps.isEmpty()) {
                            Text(
                                text = "Sin foto",
                                fontSize = 11.sp,
                                color = Color.Gray
                            )
                        } else {
                            currentBitmaps.forEach { bmp ->
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color(0xFF262626)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = "Foto de la promoción",
                                        modifier = Modifier.size(44.dp),
                                        contentScale = ContentScale.Crop
                                    )
                                }
                            }
                        }
                    }

                    TextButton(onClick = {
                        clipboard.setText(AnnotatedString(text))
                        onNotify("Texto copiado al portapapeles.")
                    }) {
                        Icon(
                            imageVector = Icons.Default.ContentCopy,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Copiar texto", fontSize = 12.sp)
                    }
                }

                if (currentImages.size > 1) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Se compartirán ${currentImages.size} imágenes.",
                        fontSize = 10.sp,
                        color = Color.Gray
                    )
                }

                Text(
                    text = "Se abrirá con la sesión que tengas iniciada en la app de destino.",
                    fontSize = 10.sp,
                    color = Color.Gray
                )
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { doShare("whatsapp") },
                    colors = ButtonDefaults.buttonColors(containerColor = WhatsAppGreen),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(
                        horizontal = 14.dp,
                        vertical = 6.dp
                    )
                ) {
                    Text(
                        text = "WhatsApp",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
                Button(
                    onClick = { doShare("facebook") },
                    colors = ButtonDefaults.buttonColors(containerColor = FacebookBlue),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(
                        horizontal = 14.dp,
                        vertical = 6.dp
                    )
                ) {
                    Text(
                        text = "Facebook",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cerrar")
            }
        },
        shape = RoundedCornerShape(20.dp)
    )
}

@Composable
private fun VariantChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(
                if (selected) MaterialTheme.colorScheme.primary else Color.Transparent
            )
            .border(
                1.dp,
                MaterialTheme.colorScheme.outline,
                RoundedCornerShape(8.dp)
            )
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(
            text = text,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (selected) Color.Black else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}
