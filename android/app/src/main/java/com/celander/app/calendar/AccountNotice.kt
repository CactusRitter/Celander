package com.celander.app.calendar

import android.os.SystemClock
import androidx.lifecycle.ViewModel
import com.celander.app.R
import com.celander.app.core.database.AccountDao
import com.celander.app.core.database.AccountEntity
import com.celander.app.core.database.RefusedChange
import com.celander.app.core.model.AccountStatus
import com.celander.app.core.ui.SnackbarManager
import com.celander.app.core.ui.UiText
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow

/** What keeps an account from syncing and only the user can put right. Problems that pass by themselves are not among them. */
sealed interface AccountProblem {
    data class SignIn(val account: String) : AccountProblem

    data class Refused(val changes: Int) : AccountProblem

    companion object {
        /** The most pressing one: without a sign-in nothing of the account is synced at all. */
        fun of(accounts: List<AccountEntity>, refused: List<RefusedChange>): AccountProblem? =
            accounts.firstOrNull { it.status == AccountStatus.NEEDS_SIGN_IN.name }?.let { SignIn(it.displayName) }
                ?: refused.size.takeIf { it > 0 }?.let(::Refused)
    }
}

/**
 * Tells such a problem on the home screen, in the message at the bottom with the way to Accounts, where the details are. Once
 * for each problem and again only after [REPEAT_MILLIS]: it is meant to be known, not to be in the way.
 */
@HiltViewModel
class AccountNotice @Inject constructor(
    dao: AccountDao,
    private val snackbar: SnackbarManager,
) : ViewModel() {
    private val problem: Flow<AccountProblem?> =
        combine(dao.observeAccounts(), dao.observeRefused()) { accounts, refused -> AccountProblem.of(accounts, refused) }.distinctUntilChanged()

    private val _openAccounts = Channel<Unit>(Channel.CONFLATED)

    /** The user asked for the details. */
    val openAccounts: Flow<Unit> = _openAccounts.receiveAsFlow()

    private var told: AccountProblem? = null
    private var toldAt = 0L

    /** Runs while the home screen is shown. */
    suspend fun tell() = problem.collectLatest { problem ->
        if (problem == null) return@collectLatest
        if (problem == told && SystemClock.elapsedRealtime() - toldAt < REPEAT_MILLIS) return@collectLatest
        // An "Undo" that is still offered stays.
        snackbar.current.first { it == null }
        told = problem
        toldAt = SystemClock.elapsedRealtime()
        val text = when (problem) {
            is AccountProblem.SignIn -> UiText.Res(R.string.accounts_problem_sign_in, listOf(problem.account))
            is AccountProblem.Refused -> UiText.Plural(R.plurals.accounts_refused, problem.changes)
        }
        snackbar.show(text, UiText.Res(R.string.action_show)) { _openAccounts.send(Unit) }
    }

    private companion object {
        const val REPEAT_MILLIS = 12 * 60 * 60 * 1000L
    }
}
