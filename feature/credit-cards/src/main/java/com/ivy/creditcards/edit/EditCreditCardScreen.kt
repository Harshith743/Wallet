package com.ivy.creditcards.edit

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.ivy.creditcards.DeleteCardDialog
import com.ivy.navigation.EditCreditCardScreen
import com.ivy.navigation.navigation
import com.ivy.navigation.screenScopedViewModel
import com.ivy.ui.R
import com.ivy.ui.component.BackButton

@Composable
fun EditCreditCardScreenImpl(
    screen: EditCreditCardScreen,
    viewModel: EditCreditCardViewModel = screenScopedViewModel(),
) {
    LaunchedEffect(screen.cardId) {
        viewModel.onEvent(EditCreditCardUiEvent.Load(screen.cardId))
    }
    // The photo picker resolves through the host activity, so it lives here and never in
    // EditCreditCardUi, which screenshot tests render without an activity.
    val photoPicker = rememberLauncherForActivityResult(PickVisualMedia()) { uri ->
        uri?.let { viewModel.onEvent(EditCreditCardUiEvent.PhotoPicked(it)) }
    }
    EditCreditCardUi(
        state = viewModel.uiState(),
        onEvent = viewModel::onEvent,
        onPickPhoto = { photoPicker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditCreditCardUi(
    state: EditCreditCardUiState,
    onEvent: (EditCreditCardUiEvent) -> Unit,
    modifier: Modifier = Modifier,
    onPickPhoto: () -> Unit = {},
) {
    val nav = navigation()
    Scaffold(
        modifier = modifier,
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text(
                        text = stringResource(
                            if (state.isEdit) R.string.edit_credit_card else R.string.add_credit_card
                        )
                    )
                },
                navigationIcon = { BackButton(onClick = { nav.back() }) },
            )
        },
    ) { innerPadding ->
        Box(modifier = Modifier.padding(innerPadding)) {
            // The form waits for the card so it never shows defaults that then flip to the loaded values
            if (!state.loading) {
                Form(state = state, onEvent = onEvent, onPickPhoto = onPickPhoto)
            }
            // An overlay, so the form does not shift while saving
            if (state.loading || state.saving) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                )
            }
        }
    }
    if (state.deleteDialogVisible) {
        DeleteCardDialog(
            cardName = state.cardName,
            onConfirm = { onEvent(EditCreditCardUiEvent.DeleteConfirm) },
            onDismiss = { onEvent(EditCreditCardUiEvent.DeleteDismiss) },
        )
    }
}

@Composable
private fun Form(
    state: EditCreditCardUiState,
    onEvent: (EditCreditCardUiEvent) -> Unit,
    onPickPhoto: () -> Unit,
) {
    LazyColumn(
        // The app is edge-to-edge and the Scaffold insets exclude the keyboard
        modifier = Modifier.imePadding(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { CardNumberSection(state = state, onEvent = onEvent) }
        item { NetworkIssuerSection(state = state, onEvent = onEvent) }
        item { NamesSection(state = state, onEvent = onEvent) }
        item { ExpiryCvvRow(state = state, onEvent = onEvent) }
        item { LimitAndDaysSection(state = state, onEvent = onEvent) }
        if (!state.isEdit) {
            item { OpeningBalanceSection(state = state, onEvent = onEvent) }
        }
        item { DesignSection(state = state, onEvent = onEvent, onPickPhoto = onPickPhoto) }
        item { RepaymentAccountSection(state = state, onEvent = onEvent) }
        item { PayeeVpaField(state = state, onEvent = onEvent) }
        item { Actions(state = state, onEvent = onEvent) }
    }
}

@Composable
private fun Actions(
    state: EditCreditCardUiState,
    onEvent: (EditCreditCardUiEvent) -> Unit,
) {
    Column {
        Spacer(Modifier.height(8.dp))
        Button(
            modifier = Modifier.fillMaxWidth(),
            enabled = !state.saving && !state.loading,
            onClick = { onEvent(EditCreditCardUiEvent.Save) },
        ) {
            Text(stringResource(R.string.save))
        }
        if (state.isEdit) {
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                onClick = { onEvent(EditCreditCardUiEvent.DeleteClick) },
            ) {
                Text(stringResource(R.string.delete))
            }
        }
    }
}
