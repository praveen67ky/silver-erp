package com.example.ui.navigation

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Store
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.ui.localization.AppLanguage
import com.example.ui.localization.EnglishStrings
import com.example.ui.localization.LocalAppLanguage
import com.example.ui.localization.LocalAppStrings
import com.example.ui.localization.LocalBusinessName
import com.example.ui.localization.TamilStrings
import com.example.ui.screens.dashboard.DashboardScreen
import com.example.ui.screens.login.LoginScreen
import com.example.ui.screens.products.ProductsScreen
import com.example.ui.screens.reports.ReportsScreen
import com.example.ui.screens.settings.SettingsScreen
import com.example.ui.screens.shops.ShopDetailScreen
import com.example.ui.screens.shops.ShopsScreen
import com.example.ui.screens.transactions.TransactionsScreen
import com.example.ui.theme.GoldAntique
import com.example.ui.theme.IvoryBottomBar
import com.example.ui.theme.ObsidianBottomBar
import com.example.ui.theme.adaptiveCardBorderColor
import com.example.ui.theme.adaptiveGoldColor
import com.example.ui.viewmodel.AuthViewModel
import com.example.ui.viewmodel.SilverViewModel

data class BottomNavItem(
    val route: String,
    val title: String,
    val icon: ImageVector
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainAppStructure(
    silverViewModel: SilverViewModel,
    authViewModel: AuthViewModel,
    isDarkTheme: Boolean = false,
    modifier: Modifier = Modifier
) {
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    val isLoggedIn by authViewModel.isLoggedIn.collectAsState()
    val currentUser by authViewModel.currentUser.collectAsState()

    val shops by silverViewModel.shops.collectAsState()
    val products by silverViewModel.products.collectAsState()
    val transactions by silverViewModel.transactions.collectAsState()
    val holdSummary by silverViewModel.holdSummary.collectAsState()
    val currentLanguage by silverViewModel.language.collectAsState()
    val currentThemeMode by silverViewModel.themeMode.collectAsState()
    val currentFontScale by silverViewModel.fontScale.collectAsState()
    val currentUiScale by silverViewModel.uiScale.collectAsState()
    val currentBusinessName by silverViewModel.businessName.collectAsState()
    val backupInfo by silverViewModel.backupInfo.collectAsState()
    val backupMessage by silverViewModel.backupMessage.collectAsState()
    val googleDriveState by silverViewModel.googleDriveState.collectAsState()
    val isDriveBusy by silverViewModel.isDriveBusy.collectAsState()
    val driveMessage by silverViewModel.driveMessage.collectAsState()
    val pendingDriveResolution by silverViewModel.pendingDriveResolution.collectAsState()

    val strings = remember(currentLanguage) {
        if (currentLanguage == AppLanguage.TAMIL) TamilStrings else EnglishStrings
    }

    val bottomNavItems = remember(strings) {
        listOf(
            BottomNavItem(Screen.Dashboard.route, strings.navDashboard, Icons.Default.Dashboard),
            BottomNavItem(Screen.Shops.route, strings.navShops, Icons.Default.Store),
            BottomNavItem(Screen.Products.route, strings.navProducts, Icons.Default.Category),
            BottomNavItem(Screen.Transactions.route, strings.navLedger, Icons.AutoMirrored.Filled.ReceiptLong),
            BottomNavItem(Screen.Reports.route, strings.navReports, Icons.Default.Assessment),
            BottomNavItem(Screen.Settings.route, strings.navSettings, Icons.Default.Settings)
        )
    }

    val showBottomBar = isLoggedIn && currentRoute != Screen.Login.route
    val showTopBar = showBottomBar && currentRoute != Screen.Products.route
    val activeGoldColor = adaptiveGoldColor()
    val borderColor = adaptiveCardBorderColor()

    CompositionLocalProvider(
        LocalAppStrings provides strings,
        LocalAppLanguage provides currentLanguage,
        LocalBusinessName provides currentBusinessName
    ) {
    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            if (showTopBar) {
                Column {
                    TopAppBar(
                        title = {
                            Column {
                                Text(
                                    text = currentBusinessName,
                                    fontWeight = FontWeight.ExtraBold,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = if (isDarkTheme) activeGoldColor else MaterialTheme.colorScheme.onBackground
                                )
                                Text(
                                    text = strings.appSubtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = if (isDarkTheme) ObsidianBottomBar else MaterialTheme.colorScheme.background
                        )
                    )
                    HorizontalDivider(
                        thickness = 0.8.dp,
                        color = borderColor.copy(alpha = 0.65f)
                    )
                }
            }
        },
        bottomBar = {
            if (showBottomBar) {
                Column {
                    HorizontalDivider(
                        thickness = 1.dp,
                        color = borderColor.copy(alpha = 0.85f)
                    )
                    NavigationBar(
                        containerColor = if (isDarkTheme) ObsidianBottomBar else IvoryBottomBar,
                        tonalElevation = 0.dp,
                        windowInsets = WindowInsets.navigationBars
                    ) {
                        bottomNavItems.forEach { item ->
                            val selected = currentRoute == item.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(item.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = activeGoldColor,
                                    selectedTextColor = activeGoldColor,
                                    indicatorColor = GoldAntique.copy(alpha = if (isDarkTheme) 0.18f else 0.22f),
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                icon = { Icon(imageVector = item.icon, contentDescription = item.title) },
                                label = {
                                    Text(
                                        text = item.title,
                                        fontSize = 9.5.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        letterSpacing = (-0.2).sp,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            )
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = if (isLoggedIn) Screen.Dashboard.route else Screen.Login.route,
            modifier = Modifier.padding(innerPadding)
        ) {
            composable(Screen.Login.route) {
                LoginScreen(
                    onLoginSuccess = { email, pass ->
                        if (authViewModel.login(email, pass)) {
                            navController.navigate(Screen.Dashboard.route) {
                                popUpTo(Screen.Login.route) { inclusive = true }
                            }
                        }
                    }
                )
            }

            composable(Screen.Dashboard.route) {
                DashboardScreen(
                    summary = holdSummary,
                    shops = shops,
                    products = products,
                    transactions = transactions,
                    onNavigateToTransactions = { navController.navigate(Screen.Transactions.route) },
                    onNavigateToShops = { navController.navigate(Screen.Shops.route) },
                    onNavigateToShopDetail = { shopId ->
                        navController.navigate(Screen.ShopDetail.createRoute(shopId))
                    },
                    onAddTransaction = { date, shopId, shopName, type, weight, touch, touchAdj, remarks, imageUri ->
                        silverViewModel.addTransaction(date, shopId, shopName, type, weight, touch, touchAdj, remarks, imageUri)
                    },
                    onUpdateTransaction = { id, date, shopId, shopName, type, weight, touch, touchAdj, remarks, imageUri ->
                        silverViewModel.updateTransaction(id, date, shopId, shopName, type, weight, touch, touchAdj, remarks, imageUri)
                    },
                    onDeleteTransaction = { silverViewModel.deleteTransaction(it) }
                )
            }

            composable(Screen.Shops.route) {
                ShopsScreen(
                    shops = shops,
                    transactions = transactions,
                    onAddShop = { name, owner, phone, address, gst, notes ->
                        silverViewModel.addShop(name, owner, phone, address, gst, notes)
                    },
                    onUpdateShop = { silverViewModel.updateShop(it) },
                    onDeleteShop = { silverViewModel.deleteShop(it) },
                    onShopClick = { shopId ->
                        navController.navigate(Screen.ShopDetail.createRoute(shopId))
                    }
                )
            }

            composable(
                route = Screen.ShopDetail.route,
                arguments = listOf(navArgument("shopId") { type = NavType.LongType })
            ) { backStackEntry ->
                val shopId = backStackEntry.arguments?.getLong("shopId") ?: 0L
                ShopDetailScreen(
                    shopId = shopId,
                    shops = shops,
                    products = products,
                    transactions = transactions,
                    onUpdateShop = { silverViewModel.updateShop(it) },
                    onAddTransaction = { date, sId, sName, type, weight, touch, touchAdj, remarks, imageUri ->
                        silverViewModel.addTransaction(date, sId, sName, type, weight, touch, touchAdj, remarks, imageUri)
                    },
                    onUpdateTransaction = { id, date, sId, sName, type, weight, touch, touchAdj, remarks, imageUri ->
                        silverViewModel.updateTransaction(id, date, sId, sName, type, weight, touch, touchAdj, remarks, imageUri)
                    },
                    onDeleteTransaction = { silverViewModel.deleteTransaction(it) },
                    onBack = { navController.popBackStack() }
                )
            }

            composable(Screen.Products.route) {
                ProductsScreen(
                    products = products,
                    onAddProduct = { name, cat, defaultW, imageUri ->
                        silverViewModel.addProduct(name, cat, defaultW, imageUri)
                    },
                    onUpdateProduct = { silverViewModel.updateProduct(it) },
                    onDeleteProduct = { silverViewModel.deleteProduct(it) }
                )
            }

            composable(Screen.Transactions.route) {
                TransactionsScreen(
                    shops = shops,
                    products = products,
                    transactions = transactions,
                    onAddTransaction = { date, shopId, shopName, type, weight, touch, touchAdj, remarks, imageUri ->
                        silverViewModel.addTransaction(date, shopId, shopName, type, weight, touch, touchAdj, remarks, imageUri)
                    },
                    onUpdateTransaction = { id, date, shopId, shopName, type, weight, touch, touchAdj, remarks, imageUri ->
                        silverViewModel.updateTransaction(id, date, shopId, shopName, type, weight, touch, touchAdj, remarks, imageUri)
                    },
                    onDeleteTransaction = { silverViewModel.deleteTransaction(it) }
                )
            }

            composable(Screen.Reports.route) {
                ReportsScreen(
                    shops = shops,
                    transactions = transactions
                )
            }

            composable(Screen.Settings.route) {
                SettingsScreen(
                    currentUser = currentUser,
                    businessName = currentBusinessName,
                    onSaveBusinessName = { silverViewModel.updateBusinessName(it) },
                    currentLanguage = currentLanguage,
                    currentThemeMode = currentThemeMode,
                    isDarkTheme = isDarkTheme,
                    fontScale = currentFontScale,
                    uiScale = currentUiScale,
                    onFontScaleChange = { silverViewModel.setFontScale(it) },
                    onUiScaleChange = { silverViewModel.setUiScale(it) },
                    onResetDisplaySettings = { silverViewModel.resetDisplayScaleSettings() },
                    backupInfo = backupInfo,
                    backupMessage = backupMessage,
                    googleDriveState = googleDriveState,
                    isDriveBusy = isDriveBusy,
                    driveMessage = driveMessage,
                    pendingDriveResolution = pendingDriveResolution,
                    onExportBackup = { silverViewModel.exportBackupNow() },
                    onRestoreBackup = { silverViewModel.restoreBackupNow() },
                    onImportFromUri = { silverViewModel.importFromUri(it) },
                    onConnectGoogleDrive = { email, displayName, token ->
                        silverViewModel.connectGoogleDrive(email, displayName, token)
                    },
                    onDisconnectGoogleDrive = { silverViewModel.disconnectGoogleDrive() },
                    onSyncToGoogleDriveNow = { token -> silverViewModel.syncToGoogleDriveNow(token) },
                    onRestoreFromGoogleDriveNow = { token -> silverViewModel.restoreFromGoogleDriveNow(token) },
                    onDriveBusyChanged = { silverViewModel.setDriveBusy(it) },
                    onReportDriveMessage = { silverViewModel.reportDriveMessage(it) },
                    onClearDriveMessage = { silverViewModel.clearDriveMessage() },
                    onConsumePendingDriveResolution = { silverViewModel.consumePendingDriveResolution() },
                    onClearBackupMessage = { silverViewModel.clearBackupMessage() },
                    onToggleLanguage = { silverViewModel.toggleLanguage() },
                    onSelectLanguage = { silverViewModel.setLanguage(it) },
                    onToggleDarkMode = { silverViewModel.toggleDarkMode(isDarkTheme) },
                    onSelectThemeMode = { silverViewModel.setThemeMode(it) },
                    onLogout = {
                        authViewModel.logout()
                        navController.navigate(Screen.Login.route) {
                            popUpTo(0) { inclusive = true }
                        }
                    }
                )
            }
        }
    }
    }
}
