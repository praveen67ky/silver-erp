package com.example.ui.screens.shops

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Store
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.Product
import com.example.data.model.Shop
import com.example.data.model.Transaction
import com.example.data.model.TransactionType
import com.example.ui.components.HeritageFab
import com.example.ui.components.HeritageGoldPill
import com.example.ui.components.HeritageMandalaBackdrop
import com.example.ui.components.ShopDialog
import com.example.ui.components.TransactionCardItem
import com.example.ui.components.TransactionDialog
import com.example.ui.components.heritageCardBorder
import com.example.ui.components.heritageCardContainerBrush
import com.example.ui.components.tactile3DInnerBevel
import com.example.ui.localization.LocalAppStrings
import com.example.ui.theme.GoldAntique
import com.example.ui.theme.GoldBright
import com.example.ui.theme.GoldChampagne
import com.example.ui.theme.HeritageCharcoal
import com.example.ui.theme.HeritageCharcoalDeep
import com.example.ui.theme.adaptiveCardBorderColor
import com.example.ui.theme.adaptiveGoldColor
import com.example.ui.theme.adaptiveReturnColor
import com.example.ui.theme.isAppDarkTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShopsScreen(
    shops: List<Shop>,
    transactions: List<Transaction>,
    onAddShop: (shopName: String, ownerName: String, phone: String, address: String, gstNumber: String, notes: String) -> Unit,
    onUpdateShop: (Shop) -> Unit,
    onDeleteShop: (Shop) -> Unit,
    onShopClick: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    var searchQuery by remember { mutableStateOf("") }
    var showAddShopDialog by remember { mutableStateOf(false) }
    var editingShop by remember { mutableStateOf<Shop?>(null) }

    val filteredShops = remember(shops, searchQuery) {
        if (searchQuery.isBlank()) shops
        else shops.filter {
            it.shopName.contains(searchQuery, ignoreCase = true) ||
                    it.ownerName.contains(searchQuery, ignoreCase = true) ||
                    it.phone.contains(searchQuery, ignoreCase = true)
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text(strings.searchShopsHint) },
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

            Spacer(modifier = Modifier.height(14.dp))

            if (filteredShops.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (searchQuery.isBlank()) strings.noShopsAdded else "${strings.noShopsMatching} '$searchQuery'",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 86.dp)
                ) {
                    items(filteredShops) { shop ->
                        val shopTxs = transactions.filter { it.shopId == shop.id }
                        var del = 0.0
                        var ret = 0.0
                        shopTxs.forEach { tx ->
                            val type = TransactionType.fromLabel(tx.type)
                            if (type.isDeliveryType) del += tx.pureWeight
                            else if (type.isReturnType) ret += tx.pureWeight
                        }
                        val hold = Math.round((del - ret) * 10.0) / 10.0
                        val roundedDel = Math.round(del * 10.0) / 10.0
                        val roundedRet = Math.round(ret * 10.0) / 10.0

                        ShopCardItem(
                            shop = shop,
                            delivery = roundedDel,
                            returnWeight = roundedRet,
                            hold = hold,
                            onClick = { onShopClick(shop.id) },
                            onEdit = { editingShop = shop },
                            onDelete = { onDeleteShop(shop) }
                        )
                    }
                }
            }
        }

        HeritageFab(
            onClick = { showAddShopDialog = true },
            contentDescription = "Add Shop",
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp)
        )
    }

    if (showAddShopDialog) {
        ShopDialog(
            onDismiss = { showAddShopDialog = false },
            onSave = { name, owner, phone, address, gst, notes ->
                onAddShop(name, owner, phone, address, gst, notes)
            }
        )
    }

    if (editingShop != null) {
        ShopDialog(
            existingShop = editingShop,
            onDismiss = { editingShop = null },
            onSave = { name, owner, phone, address, gst, notes ->
                val updated = editingShop!!.copy(
                    shopName = name,
                    ownerName = owner,
                    phone = phone,
                    address = address,
                    gstNumber = gst,
                    notes = notes
                )
                onUpdateShop(updated)
                editingShop = null
            }
        )
    }
}

@Composable
fun ShopCardItem(
    shop: Shop,
    delivery: Double,
    returnWeight: Double,
    hold: Double,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val strings = LocalAppStrings.current
    val isDark = isAppDarkTheme()
    val returnColor = adaptiveReturnColor()
    val goldColor = adaptiveGoldColor()
    val subtleTextColor = MaterialTheme.colorScheme.onSurfaceVariant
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
            .clickable(onClick = onClick),
        shape = cardShape,
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        border = heritageCardBorder()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(brush = heritageCardContainerBrush())
                .tactile3DInnerBevel(cornerRadius = 16.dp, isDark = isDark)
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                brush = Brush.verticalGradient(
                                    colors = listOf(Color(0xFFB32838), Color(0xFF7B1522))
                                )
                            )
                            .border(
                                width = 0.8.dp,
                                color = GoldChampagne.copy(alpha = 0.7f),
                                shape = RoundedCornerShape(10.dp)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Store,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = shop.shopName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (isDark) GoldBright else MaterialTheme.colorScheme.onSurface
                    )
                }

                Row {
                    IconButton(onClick = onEdit, modifier = Modifier.size(34.dp)) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = strings.editShop,
                            tint = goldColor,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    IconButton(onClick = { showConfirmDelete = true }, modifier = Modifier.size(34.dp)) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = strings.deleteShopTitle,
                            tint = goldColor.copy(alpha = 0.85f),
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = "${strings.ownerPrefix} ${shop.ownerName}",
                style = MaterialTheme.typography.bodySmall,
                color = subtleTextColor
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Phone,
                    contentDescription = null,
                    tint = subtleTextColor,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = shop.phone,
                    style = MaterialTheme.typography.bodySmall,
                    color = subtleTextColor
                )
            }

            if (shop.address.isNotBlank()) {
                Text(
                    text = shop.address,
                    style = MaterialTheme.typography.labelSmall,
                    color = subtleTextColor
                )
            }

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 10.dp),
                color = adaptiveCardBorderColor().copy(alpha = 0.7f)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(strings.deliveryShort, style = MaterialTheme.typography.labelSmall, color = subtleTextColor)
                    Text(
                        text = "$delivery g",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (isDark) GoldChampagne else MaterialTheme.colorScheme.onSurface
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(strings.returnShort, style = MaterialTheme.typography.labelSmall, color = subtleTextColor)
                    Text(
                        text = "$returnWeight g",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = returnColor
                    )
                }

                HeritageGoldPill(
                    text = "$hold g"
                )
            }
        }
    }

    if (showConfirmDelete) {
        AlertDialog(
            onDismissRequest = { showConfirmDelete = false },
            title = { Text(strings.deleteShopTitle) },
            text = { Text(strings.deleteShopConfirm(shop.shopName)) },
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

@Composable
fun ShopDetailScreen(
    shopId: Long,
    shops: List<Shop>,
    products: List<Product> = emptyList(),
    transactions: List<Transaction>,
    onUpdateShop: (Shop) -> Unit,
    onAddTransaction: (
        date: String,
        shopId: Long,
        shopName: String,
        type: String,
        weight: Double,
        touch: Double,
        touchAdjustment: Double,
        remarks: String,
        imageUri: String
    ) -> Unit,
    onUpdateTransaction: (
        id: Long,
        date: String,
        shopId: Long,
        shopName: String,
        type: String,
        weight: Double,
        touch: Double,
        touchAdjustment: Double,
        remarks: String,
        imageUri: String
    ) -> Unit,
    onDeleteTransaction: (Transaction) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val isDark = isAppDarkTheme()
    val shop = remember(shops, shopId) { shops.find { it.id == shopId } }
    val shopTxs = remember(transactions, shopId) { transactions.filter { it.shopId == shopId } }

    var showEditShopDialog by remember { mutableStateOf(false) }
    var showAddTxDialog by remember { mutableStateOf(false) }
    var editingTransaction by remember { mutableStateOf<Transaction?>(null) }

    var del = 0.0
    var ret = 0.0
    shopTxs.forEach { tx ->
        val type = TransactionType.fromLabel(tx.type)
        if (type.isDeliveryType) del += tx.pureWeight
        else if (type.isReturnType) ret += tx.pureWeight
    }
    val hold = Math.round((del - ret) * 10.0) / 10.0
    val roundedDel = Math.round(del * 10.0) / 10.0
    val roundedRet = Math.round(ret * 10.0) / 10.0

    if (shop == null) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(strings.shopNotFound)
        }
        return
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) {
                        Icon(imageVector = Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = shop.shopName,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = if (isDark) GoldChampagne else MaterialTheme.colorScheme.onBackground
                    )
                }

                IconButton(onClick = { showEditShopDialog = true }) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = strings.editShop,
                        tint = adaptiveGoldColor()
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Shop Detail Summary Hero Card
            val detailShape = RoundedCornerShape(20.dp)
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = detailShape,
                colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                border = BorderStroke(
                    width = 1.5.dp,
                    brush = Brush.linearGradient(listOf(GoldChampagne, GoldAntique, GoldChampagne))
                )
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            brush = Brush.horizontalGradient(
                                colors = listOf(HeritageCharcoal, HeritageCharcoalDeep, Color(0xFF1F1A14))
                            )
                        )
                ) {
                    HeritageMandalaBackdrop(
                        modifier = Modifier.matchParentSize(),
                        lineColor = GoldChampagne
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp)
                    ) {
                        Text(
                            text = "${strings.ownerPrefix} ${shop.ownerName}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = GoldChampagne
                        )
                        Text(
                            text = "${strings.phoneLabel}: ${shop.phone}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color(0xFFE5DCCB)
                        )
                        if (shop.address.isNotBlank()) {
                            Text(
                                text = "${strings.addressLabel}: ${shop.address}",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFC4B69C)
                            )
                        }
                        if (shop.gstNumber.isNotBlank()) {
                            Text(
                                text = "${strings.gstLabel}: ${shop.gstNumber}",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFC4B69C)
                            )
                        }

                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 12.dp),
                            color = GoldAntique.copy(alpha = 0.4f)
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceAround
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(strings.totalDelivery, style = MaterialTheme.typography.labelMedium, color = Color(0xFFC4B69C))
                                Text("$roundedDel g", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = GoldChampagne)
                            }

                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(strings.totalReturn, style = MaterialTheme.typography.labelMedium, color = Color(0xFFC4B69C))
                                Text("$roundedRet g", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color(0xFF34D399))
                            }

                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(strings.currentHold, style = MaterialTheme.typography.labelMedium, color = Color(0xFFC4B69C))
                                Text("$hold g", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold, color = Color(0xFFF4B956))
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = strings.shopTransactionLedger,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )

            Spacer(modifier = Modifier.height(8.dp))

            if (shopTxs.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(strings.noTransactionsForShop, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 86.dp)
                ) {
                    items(shopTxs) { tx ->
                        TransactionCardItem(
                            tx = tx,
                            onEdit = { editingTransaction = tx },
                            onDelete = { onDeleteTransaction(tx) }
                        )
                    }
                }
            }
        }

        HeritageFab(
            onClick = { showAddTxDialog = true },
            contentDescription = "Add Transaction",
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp)
        )
    }

    if (showEditShopDialog) {
        ShopDialog(
            existingShop = shop,
            onDismiss = { showEditShopDialog = false },
            onSave = { name, owner, phone, address, gst, notes ->
                val updated = shop.copy(
                    shopName = name,
                    ownerName = owner,
                    phone = phone,
                    address = address,
                    gstNumber = gst,
                    notes = notes
                )
                onUpdateShop(updated)
                showEditShopDialog = false
            }
        )
    }

    if (showAddTxDialog) {
        TransactionDialog(
            shops = shops,
            products = products,
            onDismiss = { showAddTxDialog = false },
            onSave = { date, sId, sName, type, weight, touch, touchAdj, remarks, imageUri ->
                onAddTransaction(date, sId, sName, type, weight, touch, touchAdj, remarks, imageUri)
            }
        )
    }

    if (editingTransaction != null) {
        TransactionDialog(
            shops = shops,
            products = products,
            existingTransaction = editingTransaction,
            onDismiss = { editingTransaction = null },
            onSave = { date, sId, sName, type, weight, touch, touchAdj, remarks, imageUri ->
                val txId = editingTransaction!!.id
                onUpdateTransaction(txId, date, sId, sName, type, weight, touch, touchAdj, remarks, imageUri)
                editingTransaction = null
            }
        )
    }
}
