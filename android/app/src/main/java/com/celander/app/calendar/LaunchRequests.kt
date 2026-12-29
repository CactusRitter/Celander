package com.celander.app.calendar

import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import javax.inject.Inject
import javax.inject.Singleton

/** A view and day to show on the home screen; a null [epochDay] keeps the selected day. */
data class ViewRequest(val destination: HomeDestination, val epochDay: Long?)

/**
 * What to show on the home screen because the app was opened from outside: a sheet (a tapped
 * reminder or widget entry) or a view (a tapped widget).
 */
@Singleton
class LaunchRequests @Inject constructor() {
    private val _sheet = MutableStateFlow<HomeSheet?>(null)
    val sheet: StateFlow<HomeSheet?> = _sheet.asStateFlow()

    private val _view = MutableStateFlow<ViewRequest?>(null)
    val view: StateFlow<ViewRequest?> = _view.asStateFlow()

    private val _arrivals = Channel<Unit>(Channel.CONFLATED)

    /**
     * One signal per request, so navigation returns to the home screen even when the home screen
     * consumed the request before navigation saw it. It waits for navigation: when Android had closed the app with
     * Settings open, the request arrives before the screens are back, and the new event opened underneath Settings.
     */
    val arrivals: Flow<Unit> = _arrivals.receiveAsFlow()

    fun open(sheet: HomeSheet) {
        _sheet.value = sheet
        _arrivals.trySend(Unit)
    }

    fun show(request: ViewRequest) {
        _view.value = request
        _arrivals.trySend(Unit)
    }

    fun consume() {
        _sheet.value = null
    }

    fun consumeView() {
        _view.value = null
    }
}
