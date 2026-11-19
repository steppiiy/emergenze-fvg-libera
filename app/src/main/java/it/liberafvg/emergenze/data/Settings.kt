package it.liberafvg.emergenze.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Impostazioni salvate solo sul telefono. */
class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("impostazioni", Context.MODE_PRIVATE)
    private val _onboardingDone = MutableStateFlow(prefs.getBoolean("onboarding_fatto", false))
    val onboardingDone: StateFlow<Boolean> = _onboardingDone

    fun setOnboardingDone(v: Boolean) { prefs.edit().putBoolean("onboarding_fatto", v).apply(); _onboardingDone.value = v }
}
