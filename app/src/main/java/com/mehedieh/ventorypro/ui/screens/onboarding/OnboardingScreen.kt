package com.mehedieh.ventorypro.ui.screens.onboarding

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import com.mehedieh.ventorypro.data.prefs.CURRENCIES
import com.mehedieh.ventorypro.data.prefs.SettingsRepository
import com.mehedieh.ventorypro.data.repo.ExpenseRepository
import com.mehedieh.ventorypro.ui.components.SelectField
import com.mehedieh.ventorypro.ui.components.VButton
import com.mehedieh.ventorypro.ui.components.VTextField
import com.mehedieh.ventorypro.ui.theme.V
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class OnboardingViewModel @Inject constructor(val settings: SettingsRepository, val expenses: ExpenseRepository) : ViewModel()

@Composable
fun OnboardingScreen(vm: OnboardingViewModel = hiltViewModel()) {
    var step by remember { mutableStateOf(0) }
    var business by remember { mutableStateOf("") }
    var owner by remember { mutableStateOf("") }
    var currency by remember { mutableStateOf(CURRENCIES.first()) }
    val scope = rememberCoroutineScope()
    val c = V.colors
    AnimatedContent(step, label = "onboarding") { s ->
        if (s == 0) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(24.dp)) {
                Spacer(Modifier.weight(1f))
                Text(buildAnnotatedString {
                    append("PRECISION\n"); withStyle(SpanStyle(color = c.brand)) { append("INVENTORY\n") }; append("FOR\nGROWING\nBUSINESSES")
                }, style = MaterialTheme.typography.displayLarge, color = c.text)
                Spacer(Modifier.height(16.dp))
                Text("Built to simplify complex workflows and give you complete visibility into your inventory operations.",
                    style = MaterialTheme.typography.bodyMedium, color = c.muted)
                Spacer(Modifier.height(10.dp))
                Text("Works fully offline · Your data stays on your phone", style = MaterialTheme.typography.labelMedium, color = c.brandDeep)
                Spacer(Modifier.height(28.dp))
                VButton("Explore Inventory", { step = 1 }, Modifier.fillMaxWidth())
            }
        } else {
            Column(Modifier.fillMaxSize().statusBarsPadding().imePadding().padding(horizontal = 24.dp)) {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                    Spacer(Modifier.height(24.dp))
                    Text("SET UP YOUR\nBUSINESS", style = MaterialTheme.typography.displayMedium, color = c.text)
                    Text("You can change these any time in Settings.", style = MaterialTheme.typography.bodyMedium, color = c.muted)
                    VTextField(business, { business = it }, label = "Business name", placeholder = "e.g. Rahman Electronics")
                    VTextField(owner, { owner = it }, label = "Your name", placeholder = "Shown in the dashboard greeting")
                    SelectField("Currency", CURRENCIES, currency, { "${it.code} — ${it.name}" }, { currency = it })
                }
                VButton("Start using Ventory Pro", {
                    scope.launch {
                        vm.expenses.ensureDefaultCategories()
                        vm.settings.update { it.copy(onboarded = true, businessName = business.trim(), ownerName = owner.trim(), currencyCode = currency.code) }
                    }
                }, Modifier.fillMaxWidth().padding(vertical = 16.dp).navigationBarsPadding())
            }
        }
    }
}
