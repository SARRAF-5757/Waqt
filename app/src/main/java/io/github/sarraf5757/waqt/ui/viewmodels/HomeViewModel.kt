// State for the Home screen: today's (or yesterday's) prayers and the exact-alarm permission hint

package io.github.sarraf5757.waqt.ui.viewmodels

import android.app.AlarmManager
import android.app.Application
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.sarraf5757.waqt.bridge.NativeModels
import io.github.sarraf5757.waqt.bridge.WaqtNativeBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class HomeViewModel(application: Application) : AndroidViewModel(application) {

    private val _homeState = MutableStateFlow<NativeModels.HomeState?>(null)
    val homeState: StateFlow<NativeModels.HomeState?> = _homeState.asStateFlow()

    /** 0 = today, -1 = yesterday (the only two days the Home screen can show) */
    private val _dayOffset = MutableStateFlow(0)
    val dayOffset: StateFlow<Int> = _dayOffset.asStateFlow()

    private val _needsExactAlarmPermission = MutableStateFlow(false)
    val needsExactAlarmPermission: StateFlow<Boolean> = _needsExactAlarmPermission.asStateFlow()

    init {
        loadHomeState()
        // Reload whenever a preference or a history row changes anywhere in the app
        viewModelScope.launch {
            WaqtNativeBridge.preferenceUpdates.collect { loadHomeState() }
        }
        viewModelScope.launch {
            WaqtNativeBridge.historyUpdates.collect { loadHomeState() }
        }
        // Re-read once a minute so the current prayer and countdown stay accurate
        viewModelScope.launch {
            while (isActive) {
                delay(60_000)
                loadHomeState()
            }
        }
    }

    fun previousDay() {
        if (_dayOffset.value > -1) {
            _dayOffset.value -= 1
            loadHomeState()
        }
    }

    fun nextDay() {
        if (_dayOffset.value < 0) {
            _dayOffset.value += 1
            loadHomeState()
        }
    }

    /** Fetches the selected day from the core on a background thread */
    fun loadHomeState() {
        viewModelScope.launch(Dispatchers.IO) {
            _homeState.value = WaqtNativeBridge.getHomeState(_dayOffset.value)
            _needsExactAlarmPermission.value = isExactAlarmPermissionMissing()
        }
    }

    /** Flips completion for a prayer on the displayed day; the bridge update event reloads the state */
    fun togglePrayer(prayerId: String) {
        val state = _homeState.value
        if (state == null) return
        for (prayer in state.prayers) {
            if (prayer.id == prayerId) {
                viewModelScope.launch(Dispatchers.IO) {
                    WaqtNativeBridge.setPrayerCompleted(state.dateKey, prayerId, !prayer.isCompleted)
                }
                return
            }
        }
    }

    /** Upgrades a late prayer to on time */
    fun markAsOnTime(prayerId: String) {
        val state = _homeState.value
        if (state == null) return
        viewModelScope.launch(Dispatchers.IO) {
            WaqtNativeBridge.markPrayerOnTime(state.dateKey, prayerId)
        }
    }

    private fun isExactAlarmPermissionMissing(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return false
        val alarmManager = getApplication<Application>().getSystemService(AlarmManager::class.java)
        if (alarmManager == null) return false
        return !alarmManager.canScheduleExactAlarms()
    }
}
