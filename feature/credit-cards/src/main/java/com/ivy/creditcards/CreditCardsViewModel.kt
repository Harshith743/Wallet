package com.ivy.creditcards

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.lifecycle.viewModelScope
import com.ivy.base.Toaster
import com.ivy.base.threading.DispatchersProvider
import com.ivy.creditcards.model.AccountChipUi
import com.ivy.creditcards.model.CreditCardUi
import com.ivy.creditcards.model.CreditCardUiMapper
import com.ivy.creditcards.model.formatWithSymbol
import com.ivy.creditcards.pay.UpiPaymentRequest
import com.ivy.creditcards.session.AccountsSegmentSession
import com.ivy.data.DataObserver
import com.ivy.data.DataWriteEvent
import com.ivy.data.model.AccountId
import com.ivy.data.model.primitive.PositiveDouble
import com.ivy.data.repository.AccountRepository
import com.ivy.data.repository.CurrencyRepository
import com.ivy.domain.usecase.creditcard.CreditCardsOverviewUseCase
import com.ivy.domain.usecase.creditcard.DeleteCreditCardUseCase
import com.ivy.domain.usecase.creditcard.RecordCreditCardPaymentUseCase
import com.ivy.legacy.utils.amountToDoubleOrNull
import com.ivy.legacy.utils.format
import com.ivy.ui.ComposeViewModel
import com.ivy.ui.R
import com.ivy.ui.money.currencySymbol
import com.ivy.wallet.ui.theme.toComposeColor
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

@Stable
@HiltViewModel
class CreditCardsViewModel @Inject constructor(
    private val overviewUseCase: CreditCardsOverviewUseCase,
    private val recordPaymentUseCase: RecordCreditCardPaymentUseCase,
    private val deleteCreditCardUseCase: DeleteCreditCardUseCase,
    private val accountRepository: AccountRepository,
    private val currencyRepository: CurrencyRepository,
    private val uiMapper: CreditCardUiMapper,
    private val session: AccountsSegmentSession,
    private val toaster: Toaster,
    private val dataObserver: DataObserver,
    private val dispatchers: DispatchersProvider,
) : ComposeViewModel<CreditCardsUiState, CreditCardsUiEvent>() {

    private var baseCurrency by mutableStateOf("")
    private var cards by mutableStateOf<ImmutableList<CreditCardUi>>(persistentListOf())
    private var activeCardId by mutableStateOf<AccountId?>(null)
    private var revealedCardId by mutableStateOf<AccountId?>(null)
    private var totalDueText by mutableStateOf("")
    private var dueCardsCount by mutableIntStateOf(0)
    private var paySheet by mutableStateOf<PaySheetUi?>(null)
    private var deleteConfirmCardId by mutableStateOf<AccountId?>(null)
    private var pendingUpi by mutableStateOf<UpiPaymentRequest?>(null)
    private var reorderVisible by mutableStateOf(false)
    private var loading by mutableStateOf(true)

    init {
        viewModelScope.launch {
            dataObserver.writeEvents.collectLatest { event ->
                when (event) {
                    is DataWriteEvent.CreditCardChange, is DataWriteEvent.AccountChange -> load()
                    else -> {
                        // not relevant
                    }
                }
            }
        }
    }

    @Composable
    override fun uiState(): CreditCardsUiState {
        LaunchedEffect(Unit) {
            load()
        }
        return CreditCardsUiState(
            cards = cards,
            activeCardId = activeCardId,
            revealedCardId = revealedCardId,
            totalDueText = totalDueText,
            dueCardsCount = dueCardsCount,
            paySheet = paySheet,
            deleteConfirmCardId = deleteConfirmCardId,
            pendingUpi = pendingUpi,
            reorderVisible = reorderVisible,
            loading = loading,
        )
    }

    override fun onEvent(event: CreditCardsUiEvent) {
        viewModelScope.launch(dispatchers.default) {
            when (event) {
                is CreditCardsUiEvent.SelectCard -> selectCard(event.id)
                is CreditCardsUiEvent.Reveal -> revealedCardId = event.id
                is CreditCardsUiEvent.CloseReveal -> closeReveal(event.id)
                is CreditCardsUiEvent.PayNowClick -> openPaySheet(event.id, launchUpi = true)
                is CreditCardsUiEvent.MarkAsPaidClick -> openPaySheet(event.id, launchUpi = false)
                is CreditCardsUiEvent.PaySheetEvent -> onPaySheetEvent(event)
                is CreditCardsUiEvent.DeleteClick -> {
                    revealedCardId = null
                    deleteConfirmCardId = event.id
                }

                CreditCardsUiEvent.DeleteConfirm -> confirmDelete()
                CreditCardsUiEvent.DeleteDismiss -> deleteConfirmCardId = null
                CreditCardsUiEvent.UpiLaunched -> pendingUpi = null
                is CreditCardsUiEvent.ReorderModalVisible -> reorderVisible = event.visible
                is CreditCardsUiEvent.Reorder -> reorder(event.orderedIds)
                CreditCardsUiEvent.Refresh -> load()
            }
        }
    }

    private suspend fun onPaySheetEvent(event: CreditCardsUiEvent.PaySheetEvent) {
        when (event) {
            is CreditCardsUiEvent.PaySheetAmountChange -> updateSheet {
                copy(amountText = event.text, amountError = false, submitError = false)
            }

            is CreditCardsUiEvent.PaySheetAccountSelect -> updateSheet {
                copy(selectedAccountId = event.id, accountError = false, submitError = false)
            }

            is CreditCardsUiEvent.PaySheetNoteChange -> updateSheet { copy(note = event.note, submitError = false) }
            CreditCardsUiEvent.PaySheetConfirm -> confirmPayment()
            CreditCardsUiEvent.PaySheetDismiss -> paySheet = null
        }
    }

    private suspend fun load() {
        val currency = currencyRepository.getBaseCurrency().code
        val overview = overviewUseCase.overview()
        val loaded = overview.cards.map { uiMapper.map(it, currency) }.toImmutableList()
        // One snapshot: the UI never sees the new cards with the old active card (which
        // would play a swap animation on load)
        Snapshot.withMutableSnapshot {
            baseCurrency = currency
            cards = loaded
            totalDueText = formatWithSymbol(overview.totalDue, currency)
            dueCardsCount = overview.cardsWithDueCount
            activeCardId = session.activeCreditCardId?.takeIf { id -> loaded.any { it.id == id } }
                ?: loaded.firstOrNull()?.id
            if (loaded.none { it.id == revealedCardId }) revealedCardId = null
            loading = false
        }
    }

    private fun selectCard(id: AccountId) {
        session.activeCreditCardId = id
        Snapshot.withMutableSnapshot {
            activeCardId = id
            revealedCardId = null
        }
    }

    private fun closeReveal(id: AccountId?) {
        if (id == null || revealedCardId == id) revealedCardId = null
    }

    private suspend fun openPaySheet(cardId: AccountId, launchUpi: Boolean) {
        val card = cards.firstOrNull { it.id == cardId } ?: return
        revealedCardId = null
        val cardIds = cards.map { it.id }.toSet()
        val accounts = accountRepository.findAll()
            .filter { it.id !in cardIds }
            .map { AccountChipUi(id = it.id, name = it.name.value, color = it.color.value.toComposeColor()) }
        paySheet = PaySheetUi(
            cardId = cardId,
            cardName = card.name,
            payeeVpa = card.payeeVpa,
            currencySymbol = currencySymbol(baseCurrency),
            amountText = card.dueAmount.format(baseCurrency),
            launchUpi = launchUpi,
            accounts = accounts.toImmutableList(),
            selectedAccountId = card.repaymentAccountId?.takeIf { id -> accounts.any { it.id == id } },
            note = "",
            amountError = false,
            accountError = false,
            submitError = false,
        )
    }

    private fun updateSheet(transform: PaySheetUi.() -> PaySheetUi) {
        paySheet = paySheet?.transform()
    }

    private suspend fun confirmPayment() {
        val sheet = paySheet ?: return
        val amount = sheet.amountText.amountToDoubleOrNull()?.let { PositiveDouble.from(it).getOrNull() }
        val paidFrom = sheet.selectedAccountId
        if (amount == null || paidFrom == null) {
            paySheet = sheet.copy(amountError = amount == null, accountError = paidFrom == null)
            return
        }
        recordPaymentUseCase.record(
            cardId = sheet.cardId,
            amount = amount,
            paidFromAccountId = paidFrom,
            paidAt = null,
            note = sheet.note.takeIf { it.isNotBlank() },
        ).fold(
            // The sheet stays open with the error so nothing typed is lost
            ifLeft = { paySheet = sheet.copy(submitError = true) },
            ifRight = {
                paySheet = null
                if (sheet.launchUpi) {
                    pendingUpi = UpiPaymentRequest(
                        payeeVpa = sheet.payeeVpa,
                        payeeName = sheet.cardName,
                        amount = amount.value,
                        note = sheet.note,
                    )
                }
                load()
                toaster.show(if (sheet.launchUpi) R.string.payment_recorded_opening_upi else R.string.payment_recorded)
            },
        )
    }

    /**
     * Cards keep their relative order after every bank account (so account pickers list
     * them last): orderNum = (max bank orderNum + 1) + position.
     */
    private suspend fun reorder(orderedIds: List<AccountId>) {
        reorderVisible = false
        val accounts = accountRepository.findAll()
        val cardIds = orderedIds.toSet()
        val base = accounts.filter { it.id !in cardIds }.maxOfOrNull { it.orderNum }?.plus(1) ?: 0.0
        val byId = accounts.associateBy { it.id }
        val reordered = orderedIds.mapIndexedNotNull { index, id ->
            byId[id]?.copy(orderNum = base + index)
        }
        if (reordered.isNotEmpty()) {
            accountRepository.saveMany(reordered)
            toaster.show(R.string.order_saved)
        }
        load()
    }

    private suspend fun confirmDelete() {
        val id = deleteConfirmCardId ?: return
        deleteConfirmCardId = null
        deleteCreditCardUseCase.delete(id)
        if (session.activeCreditCardId == id) session.activeCreditCardId = null
        load()
        toaster.show(R.string.card_deleted)
    }
}
