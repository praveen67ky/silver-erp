package com.example.ui.screens.transactions

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.Product
import com.example.data.model.Shop
import com.example.data.model.Transaction
import com.example.data.model.TransactionType
import com.example.ui.components.HeritageFab
import com.example.ui.components.TransactionCardItem
import com.example.ui.components.TransactionDialog
import com.example.ui.localization.LocalAppStrings
import com.example.ui.theme.adaptiveCardBorderColor
import com.example.ui.theme.adaptiveGoldColor

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionsScreen(
    shops: List<Shop>,
    products: List<Product> = emptyList(),
    transactions: List<Transaction>,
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
    var searchQuery by remember { mutableStateOf("") }
    var selectedTypeFilter by remember { mutableStateOf<String?>(null) }
    var selectedShopFilterId by remember { mutableStateOf<Long?>(null) }
    var showAddTransactionDialog by remember { mutableStateOf(false) }
    var editingTransaction by remember { mutableStateOf<Transaction?>(null) }

    val filteredTransactions = remember(transactions, searchQuery, selectedTypeFilter, selectedShopFilterId, strings) {
        transactions.filter { tx ->
            val displayType = strings.transactionTypeDisplay(tx.type)
            val matchesQuery = searchQuery.isBlank() ||
                    tx.shopName.contains(searchQuery, ignoreCase = true) ||
                    tx.remarks.contains(searchQuery, ignoreCase = true) ||
                    tx.type.contains(searchQuery, ignoreCase = true) ||
                    displayType.contains(searchQuery, ignoreCase = true)
            val matchesType = selectedTypeFilter == null || tx.type.equals(selectedTypeFilter, ignoreCase = true)
            val matchesShop = selectedShopFilterId == null || tx.shopId == selectedShopFilterId
            matchesQuery && matchesType && matchesShop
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
                placeholder = { Text(strings.searchTransactionsHint) },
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

            Spacer(modifier = Modifier.height(10.dp))

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                item {
                    FilterChip(
                        selected = selectedTypeFilter == null,
                        onClick = { selectedTypeFilter = null },
                        label = { Text(strings.allTypes) }
                    )
                }

                items(TransactionType.entries) { type ->
                    FilterChip(
                        selected = selectedTypeFilter == type.label,
                        onClick = {
                            selectedTypeFilter = if (selectedTypeFilter == type.label) null else type.label
                        },
                        label = { Text(strings.transactionTypeDisplay(type.label)) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = strings.transactionLedgerCount(filteredTransactions.size),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            if (filteredTransactions.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = strings.noTransactionRecords,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 86.dp)
                ) {
                    items(filteredTransactions) { tx ->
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
            onClick = { showAddTransactionDialog = true },
            contentDescription = strings.newTransaction,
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
