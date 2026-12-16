package com.example.ui.screens.dashboard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.HoldSummary
import com.example.data.model.Product
import com.example.data.model.Shop
import com.example.data.model.Transaction
import com.example.data.model.TransactionType
import com.example.ui.components.HeritageCrimsonButton
import com.example.ui.components.HeritageFab
import com.example.ui.components.HeritageGoldPill
import com.example.ui.components.HeritageMandalaBackdrop
import com.example.ui.components.SummaryCardsSection
import com.example.ui.components.TransactionCardItem
import com.example.ui.components.TransactionDialog
import com.example.ui.components.heritageCardBorder
import com.example.ui.components.heritageCardContainerBrush
import com.example.ui.components.tactile3DInnerBevel
import com.example.ui.localization.LocalAppStrings
import com.example.ui.localization.LocalBusinessName
import com.example.ui.theme.GoldChampagne
import com.example.ui.theme.GoldDarkPrimary
import com.example.ui.theme.GoldLightPrimary
import com.example.ui.theme.HeritageCharcoal
import com.example.ui.theme.ObsidianHeaderNav
import com.example.ui.theme.adaptiveCardBorderColor
import com.example.ui.theme.adaptiveCrimsonColor
import com.example.ui.theme.adaptiveGoldColor
import com.example.ui.theme.adaptiveReturnColor
import com.example.ui.theme.isAppDarkTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    summary: HoldSummary,
    shops: List<Shop>,
    products: List<Product> = emptyList(),
    transactions: List<Transaction>,
    isRefreshing: Boolean = false,
    onRefresh: () -> Unit = {},
    onNavigateToTransactions: () -> Unit,
    onNavigateToShops: () -> Unit,
    onNavigateToShopDetail: (Long) -> Unit,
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
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val businessName = LocalBusinessName.current
    val isDark = isAppDarkTheme()
    var showAddTransactionDialog by remember { mutableStateOf(false) }
    var editingTransaction by remember { mutableStateOf<Transaction?>(null) }

    val recentTransactions = remember(transactions) {
        transactions.take(5)
    }

    // Calculate per-shop hold breakdown for summary carousel
    val shopHoldSummaries = remember(shops, transactions) {
        shops.map { shop ->
            val shopTxs = transactions.filter { it.shopId == shop.id }
            var del = 0.0
            var ret = 0.0
            shopTxs.forEach { tx ->
                val type = TransactionType.fromLabel(tx.type)
                if (type.isDeliveryType) del += tx.pureWeight
                else if (type.isReturnType) ret += tx.pureWeight
            }
            val hold = del - ret
            Triple(
                shop,
                Triple(
                    Math.round(del * 10.0) / 10.0,
                    Math.round(ret * 10.0) / 10.0,
                    Math.round(hold * 10.0) / 10.0
                ),
                shopTxs.size
            )
        }
    }

    val returnColor = adaptiveReturnColor()
    val crimsonAccent = adaptiveCrimsonColor()
    val subtleTextColor = MaterialTheme.colorScheme.onSurfaceVariant

    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        modifier = modifier.fillMaxSize()
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp),
            contentPadding = PaddingValues(top = 10.dp, bottom = 88.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Heritage Hero Banner Card (#1A1A1E light / #161310 dark with ornate gold trim)
            item {
                val heroShape = RoundedCornerShape(18.dp)
                val goldTrim = adaptiveGoldColor()
                val heroGradient = if (isDark) {
                    listOf(Color(0xFF211C16), ObsidianHeaderNav, Color(0xFF100E0B))
                } else {
                    listOf(Color(0xFF24242A), HeritageCharcoal, Color(0xFF121215))
                }
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .shadow(
                            elevation = 8.dp,
                            shape = heroShape,
                            spotColor = goldTrim.copy(alpha = 0.35f)
                        ),
                    shape = heroShape,
                    colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                    border = BorderStroke(
                        width = 1.6.dp,
                        brush = Brush.linearGradient(
                            colors = listOf(GoldChampagne, goldTrim, GoldChampagne)
                        )
                    )
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(brush = Brush.horizontalGradient(colors = heroGradient))
                            .tactile3DInnerBevel(cornerRadius = 18.dp, isDark = true, highlightAlpha = 0.25f)
                    ) {
                        HeritageMandalaBackdrop(
                            modifier = Modifier.matchParentSize(),
                            lineColor = goldTrim
                        )

                        // Ornate inner hairline gold frame
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .padding(4.dp)
                                .border(
                                    width = 0.7.dp,
                                    color = goldTrim.copy(alpha = 0.45f),
                                    shape = RoundedCornerShape(14.dp)
                                )
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 10.dp)
                            ) {
                                Text(
                                    text = businessName,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = GoldChampagne.copy(alpha = 0.9f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = strings.businessDashboard,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isDark) GoldDarkPrimary else Color(0xFFF4DC9C),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            HeritageCrimsonButton(
                                text = strings.newEntry,
                                icon = Icons.Default.Add,
                                onClick = { showAddTransactionDialog = true },
                                cornerRadius = 12.dp,
                                contentPadding = PaddingValues(horizontal = 13.dp, vertical = 10.dp)
                            )
                        }
                    }
                }
            }

            // Summary Cards Grid
            item {
                SummaryCardsSection(
                    summary = summary,
                    onShopClick = onNavigateToShops,
                    onDeliveryClick = onNavigateToTransactions,
                    onReturnClick = onNavigateToTransactions
                )
            }

            // Shop Hold Summaries Carousel
            item {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = strings.shopHoldSummaries,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (isDark) GoldChampagne else MaterialTheme.colorScheme.onBackground
                        )
                        TextButton(
                            onClick = onNavigateToShops,
                            colors = ButtonDefaults.textButtonColors(contentColor = crimsonAccent)
                        ) {
                            Text(
                                text = strings.viewAll,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    if (shopHoldSummaries.isEmpty()) {
                        Text(
                            text = strings.noShopsDashboard,
                            style = MaterialTheme.typography.bodySmall,
                            color = subtleTextColor
                        )
                    } else {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(shopHoldSummaries) { (shop, metrics, _) ->
                                val (del, ret, hold) = metrics
                                val shopCardShape = RoundedCornerShape(16.dp)
                                Card(
                                    modifier = Modifier
                                        .width(214.dp)
                                        .shadow(
                                            elevation = if (isDark) 5.dp else 4.dp,
                                            shape = shopCardShape,
                                            spotColor = (if (isDark) GoldDarkPrimary else GoldLightPrimary).copy(alpha = 0.28f)
                                        )
                                        .clip(shopCardShape)
                                        .clickable { onNavigateToShopDetail(shop.id) },
                                    shape = shopCardShape,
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
                                        Text(
                                            text = shop.shopName,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isDark) GoldDarkPrimary else MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = shop.ownerName,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = subtleTextColor,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )

                                        HorizontalDivider(
                                            modifier = Modifier.padding(vertical = 8.dp),
                                            color = adaptiveCardBorderColor().copy(alpha = 0.7f)
                                        )

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = strings.deliveryShort,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = subtleTextColor
                                            )
                                            Text(
                                                text = "$del g",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = if (isDark) GoldChampagne else MaterialTheme.colorScheme.onSurface
                                            )
                                        }

                                        Spacer(modifier = Modifier.height(2.dp))

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = strings.returnShort,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = subtleTextColor
                                            )
                                            Text(
                                                text = "$ret g",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = returnColor
                                            )
                                        }

                                        Spacer(modifier = Modifier.height(8.dp))

                                        HeritageGoldPill(
                                            text = "${strings.holdLabel}: $hold g",
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Recent Transactions Section
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = strings.recentTransactionsLedger,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (isDark) GoldChampagne else MaterialTheme.colorScheme.onBackground
                    )
                    TextButton(
                        onClick = onNavigateToTransactions,
                        colors = ButtonDefaults.textButtonColors(contentColor = crimsonAccent)
                    ) {
                        Text(
                            text = strings.fullLedger,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            if (recentTransactions.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                        border = heritageCardBorder()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(brush = heritageCardContainerBrush())
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = strings.noTransactionsYet,
                                style = MaterialTheme.typography.bodyMedium,
                                color = subtleTextColor
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            HeritageCrimsonButton(
                                text = strings.addFirstTransaction,
                                onClick = { showAddTransactionDialog = true }
                            )
                        }
                    }
                }
            } else {
                items(recentTransactions) { tx ->
                    TransactionCardItem(
                        tx = tx,
                        onEdit = { editingTransaction = tx },
                        onDelete = { onDeleteTransaction(tx) }
                    )
                }
            }
        }

        // Heritage Crimson-Gold Circular Floating Action Button
        HeritageFab(
            onClick = { showAddTransactionDialog = true },
            contentDescription = "Add Transaction",
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp)
        )
    }

    if (showAddTransactionDialog) {
        TransactionDialog(
            shops = shops,
            products = products,
            onDismiss = { showAddTransactionDialog = false },
            onSave = { date, shopId, shopName, type, weight, touch, touchAdj, remarks, imageUri ->
                onAddTransaction(date, shopId, shopName, type, weight, touch, touchAdj, remarks, imageUri)
            }
        )
    }

    if (editingTransaction != null) {
        TransactionDialog(
            shops = shops,
            products = products,
            existingTransaction = editingTransaction,
            onDismiss = { editingTransaction = null },
            onSave = { date, shopId, shopName, type, weight, touch, touchAdj, remarks, imageUri ->
                val txId = editingTransaction!!.id
                onUpdateTransaction(txId, date, shopId, shopName, type, weight, touch, touchAdj, remarks, imageUri)
                editingTransaction = null
            }
        )
    }
}
