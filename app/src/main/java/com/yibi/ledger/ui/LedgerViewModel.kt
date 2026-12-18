package com.yibi.ledger.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.yibi.ledger.data.AppIconSwitcher
import com.yibi.ledger.data.AppUpdater
import com.yibi.ledger.data.CategorySaveResult
import com.yibi.ledger.data.InstallOutcome
import com.yibi.ledger.data.LedgerRepository
import com.yibi.ledger.data.PendingPaymentStore
import com.yibi.ledger.data.SaveOutcome
import com.yibi.ledger.data.SettingsStore
import com.yibi.ledger.data.UpdateState
import com.yibi.ledger.domain.AppIconStyle
import com.yibi.ledger.domain.AppSettings
import com.yibi.ledger.domain.Category
import com.yibi.ledger.domain.DateTimes
import com.yibi.ledger.domain.EntryDraft
import com.yibi.ledger.domain.EntrySource
import com.yibi.ledger.domain.EntryType
import com.yibi.ledger.domain.HistoryFilter
import com.yibi.ledger.domain.LedgerEntry
import com.yibi.ledger.domain.LedgerParser
import com.yibi.ledger.domain.ParseContext
import com.yibi.ledger.domain.ParseResult
import com.yibi.ledger.domain.PeriodState
import com.yibi.ledger.domain.PendingPayment
import com.yibi.ledger.domain.PeriodType
import com.yibi.ledger.domain.Periods
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

enum class MainTab { HOME, HISTORY }

sealed interface AppDestination {
    data class Main(val tab: MainTab) : AppDestination
    data object Settings : AppDestination
    data class Categories(val fromSettings: Boolean) : AppDestination
}

class LedgerViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = LedgerRepository(application)
    private val settingsStore = SettingsStore(application)
    private val appUpdater = AppUpdater(application)

    init {
        // Keep the launcher alias in sync with the stored choice (e.g. after an app update).
        AppIconSwitcher.apply(application, settingsStore.settings.value.iconStyle)
        PendingPaymentStore.init(application)
    }

    private val revision = MutableStateFlow(0L)

    /** null = still loading from SQLite. */
    val categories: StateFlow<List<Category>?> = revision
        .map { repository.getCategories() }
        .flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val allEntries: StateFlow<List<LedgerEntry>?> = revision
        .map { repository.getEntries() }
        .flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val learnedCount: StateFlow<Int> = revision
        .map { repository.getLearnedRuleCount() }
        .flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.Eagerly, 0)

    val settings: StateFlow<AppSettings> = settingsStore.settings

    /** Payments parsed from system notifications, waiting for confirmation. */
    val pendingPayments: StateFlow<List<PendingPayment>> = PendingPaymentStore.payments

    /** State of the in-app GitHub Releases updater. */
    val updateState: StateFlow<UpdateState> = appUpdater.state

    // ---------------------------------------------------------------------------------------------
    // Navigation
    // ---------------------------------------------------------------------------------------------

    private val _destination = MutableStateFlow<AppDestination>(AppDestination.Main(MainTab.HOME))
    val destination: StateFlow<AppDestination> = _destination.asStateFlow()
    private var lastMainTab: MainTab = MainTab.HOME

    private val _historyFromHome = MutableStateFlow(false)
    val historyFromHome: StateFlow<Boolean> = _historyFromHome.asStateFlow()

    fun selectTab(tab: MainTab) {
        // Re-tapping the active tab is a no-op so a History opened from Home keeps its back arrow.
        if (_destination.value == AppDestination.Main(tab)) return
        lastMainTab = tab
        _historyFromHome.value = false
        _destination.value = AppDestination.Main(tab)
    }

    fun openSettings() {
        _destination.value = AppDestination.Settings
    }

    fun closeSettings() {
        _destination.value = AppDestination.Main(lastMainTab)
    }

    fun openCategories(fromSettings: Boolean) {
        _destination.value = AppDestination.Categories(fromSettings)
    }

    fun closeCategories() {
        val current = _destination.value as? AppDestination.Categories
        _destination.value = if (current?.fromSettings == true) AppDestination.Settings else AppDestination.Main(MainTab.HOME)
    }

    // ---------------------------------------------------------------------------------------------
    // Home period state
    // ---------------------------------------------------------------------------------------------

    private val _today = MutableStateFlow(DateTimes.today())
    val today: StateFlow<LocalDate> = _today.asStateFlow()

    private val _homePeriod = MutableStateFlow(Periods.initial(DateTimes.today()))
    val homePeriod: StateFlow<PeriodState> = _homePeriod.asStateFlow()
    private val _homeBackStack = MutableStateFlow<List<PeriodState>>(emptyList())
    val homeBackStack: StateFlow<List<PeriodState>> = _homeBackStack.asStateFlow()

    fun setPeriodType(type: PeriodType) {
        val today = DateTimes.today()
        _homeBackStack.value = emptyList()
        _homePeriod.value = Periods.switchType(_homePeriod.value, type, today)
    }

    fun shiftPeriod(delta: Int) {
        val today = DateTimes.today()
        val current = _homePeriod.value
        if (delta > 0 && current.followingCurrent) return
        val candidate = Periods.shift(current, delta, today)
        if (delta > 0 && Periods.range(candidate.type, candidate.anchor).start.isAfter(today)) return
        _homePeriod.value = candidate
    }

    fun resetToCurrentPeriod() {
        val current = _homePeriod.value
        _homeBackStack.value = emptyList()
        _homePeriod.value = Periods.resetToCurrent(current.type, DateTimes.today())
    }

    fun drillIntoDay(day: LocalDate) {
        val today = DateTimes.today()
        if (day.isAfter(today)) return
        _homeBackStack.value = _homeBackStack.value + _homePeriod.value
        _homePeriod.value = Periods.normalized(PeriodType.DAY, day, today)
    }

    fun drillIntoMonth(year: Int, month: Int) {
        val today = DateTimes.today()
        val target = YearMonth.of(year, month)
        if (target.isAfter(YearMonth.from(today))) return
        val anchor = if (YearMonth.from(today) == target) today else target.atDay(1)
        _homeBackStack.value = _homeBackStack.value + _homePeriod.value
        _homePeriod.value = Periods.normalized(PeriodType.MONTH, anchor, today)
    }

    fun navigateToPeriod(type: PeriodType, anchor: LocalDate) {
        val today = DateTimes.today()
        val normalized = Periods.normalized(type, anchor, today)
        if (Periods.range(normalized.type, normalized.anchor).start.isAfter(today)) return
        _homeBackStack.value = emptyList()
        _homePeriod.value = normalized
    }

    fun popPeriodBack(): Boolean {
        val stack = _homeBackStack.value
        if (stack.isEmpty()) return false
        _homePeriod.value = stack.last()
        _homeBackStack.value = stack.dropLast(1)
        return true
    }

    /** Called when the activity resumes; keeps the "following current" view in sync across midnight. */
    fun syncToday() {
        val today = DateTimes.today()
        _today.value = today
        _homePeriod.update { Periods.syncWithToday(it, today) }
        // A back-stack parent that was "following current" must also follow the new day,
        // otherwise returning from a drilled-in day would land on last week/last year labelled 本周/今年.
        _homeBackStack.update { stack -> stack.map { Periods.syncWithToday(it, today) } }
    }

    // ---------------------------------------------------------------------------------------------
    // History filter
    // ---------------------------------------------------------------------------------------------

    private val _historyFilter = MutableStateFlow(HistoryFilter())
    val historyFilter: StateFlow<HistoryFilter> = _historyFilter.asStateFlow()

    fun updateHistoryFilter(filter: HistoryFilter) {
        _historyFilter.value = filter
    }

    fun openHistory(filter: HistoryFilter) {
        _historyFilter.value = filter
        _historyFromHome.value = true
        lastMainTab = MainTab.HISTORY
        _destination.value = AppDestination.Main(MainTab.HISTORY)
    }

    fun openHistorySearch() {
        _historyFilter.value = HistoryFilter()
        _historyFromHome.value = true
        lastMainTab = MainTab.HISTORY
        _destination.value = AppDestination.Main(MainTab.HISTORY)
    }

    fun leaveHistoryForHome() {
        _historyFromHome.value = false
        lastMainTab = MainTab.HOME
        _destination.value = AppDestination.Main(MainTab.HOME)
    }

    // ---------------------------------------------------------------------------------------------
    // Parsing & suggestions
    // ---------------------------------------------------------------------------------------------

    private suspend fun parseContext(): ParseContext = withContext(Dispatchers.IO) {
        ParseContext(
            categories = repository.getCategories(),
            learnedRules = repository.getLearnedRules(),
            now = System.currentTimeMillis(),
            zone = ZoneId.systemDefault(),
        )
    }

    suspend fun parseUtterance(text: String, source: EntrySource = EntrySource.TEXT): ParseResult {
        val context = parseContext()
        return withContext(Dispatchers.Default) { LedgerParser.parse(text, context, source) }
    }

    suspend fun suggestCategory(text: String, type: EntryType, source: EntrySource): LedgerParser.CategorySuggestion {
        val context = parseContext()
        return withContext(Dispatchers.Default) { LedgerParser.suggestCategory(text, type, context, source) }
    }

    /** Converts queued payment notifications into editable drafts with a category suggestion. */
    suspend fun buildPendingDrafts(payments: List<PendingPayment>): List<EntryDraft> {
        if (payments.isEmpty()) return emptyList()
        val context = parseContext()
        return withContext(Dispatchers.Default) {
            payments.map { payment ->
                val note = payment.note
                val suggestion = LedgerParser.suggestCategory(note, payment.type, context, EntrySource.NOTIFICATION)
                EntryDraft(
                    type = payment.type,
                    amountCents = payment.amountCents,
                    categoryId = suggestion.categoryId,
                    note = note,
                    occurredAt = payment.occurredAt,
                    source = EntrySource.NOTIFICATION,
                    createdAt = payment.createdAt,
                    rawText = payment.rawText,
                    autoClassified = suggestion.categoryId.isNotEmpty(),
                    classificationReason = suggestion.reason,
                    categoryNeedsReview = suggestion.needsReview,
                    dateInferred = false,
                )
            }
        }
    }

    fun removePendingPayments(ids: Set<String>) {
        PendingPaymentStore.remove(getApplication(), ids)
    }

    fun restorePendingPayments(items: List<PendingPayment>) {
        PendingPaymentStore.restore(getApplication(), items)
    }

    fun clearPendingPayments() {
        PendingPaymentStore.clear(getApplication())
    }

    // ---------------------------------------------------------------------------------------------
    // Writes
    // ---------------------------------------------------------------------------------------------

    private fun bumpRevision() {
        revision.update { it + 1 }
    }

    suspend fun saveDrafts(drafts: List<EntryDraft>, fallbackSource: EntrySource? = null): SaveOutcome {
        return withContext(Dispatchers.IO + NonCancellable) {
            val outcome = repository.saveEntries(drafts, fallbackSource)
            bumpRevision()
            outcome
        }
    }

    suspend fun updateEntry(draft: EntryDraft): Boolean {
        return withContext(Dispatchers.IO + NonCancellable) {
            val ok = repository.updateEntry(draft)
            if (ok) bumpRevision()
            ok
        }
    }

    suspend fun deleteEntry(entry: LedgerEntry): Boolean {
        return withContext(Dispatchers.IO + NonCancellable) {
            val ok = repository.deleteEntry(entry.id)
            if (ok) bumpRevision()
            ok
        }
    }

    suspend fun restoreEntry(entry: LedgerEntry) {
        withContext(Dispatchers.IO + NonCancellable) {
            repository.restoreEntry(entry)
            bumpRevision()
        }
    }

    /** Undo for a just-saved batch: removes the rows and restores learned rules in one transaction. */
    suspend fun undoInserted(outcome: SaveOutcome) {
        if (outcome.ids.isEmpty() && outcome.ruleSnapshots.isEmpty()) return
        withContext(Dispatchers.IO + NonCancellable) {
            repository.undoEntries(outcome)
            bumpRevision()
        }
    }

    suspend fun addCategory(
        name: String,
        type: EntryType,
        color: Long,
        keywords: List<String>,
    ): CategorySaveResult {
        return withContext(Dispatchers.IO + NonCancellable) {
            val result = repository.addCategory(name, type, color, keywords)
            if (result is CategorySaveResult.Success) bumpRevision()
            result
        }
    }

    suspend fun updateCategory(
        id: String,
        name: String,
        color: Long,
        keywords: List<String>,
    ): CategorySaveResult {
        return withContext(Dispatchers.IO + NonCancellable) {
            val result = repository.updateCategory(id, name, color, keywords)
            if (result is CategorySaveResult.Success) bumpRevision()
            result
        }
    }

    suspend fun deleteCategory(id: String): Int {
        return withContext(Dispatchers.IO + NonCancellable) {
            val count = repository.deleteCategory(id)
            _historyFilter.update { filter ->
                if (filter.categoryId == id) filter.copy(categoryId = null) else filter
            }
            bumpRevision()
            count
        }
    }

    suspend fun clearLearnedHabits() {
        withContext(Dispatchers.IO + NonCancellable) {
            repository.clearLearnedRules()
            bumpRevision()
        }
    }

    suspend fun resetAllData() {
        withContext(Dispatchers.IO + NonCancellable) {
            repository.resetAllData()
            settingsStore.resetAll()
            PendingPaymentStore.clear(getApplication())
            AppIconSwitcher.apply(getApplication(), AppIconStyle.CINNABAR)
            _historyFilter.value = HistoryFilter()
            _homeBackStack.value = emptyList()
            val today = DateTimes.today()
            _today.value = today
            _homePeriod.value = Periods.initial(today)
            _historyFromHome.value = false
            lastMainTab = MainTab.HOME
            _destination.value = AppDestination.Main(MainTab.HOME)
            bumpRevision()
        }
    }

    fun setFontScale(value: Float) = settingsStore.setFontScale(value)

    fun setThemeMode(mode: com.yibi.ledger.domain.ThemeMode) = settingsStore.setThemeMode(mode)

    fun setMonthlyBudget(cents: Long) = settingsStore.setMonthlyBudget(cents)

    fun setIconStyle(style: AppIconStyle) {
        settingsStore.setIconStyle(style)
        AppIconSwitcher.apply(getApplication(), style)
    }

    fun checkForUpdate() {
        viewModelScope.launch { appUpdater.check() }
    }

    fun downloadUpdate() {
        viewModelScope.launch { appUpdater.download() }
    }

    fun installUpdate(): InstallOutcome = appUpdater.install()

    override fun onCleared() {
        super.onCleared()
        repository.close()
    }
}