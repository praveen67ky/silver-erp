package com.example.ui.screens.products

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.model.Product
import com.example.ui.components.HeritageCrimsonButton
import com.example.ui.components.HeritageFab
import com.example.ui.components.ImagePreviewDialog
import com.example.ui.components.ProductDialog
import com.example.ui.components.heritageCardBorder
import com.example.ui.components.heritageCardContainerBrush
import com.example.ui.components.tactile3DInnerBevel
import com.example.ui.localization.LocalAppStrings
import com.example.ui.localization.LocalBusinessName
import com.example.ui.localization.TamilStrings
import com.example.ui.theme.GoldAntique
import com.example.ui.theme.GoldBright
import com.example.ui.theme.GoldChampagne
import com.example.ui.theme.SilverErpTheme
import com.example.ui.theme.adaptiveCardBorderColor
import com.example.ui.theme.adaptiveGoldColor
import com.example.ui.theme.isAppDarkTheme
import com.example.util.ImageUtils
import com.example.util.ReportPdfGenerator
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProductsScreen(
    products: List<Product>,
    onAddProduct: (productName: String, category: String, defaultWeight: Double, imageUri: String) -> Unit,
    onUpdateProduct: (Product) -> Unit,
    onDeleteProduct: (Product) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val businessName = LocalBusinessName.current
    val isDark = isAppDarkTheme()
    val coroutineScope = rememberCoroutineScope()
    var searchQuery by remember { mutableStateOf("") }
    var showAddProductDialog by remember { mutableStateOf(false) }
    var editingProduct by remember { mutableStateOf<Product?>(null) }
    var previewingProduct by remember { mutableStateOf<Product?>(null) }
    var isExporting by remember { mutableStateOf(false) }

    val filteredProducts = remember(products, searchQuery) {
        if (searchQuery.isBlank()) products
        else products.filter {
            it.productName.contains(searchQuery, ignoreCase = true) ||
                    it.category.contains(searchQuery, ignoreCase = true)
        }
    }

    fun exportProductsPdf() {
        if (isExporting || filteredProducts.isEmpty()) return
        isExporting = true
        coroutineScope.launch {
            try {
                val pdfUri = ReportPdfGenerator.generateProductsPdf(
                    context = context,
                    products = filteredProducts,
                    strings = strings,
                    businessName = businessName
                )
                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "application/pdf"
                    putExtra(Intent.EXTRA_STREAM, pdfUri)
                    putExtra(Intent.EXTRA_SUBJECT, "$businessName - ${strings.productsPdfTitle}")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(sendIntent, strings.productsPdfShareTitle))
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (t: Throwable) {
                Toast.makeText(
                    context,
                    strings.pdfFailedMessage(t.localizedMessage ?: t.javaClass.simpleName),
                    Toast.LENGTH_LONG
                ).show()
            } finally {
                isExporting = false
            }
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Category,
                        contentDescription = null,
                        tint = adaptiveGoldColor(),
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = strings.navProducts,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = if (isDark) GoldChampagne else MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "(${filteredProducts.size})",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                HeritageCrimsonButton(
                    text = if (isExporting) strings.generatingReport else strings.exportPdf,
                    icon = Icons.Default.PictureAsPdf,
                    onClick = { exportProductsPdf() },
                    enabled = !isExporting && filteredProducts.isNotEmpty(),
                    isLoading = isExporting,
                    cornerRadius = 10.dp,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text(strings.searchProductsHint) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = null,
                        tint = adaptiveGoldColor()
                    )
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = adaptiveGoldColor(),
                    unfocusedBorderColor = adaptiveCardBorderColor(),
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface
                ),
                singleLine = true
            )

            Spacer(modifier = Modifier.height(12.dp))

            if (filteredProducts.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (searchQuery.isBlank()) strings.noProductsAdded else "${strings.noProductsMatching} '$searchQuery'",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 86.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(filteredProducts, key = { it.id }) { product ->
                        ProductListCardItem(
                            product = product,
                            onImageClick = {
                                if (product.imageUri.isNotBlank()) {
                                    previewingProduct = product
                                } else {
                                    editingProduct = product
                                }
                            },
                            onEdit = { editingProduct = product },
                            onDelete = { onDeleteProduct(product) }
                        )
                    }
                }
            }
        }

        HeritageFab(
            onClick = { showAddProductDialog = true },
            contentDescription = "Add Product",
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp)
        )
    }

    if (showAddProductDialog) {
        ProductDialog(
            onDismiss = { showAddProductDialog = false },
            onSave = { name, category, defaultWeight, imageUri ->
                onAddProduct(name, category, defaultWeight, imageUri)
            }
        )
    }

    if (editingProduct != null) {
        ProductDialog(
            existingProduct = editingProduct,
            onDismiss = { editingProduct = null },
            onSave = { name, category, defaultWeight, imageUri ->
                val updated = editingProduct!!.copy(
                    productName = name,
                    category = category,
                    defaultWeight = defaultWeight,
                    imageUri = imageUri
                )
                onUpdateProduct(updated)
                editingProduct = null
            }
        )
    }

    if (previewingProduct != null) {
        val p = previewingProduct!!
        ImagePreviewDialog(
            imageUris = ImageUtils.parseImageUris(p.imageUri).ifEmpty { listOf(p.imageUri) },
            title = p.productName,
            onDismiss = { previewingProduct = null }
        )
    }
}

@Composable
fun ProductListCardItem(
    product: Product,
    onImageClick: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val strings = LocalAppStrings.current
    val isDark = isAppDarkTheme()
    val goldColor = adaptiveGoldColor()
    var showConfirmDelete by remember { mutableStateOf(false) }
    val cardShape = RoundedCornerShape(16.dp)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(
                elevation = if (isDark) 2.dp else 3.dp,
                shape = cardShape,
                spotColor = GoldAntique.copy(alpha = 0.25f)
            )
            .clip(cardShape)
            .clickable { onEdit() },
        shape = cardShape,
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        border = heritageCardBorder()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(brush = heritageCardContainerBrush())
                .tactile3DInnerBevel(cornerRadius = 16.dp, isDark = isDark)
                .padding(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(96.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .border(
                        width = 0.8.dp,
                        color = adaptiveCardBorderColor().copy(alpha = 0.7f),
                        shape = RoundedCornerShape(10.dp)
                    )
                    .background(
                        if (product.imageUri.isNotBlank()) Color.Black
                        else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                    )
                    .clickable(onClick = onImageClick),
                contentAlignment = Alignment.Center
            ) {
                if (product.imageUri.isNotBlank()) {
                    val imageModel: Any = remember(product.imageUri) {
                        ImageUtils.getImageModel(product.imageUri)
                    }
                    AsyncImage(
                        model = imageModel,
                        contentDescription = product.productName,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color.Black.copy(alpha = 0.6f))
                            .border(0.6.dp, GoldChampagne.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                            .padding(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ZoomIn,
                            contentDescription = "Zoom Image",
                            tint = GoldChampagne,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                } else {
                    Icon(
                        imageVector = Icons.Default.Category,
                        contentDescription = null,
                        tint = goldColor,
                        modifier = Modifier.size(40.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                ) {
                    Text(
                        text = product.productName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (isDark) GoldBright else MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = product.category,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                        Text(
                            text = "${strings.defaultWeightLabel}: ${product.defaultWeight} g",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onEdit,
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = strings.editSilverProduct,
                            tint = goldColor,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    IconButton(
                        onClick = { showConfirmDelete = true },
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = strings.deleteProductTitle,
                            tint = goldColor.copy(alpha = 0.85f),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }

    if (showConfirmDelete) {
        AlertDialog(
            onDismissRequest = { showConfirmDelete = false },
            title = { Text(strings.deleteProductTitle) },
            text = { Text(strings.deleteProductConfirm(product.productName)) },
            confirmButton = {
                TextButton(onClick = {
                    onDelete()
                    showConfirmDelete = false
                }) {
                    Text(strings.delete, color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmDelete = false }) {
                    Text(strings.cancel)
                }
            }
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun ProductsScreenPreview() {
    val sampleProducts = listOf(
        Product(id = 1, productName = "fancy design 1", category = "Anklets", defaultWeight = 0.0),
        Product(id = 2, productName = "fancy design 2", category = "Anklets", defaultWeight = 0.0),
        Product(id = 3, productName = "fancy design 3", category = "Anklets", defaultWeight = 0.0),
        Product(id = 4, productName = "fancy design 4", category = "Anklets", defaultWeight = 0.0)
    )
    SilverErpTheme {
        CompositionLocalProvider(LocalAppStrings provides TamilStrings) {
            ProductsScreen(
                products = sampleProducts,
                onAddProduct = { _, _, _, _ -> },
                onUpdateProduct = {},
                onDeleteProduct = {}
            )
        }
    }
}
