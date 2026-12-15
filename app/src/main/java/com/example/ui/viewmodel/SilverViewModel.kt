package com.example.ui.viewmodel

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import android.net.Uri
import com.example.data.backup.BackupFileInfo
import com.example.data.backup.GoogleDriveAccountState
import com.example.data.local.AppDatabase
import com.example.data.local.LocalImageStorage
import com.example.data.model.HoldSummary
import com.example.data.model.Product
import com.example.data.model.PureWeightCalculator
import com.example.data.model.Shop
import com.example.data.model.Transaction
import com.example.data.repository.SilverRepository
import com.example.ui.localization.AppLanguage
import com.example.ui.theme.AppThemeMode
import com.example.util.ImageUtils
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SilverViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = application.getSharedPreferences("silver_erp_prefs", Context.MODE_PRIVATE)
    private val _language = MutableStateFlow(
        AppLanguage.fromCode(prefs.getString("app_language", AppLanguage.ENGLISH.code))
    )
    val language: StateFlow<AppLanguage> = _language.asStateFlow()

    fun setLanguage(lang: AppLanguage) {
        _language.value = lang
        prefs.edit().putString("app_language", lang.code).apply()
    }

    fun toggleLanguage() {
        val next = if (_language.value == AppLanguage.TAMIL) AppLanguage.ENGLISH else AppLanguage.TAMIL
        setLanguage(next)
    }

    private val _themeMode = MutableStateFlow(
        AppThemeMode.fromCode(prefs.getString("theme_mode", AppThemeMode.SYSTEM.code))
    )
    val themeMode: StateFlow<AppThemeMode> = _themeMode.asStateFlow()

    fun setThemeMode(mode: AppThemeMode) {
        _themeMode.value = mode
        prefs.edit().putString("theme_mode", mode.code).apply()
    }

    fun toggleDarkMode(currentlyDark: Boolean) {
        setThemeMode(if (currentlyDark) AppThemeMode.LIGHT else AppThemeMode.DARK)
    }

    private val db = AppDatabase.getDatabase(application)
    private val repository = SilverRepository(application, db.shopDao(), db.productDao(), db.transactionDao())

    private var lastGeneratedId = 0L

    @Synchronized
    private fun nextUniqueId(): Long {
        val now = System.currentTimeMillis()
        lastGeneratedId = maxOf(now, lastGeneratedId + 1L)
        return lastGeneratedId
    }

    val shops: StateFlow<List<Shop>> = repository.allShops
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val products: StateFlow<List<Product>> = repository.allProducts
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val transactions: StateFlow<List<Transaction>> = repository.allTransactions
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val holdSummary: StateFlow<HoldSummary> = repository.holdSummary
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), HoldSummary())

    // Auto JSON Backup State & Actions
    private val _backupInfo = MutableStateFlow<BackupFileInfo?>(null)
    val backupInfo: StateFlow<BackupFileInfo?> = _backupInfo.asStateFlow()

    private val _backupMessage = MutableStateFlow<String?>(null)
    val backupMessage: StateFlow<String?> = _backupMessage.asStateFlow()

    fun clearBackupMessage() {
        _backupMessage.value = null
    }

    fun refreshBackupInfo() {
        viewModelScope.launch {
            _backupInfo.value = repository.getBackupFileInfo()
        }
    }

    fun exportBackupNow() {
        viewModelScope.launch {
            val result = repository.performManualBackup()
            _backupMessage.value = result.message
            refreshBackupInfo()
        }
    }

    fun restoreBackupNow() {
        viewModelScope.launch {
            val result = repository.performManualRestore()
            _backupMessage.value = if (result.success) {
                "Restored ${result.restoredShops} shops, ${result.restoredProducts} products, ${result.restoredTransactions} transactions, ${result.restoredImages} images"
            } else {
                result.message
            }
            refreshBackupInfo()
        }
    }

    init {
        viewModelScope.launch {
            repository.checkAndAutoRestoreBackup()
            refreshBackupInfo()
            refreshGoogleDriveState()
        }
    }

    // Google Drive State & Actions
    private val _googleDriveState = MutableStateFlow(repository.getGoogleDriveState())
    val googleDriveState: StateFlow<GoogleDriveAccountState> = _googleDriveState.asStateFlow()

    fun refreshGoogleDriveState() {
        _googleDriveState.value = repository.getGoogleDriveState()
    }

    fun connectGoogleDrive(email: String) {
        val success = repository.connectGoogleDrive(email)
        if (success) {
            _backupMessage.value = "Connected Google Drive account: $email"
            refreshGoogleDriveState()
            syncToGoogleDriveNow()
        }
    }

    fun disconnectGoogleDrive() {
        repository.disconnectGoogleDrive()
        _backupMessage.value = "Disconnected Google Drive account"
        refreshGoogleDriveState()
    }

    fun syncToGoogleDriveNow() {
        viewModelScope.launch {
            val result = repository.syncToGoogleDriveNow()
            _backupMessage.value = result.message
            refreshGoogleDriveState()
        }
    }

    fun restoreFromGoogleDriveNow() {
        viewModelScope.launch {
            val result = repository.restoreFromGoogleDriveNow()
            _backupMessage.value = if (result.success) {
                "Restored ${result.restoredShops} shops, ${result.restoredProducts} products, ${result.restoredTransactions} transactions, ${result.restoredImages} images from Google Drive"
            } else {
                result.message
            }
            refreshBackupInfo()
            refreshGoogleDriveState()
        }
    }

    fun exportToUri(uri: Uri) {
        viewModelScope.launch {
            val result = repository.exportToUri(uri)
            _backupMessage.value = result.message
            refreshBackupInfo()
        }
    }

    fun importFromUri(uri: Uri) {
        viewModelScope.launch {
            val result = repository.importFromUri(uri)
            _backupMessage.value = if (result.success) {
                "Restored ${result.restoredShops} shops, ${result.restoredProducts} products, ${result.restoredTransactions} transactions, ${result.restoredImages} images from selected file"
            } else {
                result.message
            }
            refreshBackupInfo()
        }
    }

    // Search and Filters for Transactions
    val searchQuery = MutableStateFlow("")
    val selectedShopFilterId = MutableStateFlow<Long?>(null)
    val selectedTypeFilter = MutableStateFlow<String?>(null)

    val filteredTransactions: StateFlow<List<Transaction>> = combine(
        transactions,
        searchQuery,
        selectedShopFilterId,
        selectedTypeFilter
    ) { txs, query, shopId, type ->
        txs.filter { tx ->
            val matchesQuery = query.isBlank() ||
                    tx.shopName.contains(query, ignoreCase = true) ||
                    tx.remarks.contains(query, ignoreCase = true) ||
                    tx.type.contains(query, ignoreCase = true)
            val matchesShop = shopId == null || tx.shopId == shopId
            val matchesType = type.isNullOrBlank() || tx.type.equals(type, ignoreCase = true)
            matchesQuery && matchesShop && matchesType
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private suspend fun saveLocalImages(rawImageUri: String): String {
        if (rawImageUri.isBlank()) return ""
        val uris = ImageUtils.parseImageUris(rawImageUri)
        val savedUris = uris.map { uriStr ->
            LocalImageStorage.saveImageLocally(getApplication(), uriStr)
        }
        return ImageUtils.joinImageUris(savedUris)
    }

    // Shop Operations
    fun addShop(shopName: String, ownerName: String, phone: String, address: String, gstNumber: String, notes: String) {
        viewModelScope.launch {
            val shop = Shop(
                id = nextUniqueId(),
                shopName = shopName.trim(),
                ownerName = ownerName.trim(),
                phone = phone.trim(),
                address = address.trim(),
                gstNumber = gstNumber.trim(),
                notes = notes.trim()
            )
            repository.insertShop(shop)
            refreshBackupInfo()
        }
    }

    fun updateShop(shop: Shop) {
        viewModelScope.launch {
            repository.updateShop(shop)
            val currentTxs = transactions.value
            currentTxs.filter { it.shopId == shop.id }.forEach { tx ->
                if (tx.shopName != shop.shopName) {
                    repository.updateTransaction(tx.copy(shopName = shop.shopName))
                }
            }
            refreshBackupInfo()
        }
    }

    fun deleteShop(shop: Shop) {
        viewModelScope.launch {
            repository.deleteShop(shop)
            refreshBackupInfo()
        }
    }

    // Product Operations
    fun addProduct(productName: String, category: String, defaultWeight: Double, imageUri: String = "") {
        viewModelScope.launch {
            val names = productName.split(",", "\n").map { it.trim() }.filter { it.isNotEmpty() }
            val savedImageUri = saveLocalImages(imageUri)
            for (name in names) {
                val product = Product(
                    id = nextUniqueId(),
                    productName = name,
                    category = category.trim(),
                    defaultWeight = defaultWeight,
                    imageUri = savedImageUri
                )
                repository.insertProduct(product)
            }
            refreshBackupInfo()
        }
    }

    fun updateProduct(product: Product) {
        viewModelScope.launch {
            val savedImageUri = if (product.imageUri.isNotBlank()) saveLocalImages(product.imageUri) else ""
            val updated = product.copy(imageUri = savedImageUri)
            repository.updateProduct(updated)
            refreshBackupInfo()
        }
    }

    fun deleteProduct(product: Product) {
        viewModelScope.launch {
            if (product.imageUri.isNotBlank()) {
                ImageUtils.parseImageUris(product.imageUri).forEach { uriStr ->
                    LocalImageStorage.deleteImage(getApplication(), uriStr)
                }
            }
            repository.deleteProduct(product)
            refreshBackupInfo()
        }
    }

    // Transaction Operations
    fun addTransaction(
        date: String,
        shopId: Long,
        shopName: String,
        type: String,
        weight: Double,
        touch: Double,
        touchAdjustment: Double,
        remarks: String,
        imageUri: String = ""
    ) {
        val pureWeight = PureWeightCalculator.calculate(weight, touch, touchAdjustment)
        viewModelScope.launch {
            val savedImageUri = saveLocalImages(imageUri)
            val tx = Transaction(
                id = nextUniqueId(),
                date = date,
                shopId = shopId,
                shopName = shopName,
                type = type,
                weight = weight,
                touch = touch,
                touchAdjustment = touchAdjustment,
                pureWeight = pureWeight,
                remarks = remarks.trim(),
                imageUri = savedImageUri
            )
            repository.insertTransaction(tx)
            refreshBackupInfo()
        }
    }

    fun updateTransaction(
        id: Long,
        date: String,
        shopId: Long,
        shopName: String,
        type: String,
        weight: Double,
        touch: Double,
        touchAdjustment: Double,
        remarks: String,
        imageUri: String = ""
    ) {
        val pureWeight = PureWeightCalculator.calculate(weight, touch, touchAdjustment)
        viewModelScope.launch {
            val savedImageUri = saveLocalImages(imageUri)
            val tx = Transaction(
                id = id,
                date = date,
                shopId = shopId,
                shopName = shopName,
                type = type,
                weight = weight,
                touch = touch,
                touchAdjustment = touchAdjustment,
                pureWeight = pureWeight,
                remarks = remarks.trim(),
                imageUri = savedImageUri
            )
            repository.updateTransaction(tx)
            refreshBackupInfo()
        }
    }

    fun deleteTransaction(transaction: Transaction) {
        viewModelScope.launch {
            if (transaction.imageUri.isNotBlank()) {
                ImageUtils.parseImageUris(transaction.imageUri).forEach { uriStr ->
                    LocalImageStorage.deleteImage(getApplication(), uriStr)
                }
            }
            repository.deleteTransaction(transaction)
            refreshBackupInfo()
        }
    }
}
