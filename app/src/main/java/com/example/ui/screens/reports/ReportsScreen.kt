package com.example.ui.screens.reports

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Shop
import com.example.data.model.StatementCalculator
import com.example.data.model.StatementRow
import com.example.data.model.Transaction
import com.example.data.model.TransactionType
import com.example.ui.components.HeritageCrimsonButton
import com.example.ui.components.heritageCardBorder
import com.example.ui.components.heritageCardContainerBrush
import com.example.ui.localization.LocalAppStrings
import com.example.ui.localization.LocalBusinessName
import com.example.ui.theme.GoldChampagne
import com.example.ui.theme.adaptiveCardBorderColor
import com.example.ui.theme.adaptiveCrimsonColor
import com.example.ui.theme.adaptiveDeliveryColor
import com.example.ui.theme.adaptiveGoldColor
import com.example.ui.theme.adaptiveHoldColor
import com.example.ui.theme.adaptiveReturnColor
import com.example.ui.theme.isAppDarkTheme
import com.example.util.ReportPdfGenerator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportsScreen(
    shops: List<Shop>,
    transactions: List<Transaction>,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val businessName = LocalBusinessName.current
    val isDark = isAppDarkTheme()
    val coroutineScope = rememberCoroutineScope()
    var selectedShopId by remember { mutableStateOf<Long?>(null) }
    var expandedShopDropdown by remember { mutableStateOf(false) }
    var showShareSheet by remember { mutableStateOf(false) }
    var isExporting by remember { mutableStateOf(false) }

    val selectedShopName = remember(selectedShopId, shops, strings) {
        if (selectedShopId == null) strings.allShops
        else shops.find { it.id == selectedShopId }?.shopName ?: strings.allShops
    }

    val filteredTransactions = remember(transactions, selectedShopId) {
        if (selectedShopId == null) transactions
        else transactions.filter { it.shopId == selectedShopId }
    }

    val statementRows = remember(filteredTransactions) {
        StatementCalculator.buildStatementRows(filteredTransactions)
    }

    val (roundedDelivery, roundedReturn, roundedHold) = remember(filteredTransactions) {
        var deliverySum = 0.0
        var returnSum = 0.0
        filteredTransactions.forEach { tx ->
            val type = TransactionType.fromLabel(tx.type)
            if (type.isDeliveryType) deliverySum += tx.pureWeight
            else if (type.isReturnType) returnSum += tx.pureWeight
        }
        Triple(
            Math.round(deliverySum * 10.0) / 10.0,
            Math.round(returnSum * 10.0) / 10.0,
            Math.round((deliverySum - returnSum) * 10.0) / 10.0
        )
    }

    fun sharePdfReport(ctx: Context) {
        if (isExporting) return
        isExporting = true
        coroutineScope.launch {
            try {
                val pdfUri = ReportPdfGenerator.generateStatementPdf(
                    context = ctx,
                    shopName = selectedShopName,
                    rows = statementRows,
                    totalDelivery = roundedDelivery,
                    totalReturn = roundedReturn,
                    currentHold = roundedHold,
                    strings = strings,
                    isAllShops = selectedShopId == null,
                    businessName = businessName
                )
                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "application/pdf"
                    putExtra(Intent.EXTRA_STREAM, pdfUri)
                    putExtra(Intent.EXTRA_SUBJECT, "$businessName - $selectedShopName")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                ctx.startActivity(Intent.createChooser(sendIntent, strings.pdfShareTitle))
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                Toast.makeText(
                    ctx,
                    strings.pdfFailedMessage(t.localizedMessage ?: t.javaClass.simpleName),
                    Toast.LENGTH_LONG
                ).show()
            } finally {
                isExporting = false
            }
        }
    }

    fun shareImageReport(ctx: Context) {
        if (isExporting) return
        isExporting = true
        coroutineScope.launch {
            try {
                val imgUri = ReportPdfGenerator.generateStatementImage(
                    context = ctx,
                    shopName = selectedShopName,
                    rows = statementRows,
                    totalDelivery = roundedDelivery,
                    totalReturn = roundedReturn,
                    currentHold = roundedHold,
                    strings = strings,
                    isAllShops = selectedShopId == null,
                    businessName = businessName
                )
                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "image/png"
                    putExtra(Intent.EXTRA_STREAM, imgUri)
                    putExtra(Intent.EXTRA_SUBJECT, "$businessName - $selectedShopName")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                ctx.startActivity(Intent.createChooser(sendIntent, strings.imageShareTitle))
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                Toast.makeText(
                    ctx,
                    strings.pdfFailedMessage(t.localizedMessage ?: t.javaClass.simpleName),
                    Toast.LENGTH_LONG
                ).show()
            } finally {
                isExporting = false
            }
        }
    }

    fun shareTextReport(ctx: Context) {
        val text = StatementCalculator.formatReportText(
            shopName = selectedShopName,
            rows = statementRows,
            totalDelivery = roundedDelivery,
            totalReturn = roundedReturn,
            currentHold = roundedHold,
            strings = strings,
            businessName = businessName
        )
        val sendIntent = Intent().apply {
            action = Intent.ACTION_SEND
            putExtra(Intent.EXTRA_TEXT, text)
            type = "text/plain"
        }
        ctx.startActivity(Intent.createChooser(sendIntent, strings.textShareTitle))
    }

    val deliveryColor = adaptiveDeliveryColor()
    val returnColor = adaptiveReturnColor()
    val holdColor = adaptiveHoldColor()
    val goldColor = adaptiveGoldColor()
    val crimsonColor = adaptiveCrimsonColor()
    val subtleTextColor = MaterialTheme.colorScheme.onSurfaceVariant

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Assessment,
                    contentDescription = null,
                    tint = goldColor,
                    modifier = Modifier.size(26.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = strings.reportsTitle,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = if (isDark) GoldChampagne else MaterialTheme.colorScheme.onBackground
                )
            }

            HeritageCrimsonButton(
                text = if (isExporting) strings.generatingReport else strings.shareReport,
                icon = Icons.Default.Share,
                onClick = { showShareSheet = true },
                enabled = !isExporting,
                isLoading = isExporting,
                cornerRadius = 10.dp,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        ExposedDropdownMenuBox(
            expanded = expandedShopDropdown,
            onExpandedChange = { expandedShopDropdown = !expandedShopDropdown }
        ) {
            OutlinedTextField(
                value = selectedShopName,
                onValueChange = {},
                readOnly = true,
                label = { Text(strings.filterByShop) },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expandedShopDropdown) },
                modifier = Modifier
                    .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                    .fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = goldColor,
                    unfocusedBorderColor = adaptiveCardBorderColor(),
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface
                )
            )
            ExposedDropdownMenu(
                expanded = expandedShopDropdown,
                onDismissRequest = { expandedShopDropdown = false }
            ) {
                DropdownMenuItem(
                    text = { Text(strings.allShops, fontWeight = FontWeight.Bold) },
                    onClick = {
                        selectedShopId = null
                        expandedShopDropdown = false
                    }
                )
                shops.forEach { shop ->
                    DropdownMenuItem(
                        text = { Text(shop.shopName) },
                        onClick = {
                            selectedShopId = shop.id
                            expandedShopDropdown = false
                        }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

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
                    .padding(14.dp)
            ) {
                Text(
                    text = strings.statementSummary(selectedShopName),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (isDark) GoldChampagne else MaterialTheme.colorScheme.onSurface
                )

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(strings.totalDelivery, style = MaterialTheme.typography.labelSmall, color = subtleTextColor, textAlign = TextAlign.Center)
                        Text("$roundedDelivery g", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = deliveryColor, textAlign = TextAlign.Center)
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(strings.totalReturn, style = MaterialTheme.typography.labelSmall, color = subtleTextColor, textAlign = TextAlign.Center)
                        Text("$roundedReturn g", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = returnColor, textAlign = TextAlign.Center)
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(strings.currentHold, style = MaterialTheme.typography.labelSmall, color = subtleTextColor, textAlign = TextAlign.Center)
                        Text("$roundedHold g", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold, color = holdColor, textAlign = TextAlign.Center)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = strings.bankStyleStatementCount(statementRows.size),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold
        )

        Spacer(modifier = Modifier.height(8.dp))

        if (statementRows.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(strings.noReportData, color = subtleTextColor)
            }
        } else {
            Card(
                modifier = Modifier.fillMaxSize(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = heritageCardBorder(),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    StatementTableHeader()
                    HorizontalDivider(thickness = 1.dp, color = adaptiveCardBorderColor())

                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 12.dp)
                    ) {
                        itemsIndexed(statementRows) { index, row ->
                            StatementTableRow(
                                row = row,
                                showShopName = selectedShopId == null,
                                isAlternate = index % 2 == 1
                            )
                            HorizontalDivider(
                                thickness = 0.5.dp,
                                color = adaptiveCardBorderColor().copy(alpha = 0.45f)
                            )
                        }
                    }
                }
            }
        }
    }

    if (showShareSheet) {
        ModalBottomSheet(
            onDismissRequest = { showShareSheet = false },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = strings.shareOptionsTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(2.dp))

                ShareOptionItem(
                    icon = Icons.Default.Image,
                    title = strings.shareAsImage,
                    subtitle = strings.shareAsImageDesc,
                    iconTint = goldColor,
                    onClick = {
                        showShareSheet = false
                        shareImageReport(context)
                    }
                )

                ShareOptionItem(
                    icon = Icons.Default.PictureAsPdf,
                    title = strings.shareAsPdf,
                    subtitle = strings.shareAsPdfDesc,
                    iconTint = crimsonColor,
                    onClick = {
                        showShareSheet = false
                        sharePdfReport(context)
                    }
                )

                ShareOptionItem(
                    icon = Icons.Default.Description,
                    title = strings.shareAsText,
                    subtitle = strings.shareAsTextDesc,
                    iconTint = returnColor,
                    onClick = {
                        showShareSheet = false
                        shareTextReport(context)
                    }
                )
            }
        }
    }
}

@Composable
private fun ShareOptionItem(
    icon: ImageVector,
    title: String,
    subtitle: String,
    iconTint: Color,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .border(0.8.dp, adaptiveCardBorderColor(), RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(iconTint.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = iconTint,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun StatementTableHeader() {
    val strings = LocalAppStrings.current
    val headerColor = MaterialTheme.colorScheme.onSurface
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f))
            .padding(horizontal = 8.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = strings.colDate,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            fontSize = 9.5.sp,
            color = headerColor,
            maxLines = 1,
            modifier = Modifier.weight(1.28f)
        )
        Text(
            text = strings.colType,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            fontSize = 9.5.sp,
            color = headerColor,
            maxLines = 1,
            modifier = Modifier.weight(1.08f)
        )
        Text(
            text = strings.colWeight,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            fontSize = 9.5.sp,
            color = headerColor,
            textAlign = TextAlign.End,
            maxLines = 1,
            modifier = Modifier.weight(0.88f)
        )
        Text(
            text = strings.colTouch,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            fontSize = 9.5.sp,
            color = headerColor,
            textAlign = TextAlign.End,
            maxLines = 1,
            modifier = Modifier.weight(0.90f)
        )
        Text(
            text = strings.colPure,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            fontSize = 9.5.sp,
            color = headerColor,
            textAlign = TextAlign.End,
            maxLines = 1,
            modifier = Modifier.weight(0.92f)
        )
        Text(
            text = strings.colBalanceShort,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            fontSize = 8.5.sp,
            lineHeight = 10.5.sp,
            color = headerColor,
            textAlign = TextAlign.End,
            maxLines = 2,
            modifier = Modifier.weight(1.44f)
        )
    }
}

@Composable
private fun StatementTableRow(
    row: StatementRow,
    showShopName: Boolean,
    isAlternate: Boolean
) {
    val strings = LocalAppStrings.current
    val tx = row.transaction
    val typeEnum = TransactionType.fromLabel(tx.type)
    val typeColor = if (typeEnum.isDeliveryType) adaptiveCrimsonColor() else adaptiveReturnColor()
    val balanceColor = if (row.runningBalance < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
    val cellColor = MaterialTheme.colorScheme.onSurface

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                if (isAlternate) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
                else Color.Transparent
            )
            .padding(horizontal = 8.dp, vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = tx.date,
                style = MaterialTheme.typography.bodySmall,
                fontSize = 9.5.sp,
                color = cellColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1.28f)
            )
            Text(
                text = strings.transactionTypeDisplay(tx.type),
                style = MaterialTheme.typography.bodySmall,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = typeColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1.08f)
            )
            Text(
                text = "${tx.weight}",
                style = MaterialTheme.typography.bodySmall,
                fontSize = 9.5.sp,
                color = cellColor,
                textAlign = TextAlign.End,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(0.88f)
            )
            Text(
                text = StatementCalculator.formatTouch(tx.touch, tx.touchAdjustment),
                style = MaterialTheme.typography.bodySmall,
                fontSize = 9.sp,
                color = cellColor,
                textAlign = TextAlign.End,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(0.90f)
            )
            Text(
                text = "${tx.pureWeight}",
                style = MaterialTheme.typography.bodySmall,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Medium,
                color = cellColor,
                textAlign = TextAlign.End,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(0.92f)
            )
            Text(
                text = "${row.runningBalance}",
                style = MaterialTheme.typography.bodySmall,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Bold,
                color = balanceColor,
                textAlign = TextAlign.End,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1.44f)
            )
        }

        if (showShopName && tx.shopName.isNotBlank()) {
            Text(
                text = tx.shopName,
                style = MaterialTheme.typography.labelSmall,
                fontSize = 9.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp)
            )
        }
    }
}
