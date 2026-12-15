package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.model.Transaction
import com.example.data.model.TransactionType
import com.example.ui.localization.LocalAppStrings
import com.example.ui.theme.CrimsonDarkAccent
import com.example.ui.theme.EmeraldDarkAccent
import com.example.ui.theme.EmeraldLightAccent
import com.example.ui.theme.GoldChampagne
import com.example.ui.theme.GoldDarkPrimary
import com.example.ui.theme.GoldLightPrimary
import com.example.ui.theme.SaffronDarkGlow
import com.example.ui.theme.SaffronLightHighlight
import com.example.ui.theme.adaptiveCardBorderColor
import com.example.ui.theme.adaptiveCrimsonColor
import com.example.ui.theme.adaptiveGoldColor
import com.example.ui.theme.adaptiveReturnColor
import com.example.ui.theme.isAppDarkTheme
import com.example.util.ImageUtils

@Composable
fun TransactionCardItem(
    tx: Transaction,
    modifier: Modifier = Modifier,
    onEdit: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null
) {
    val strings = LocalAppStrings.current
    val isDark = isAppDarkTheme()
    var showConfirmDelete by remember { mutableStateOf(false) }
    var showImagePreview by remember { mutableStateOf(false) }

    val typeEnum = TransactionType.fromLabel(tx.type)
    val isDelivery = typeEnum.isDeliveryType
    val isReturn = typeEnum.isReturnType

    val badgeGradient = when {
        isDelivery -> if (isDark) listOf(SaffronDarkGlow, Color(0xFF8C4E0E)) else listOf(SaffronLightHighlight, Color(0xFFB56614))
        isReturn -> if (isDark) listOf(Color(0xFF1A7D4E), EmeraldDarkAccent) else listOf(Color(0xFF25935D), EmeraldLightAccent)
        else -> listOf(Color(0xFFDC3654), CrimsonDarkAccent)
    }
    val pureWeightColor = when {
        isDelivery -> adaptiveCrimsonColor()
        isReturn -> adaptiveReturnColor()
        else -> MaterialTheme.colorScheme.primary
    }
    val subtleTextColor = MaterialTheme.colorScheme.onSurfaceVariant
    val goldActionTint = adaptiveGoldColor()
    val cardShape = RoundedCornerShape(16.dp)
    val badgeShape = RoundedCornerShape(10.dp)

    Card(
        modifier = modifier
            .fillMaxWidth()
            .shadow(
                elevation = if (isDark) 5.dp else 4.dp,
                shape = cardShape,
                spotColor = (if (isDark) GoldDarkPrimary else GoldLightPrimary).copy(alpha = 0.28f)
            ),
        shape = cardShape,
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        border = heritageCardBorder()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(brush = heritageCardContainerBrush())
                .tactile3DInnerBevel(cornerRadius = 16.dp, isDark = isDark)
                .padding(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .shadow(elevation = 2.dp, shape = badgeShape)
                            .clip(badgeShape)
                            .background(brush = Brush.verticalGradient(colors = badgeGradient))
                            .border(
                                width = 0.8.dp,
                                color = GoldChampagne.copy(alpha = 0.7f),
                                shape = badgeShape
                            )
                            .tactile3DInnerBevel(cornerRadius = 10.dp, isDark = false, highlightAlpha = 0.45f, shadowAlpha = 0.20f)
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = strings.transactionTypeDisplay(tx.type),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = tx.date,
                        style = MaterialTheme.typography.labelSmall,
                        color = subtleTextColor
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "${tx.pureWeight} g Pure",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = pureWeightColor
                    )

                    if (onEdit != null || onDelete != null) {
                        Spacer(modifier = Modifier.width(4.dp))
                        if (onEdit != null) {
                            IconButton(
                                onClick = onEdit,
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Edit,
                                    contentDescription = "Edit Ledger Entry",
                                    tint = goldActionTint,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        if (onDelete != null) {
                            IconButton(
                                onClick = { showConfirmDelete = true },
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Delete,
                                    contentDescription = "Delete Ledger Entry",
                                    tint = goldActionTint.copy(alpha = 0.85f),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = tx.shopName,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${strings.grossLabel}: ${tx.weight} g | ${strings.touchLabel}: ${tx.touch}%" + if (tx.touchAdjustment != 0.0) " (+${tx.touchAdjustment}%)" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = subtleTextColor
                )
            }

            if (tx.remarks.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "${strings.notePrefix} ${tx.remarks}",
                    style = MaterialTheme.typography.bodySmall,
                    color = subtleTextColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            val imageList = remember(tx.imageUri) {
                ImageUtils.parseImageUris(tx.imageUri)
            }

            if (imageList.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                        .border(
                            width = 0.8.dp,
                            color = adaptiveCardBorderColor(),
                            shape = RoundedCornerShape(10.dp)
                        )
                        .clickable { showImagePreview = true }
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        imageList.take(3).forEach { imgUri ->
                            val imageModel: Any = remember(imgUri) {
                                ImageUtils.getImageModel(imgUri)
                            }
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(7.dp))
                                    .border(1.dp, goldActionTint.copy(alpha = 0.75f), RoundedCornerShape(7.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                            ) {
                                AsyncImage(
                                    model = ImageRequest.Builder(LocalContext.current)
                                        .data(imageModel)
                                        .crossfade(true)
                                        .build(),
                                    contentDescription = "Bill Proof",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (imageList.size > 1) strings.viewProofPhotos(imageList.size) else strings.viewProofImage,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.Default.ZoomIn,
                        contentDescription = null,
                        tint = goldActionTint,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }

    if (showConfirmDelete && onDelete != null) {
        AlertDialog(
            onDismissRequest = { showConfirmDelete = false },
            title = { Text(strings.deleteTxTitle) },
            text = { Text(strings.deleteTxConfirm(strings.transactionTypeDisplay(tx.type), tx.pureWeight, tx.shopName)) },
            confirmButton = {
                TextButton(onClick = {
                    onDelete()
                    showConfirmDelete = false
                }) {
                    Text(strings.delete, color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmDelete = false }) {
                    Text(strings.cancel)
                }
            }
        )
    }

    if (showImagePreview) {
        val imageList = ImageUtils.parseImageUris(tx.imageUri)
        if (imageList.isNotEmpty()) {
            ImagePreviewDialog(
                imageUris = imageList,
                title = strings.proofImagesTitle(tx.shopName, tx.date),
                onDismiss = { showImagePreview = false }
            )
        }
    }
}
