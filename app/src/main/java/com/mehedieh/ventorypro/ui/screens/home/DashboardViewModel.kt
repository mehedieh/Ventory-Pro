package com.mehedieh.ventorypro.ui.screens.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mehedieh.ventorypro.core.Dates
import com.mehedieh.ventorypro.core.Period
import com.mehedieh.ventorypro.data.db.InventoryTotals
import com.mehedieh.ventorypro.data.repo.PeriodSummary
import com.mehedieh.ventorypro.data.repo.ProductRepository
import com.mehedieh.ventorypro.data.repo.ReportRepository
import com.mehedieh.ventorypro.data.repo.StockFlow
import com.mehedieh.ventorypro.data.repo.TxnSummary
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

data class DashboardState(
    val totals: InventoryTotals? = null,
    val flow: StockFlow? = null,
    val period: Period = Period.WEEK,
    val summary: PeriodSummary? = null,
    val recent: List<TxnSummary> = emptyList(),
    val receivable: Long = 0,
    val payable: Long = 0,
    val flowDays: Int = 7,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class DashboardViewModel @Inject constructor(
    products: ProductRepository,
    private val reports: ReportRepository,
) : ViewModel() {
    val period = MutableStateFlow(Period.WEEK)
    val flowDays = MutableStateFlow(7)

    private val summary = period.flatMapLatest { reports.observePeriod(Dates.periodRange(it)) }
    private val flow = flowDays.flatMapLatest { reports.observeStockFlow(it) }
    private val money = combine(reports.observeReceivable(), reports.observePayable()) { r, p -> r to p }

    val state: StateFlow<DashboardState> = combine(
        products.observeTotals(), flow, summary, reports.observeRecent(6), money,
    ) { totals, f, s, recent, rp ->
        DashboardState(totals, f, period.value, s, recent, rp.first, rp.second, flowDays.value)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DashboardState())

    val attentionCount: StateFlow<Int> = products.observeAttention().map { it.size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)
}
