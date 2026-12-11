package com.example.ui

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppDatabase
import com.example.data.Purchase
import com.example.data.Sale
import com.example.data.Customer
import com.example.data.PromoVariant
import com.example.data.PromoImage
import com.example.data.PromoDraft
import com.example.lib.BackupHelper
import com.example.lib.SecurityPreferences
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val securityPrefs = SecurityPreferences(application)
    private val db = AppDatabase.getDatabase(application)
    private val purchaseDao = db.purchaseDao()
    private val saleDao = db.saleDao()
    private val customerDao = db.customerDao()
    private val promoVariantDao = db.promoVariantDao()
    private val promoImageDao = db.promoImageDao()

    private val exchangePrefs = application.getSharedPreferences("exchange_rates", Context.MODE_PRIVATE)

    private val _rateUsdCupCash = MutableStateFlow(exchangePrefs.getFloat("rate_usd_cup_cash", 350f))
    val rateUsdCupCash: StateFlow<Float> = _rateUsdCupCash.asStateFlow()

    private val _rateUsdCupTransf = MutableStateFlow(exchangePrefs.getFloat("rate_usd_cup_transf", 355f))
    val rateUsdCupTransf: StateFlow<Float> = _rateUsdCupTransf.asStateFlow()

    private val _rateEurCupCash = MutableStateFlow(exchangePrefs.getFloat("rate_eur_cup_cash", 360f))
    val rateEurCupCash: StateFlow<Float> = _rateEurCupCash.asStateFlow()

    private val _rateEurCupTransf = MutableStateFlow(exchangePrefs.getFloat("rate_eur_cup_transf", 365f))
    val rateEurCupTransf: StateFlow<Float> = _rateEurCupTransf.asStateFlow()

    private val _pinExists = MutableStateFlow(securityPrefs.hasPin())
    val pinExists: StateFlow<Boolean> = _pinExists.asStateFlow()

    private val _isLocked = MutableStateFlow(securityPrefs.isLocked())
    val isLocked: StateFlow<Boolean> = _isLocked.asStateFlow()

    private val _lockoutRemainingSecs = MutableStateFlow(securityPrefs.getLockTimeRemainingSecs())
    val lockoutRemainingSecs: StateFlow<Long> = _lockoutRemainingSecs.asStateFlow()

    private val _activeScreen = MutableStateFlow("login")
    val activeScreen: StateFlow<String> = _activeScreen.asStateFlow()

    private val _currentEditingPurchase = MutableStateFlow<Purchase?>(null)
    val currentEditingPurchase: StateFlow<Purchase?> = _currentEditingPurchase.asStateFlow()

    val purchases: StateFlow<List<Purchase>> = purchaseDao.getAllPurchasesFlow()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val sales: StateFlow<List<Sale>> = saleDao.getAllSalesFlow()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val customers: StateFlow<List<Customer>> = customerDao.getAllCustomersFlow()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val promoVariants: StateFlow<List<PromoVariant>> = promoVariantDao.getAllVariantsFlow()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val promoImages: StateFlow<List<PromoImage>> = promoImageDao.getAllImagesFlow()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _toastMessage = MutableSharedFlow<String>()
    val toastMessage: SharedFlow<String> = _toastMessage.asSharedFlow()

    private var lockoutJob: Job? = null

    init {
        if (!securityPrefs.hasPin()) {
            _activeScreen.value = "setup_pin"
        } else {
            _activeScreen.value = "login"
        }
        startLockoutTicker()
    }

    private fun startLockoutTicker() {
        lockoutJob?.cancel()
        lockoutJob = viewModelScope.launch {
            while (true) {
                val remaining = securityPrefs.getLockTimeRemainingSecs()
                _lockoutRemainingSecs.value = remaining
                _isLocked.value = remaining > 0
                delay(1000)
            }
        }
    }

    fun navigateTo(screen: String) {
        _activeScreen.value = screen
    }

    fun setEditingPurchase(purchase: Purchase?) {
        _currentEditingPurchase.value = purchase
    }

    fun verifyPin(pin: String): Boolean {
        if (securityPrefs.isLocked()) return false
        val ok = securityPrefs.verifyPin(pin)
        if (ok) {
            _activeScreen.value = "history"
            viewModelScope.launch { _toastMessage.emit("¡Bienvenido!") }
        } else {
            val remaining = securityPrefs.getLockTimeRemainingSecs()
            if (remaining > 0) {
                _isLocked.value = true
                _lockoutRemainingSecs.value = remaining
                viewModelScope.launch { _toastMessage.emit("Bloqueado por 30 segundos.") }
            } else {
                val attempts = securityPrefs.getFailedAttempts()
                val remainingAttempts = 3 - attempts
                viewModelScope.launch {
                    _toastMessage.emit("PIN incorrecto. Quedan $remainingAttempts intentos.")
                }
            }
        }
        return ok
    }

    fun createPin(pin: String) {
        securityPrefs.setPin(pin)
        _pinExists.value = true
        _activeScreen.value = "history"
        viewModelScope.launch { _toastMessage.emit("PIN creado con éxito. ¡Bienvenido!") }
    }

    fun changePin(currentPin: String, newPin: String): Boolean {
        val hashedCurrent = com.example.lib.Crypto.sha256(currentPin)
        val saved = securityPrefs.getHashedPin()
        if (hashedCurrent != saved) {
            viewModelScope.launch { _toastMessage.emit("PIN actual incorrecto.") }
            return false
        }
        securityPrefs.setPin(newPin)
        viewModelScope.launch { _toastMessage.emit("PIN actualizado con éxito.") }
        return true
    }

    fun resetApp() {
        viewModelScope.launch {
            try {
                // Order matters when foreign keys cascade.
                promoImageDao.deleteAllImages()
                promoVariantDao.deleteAllVariants()
                saleDao.deleteAllSales()
                purchaseDao.deleteAllPurchases()
                customerDao.deleteAllCustomers()

                // Remove any cached share images (copies live in cacheDir/share).
                runCatching {
                    java.io.File(getApplication<Application>().cacheDir, "share")
                        .listFiles()
                        ?.forEach { it.delete() }
                }

                securityPrefs.clearAll()
                _pinExists.value = false
                _activeScreen.value = "setup_pin"
                _toastMessage.emit("Aplicación restablecida. Datos borrados.")
            } catch (e: Exception) {
                e.printStackTrace()
                _toastMessage.emit("Error al borrar los datos: ${e.message}")
            }
        }
    }

    fun updateRates(usdCash: Float, usdTransf: Float, eurCash: Float, eurTransf: Float) {
        exchangePrefs.edit()
            .putFloat("rate_usd_cup_cash", usdCash)
            .putFloat("rate_usd_cup_transf", usdTransf)
            .putFloat("rate_eur_cup_cash", eurCash)
            .putFloat("rate_eur_cup_transf", eurTransf)
            .apply()
        _rateUsdCupCash.value = usdCash
        _rateUsdCupTransf.value = usdTransf
        _rateEurCupCash.value = eurCash
        _rateEurCupTransf.value = eurTransf
        viewModelScope.launch { _toastMessage.emit("Tasas de cambio actualizadas.") }
    }

    fun savePurchase(purchase: Purchase, promos: List<PromoDraft> = emptyList()) {
        viewModelScope.launch {
            try {
                val purchaseId: Int
                if (purchase.id == 0) {
                    purchaseId = purchaseDao.insertPurchase(purchase).toInt()
                    _toastMessage.emit("Compra registrada correctamente.")
                } else {
                    purchaseDao.updatePurchase(purchase)
                    purchaseId = purchase.id
                    _toastMessage.emit("Compra actualizada correctamente.")
                }
                replacePromotions(purchaseId, promos)
                _activeScreen.value = "history"
            } catch (e: Exception) {
                e.printStackTrace()
                _toastMessage.emit("Error al guardar: ${e.message}")
            }
        }
    }

    private suspend fun replacePromotions(purchaseId: Int, promos: List<PromoDraft>) {
        promoVariantDao.deleteVariantsForPurchase(purchaseId)
        promos.forEachIndexed { index, draft ->
            val hasContent = draft.copy?.isNotBlank() == true ||
                draft.label?.isNotBlank() == true ||
                draft.images.isNotEmpty()
            if (!hasContent) return@forEachIndexed

            val variantId = promoVariantDao.insertVariant(
                PromoVariant(
                    purchaseId = purchaseId,
                    label = draft.label?.takeIf { it.isNotBlank() },
                    copy = draft.copy?.takeIf { it.isNotBlank() },
                    sortOrder = index
                )
            ).toInt()

            draft.images.forEachIndexed { imgIndex, base64 ->
                promoImageDao.insertImage(
                    PromoImage(
                        variantId = variantId,
                        photoBase64 = base64,
                        sortOrder = imgIndex
                    )
                )
            }
        }
    }

    suspend fun getPromoDrafts(purchaseId: Int): List<PromoDraft> {
        val variants = promoVariantDao.getVariantsForPurchase(purchaseId)
        return variants.map { variant ->
            PromoDraft(
                label = variant.label,
                copy = variant.copy,
                images = promoImageDao.getImagesForVariant(variant.id).map { it.photoBase64 }
            )
        }
    }

    fun duplicatePurchase(purchase: Purchase) {
        viewModelScope.launch {
            val copy = purchase.copy(
                id = 0,
                name = "${purchase.name} (Copia)",
                status = "Planificado",
                purchaseDate = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
            )
            purchaseDao.insertPurchase(copy)
            _toastMessage.emit("Compra duplicada.")
        }
    }

    fun deletePurchase(id: Int) {
        viewModelScope.launch {
            purchaseDao.deletePurchaseById(id)
            _toastMessage.emit("Compra eliminada.")
        }
    }

    fun deleteSale(saleId: Int) {
        viewModelScope.launch {
            val s = saleDao.getAllSales().firstOrNull { it.id == saleId } ?: return@launch
            saleDao.deleteSaleById(saleId)
            
            // Revert status of purchase if it was "Vendido"
            val purchase = purchaseDao.getPurchaseById(s.purchaseId)
            if (purchase != null && purchase.status == "Vendido") {
                purchaseDao.updatePurchase(purchase.copy(status = "En Cuba"))
            }
            _toastMessage.emit("Venta eliminada.")
        }
    }

    fun showToast(msg: String) {
        viewModelScope.launch {
            _toastMessage.emit(msg)
        }
    }

    fun saveCustomer(customer: Customer) {
        viewModelScope.launch {
            if (customer.id == 0) {
                customerDao.insertCustomer(customer)
                _toastMessage.emit("Cliente guardado correctamente.")
            } else {
                customerDao.updateCustomer(customer)
                _toastMessage.emit("Cliente actualizado correctamente.")
            }
        }
    }

    fun deleteCustomer(customer: Customer) {
        viewModelScope.launch {
            customerDao.deleteCustomer(customer)
            _toastMessage.emit("Cliente eliminado.")
        }
    }

    fun recordSale(
        purchaseId: Int, 
        quantitySold: Int, 
        pricePerUnitUsd: Double, 
        date: String,
        customerId: Int? = null,
        amountPaidUsd: Double? = null
    ) {
        viewModelScope.launch {
            val purchase = purchaseDao.getPurchaseById(purchaseId) ?: return@launch
            
            val existingSales = saleDao.getAllSales().filter { it.purchaseId == purchaseId }
            val alreadySold = existingSales.sumOf { it.quantitySold }
            val remainingStock = purchase.quantity - alreadySold
            
            if (quantitySold > remainingStock) {
                _toastMessage.emit("Error: Stock insuficiente. Solo quedan $remainingStock unidades.")
                return@launch
            }

            val totalAmountUsd = quantitySold * pricePerUnitUsd
            val paid = amountPaidUsd ?: totalAmountUsd

            val sale = Sale(
                purchaseId = purchaseId,
                quantitySold = quantitySold,
                pricePerUnitUsd = pricePerUnitUsd,
                saleDate = date,
                customerId = customerId,
                totalAmountUsd = totalAmountUsd,
                amountPaidUsd = paid
            )
            saleDao.insertSale(sale)

            val newTotalSold = alreadySold + quantitySold
            if (newTotalSold == purchase.quantity) {
                val updatedPurchase = purchase.copy(status = "Vendido")
                purchaseDao.updatePurchase(updatedPurchase)
                _toastMessage.emit("Venta registrada. ¡Producto completamente vendido!")
            } else {
                if (purchase.status == "Planificado" || purchase.status == "En Tránsito") {
                    val updatedPurchase = purchase.copy(status = "En Cuba")
                    purchaseDao.updatePurchase(updatedPurchase)
                }
                _toastMessage.emit("Venta de $quantitySold unidades registrada con éxito.")
            }
        }
    }

    fun exportBackup(context: Context) {
        viewModelScope.launch {
            try {
                val serialized = BackupHelper.serializeBackup(
                    purchases.value,
                    sales.value,
                    promoVariantDao.getAllVariants(),
                    promoImageDao.getAllImages()
                )
                val fileName = BackupHelper.saveBackupToDownloads(context, serialized)
                _toastMessage.emit("Respaldo exportado correctamente a Descargas: $fileName")
            } catch (e: Exception) {
                e.printStackTrace()
                _toastMessage.emit("Error al exportar: ${e.message}")
            }
        }
    }

    fun importBackup(jsonStr: String) {
        viewModelScope.launch {
            try {
                val backupData = BackupHelper.deserializeBackup(jsonStr)
                
                promoImageDao.deleteAllImages()
                promoVariantDao.deleteAllVariants()
                saleDao.deleteAllSales()
                purchaseDao.deleteAllPurchases()
                
                val purchaseIdMap = HashMap<Int, Int>()
                for (p in backupData.purchases) {
                    val originalId = p.id
                    val newId = purchaseDao.insertPurchase(p.copy(id = 0)).toInt()
                    purchaseIdMap[originalId] = newId
                }
                
                for (s in backupData.sales) {
                    val mappedPurchaseId = purchaseIdMap[s.purchaseId]
                    if (mappedPurchaseId != null) {
                        saleDao.insertSale(s.copy(id = 0, purchaseId = mappedPurchaseId))
                    }
                }

                val variantIdMap = HashMap<Int, Int>()
                for (v in backupData.promoVariants) {
                    val mappedPurchaseId = purchaseIdMap[v.purchaseId] ?: continue
                    val newVariantId = promoVariantDao.insertVariant(
                        v.copy(id = 0, purchaseId = mappedPurchaseId)
                    ).toInt()
                    variantIdMap[v.id] = newVariantId
                }

                for (img in backupData.promoImages) {
                    val mappedVariantId = variantIdMap[img.variantId] ?: continue
                    promoImageDao.insertImage(
                        img.copy(id = 0, variantId = mappedVariantId)
                    )
                }
                
                _toastMessage.emit("Respaldo restaurado: ${backupData.purchases.size} compras importadas.")
                _activeScreen.value = "history"
            } catch (e: SecurityException) {
                _toastMessage.emit("Error: Archivo corrupto o modificado")
            } catch (e: Exception) {
                _toastMessage.emit("Error: Archivo no válido")
            }
        }
    }
}
