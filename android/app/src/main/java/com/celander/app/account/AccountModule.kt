package com.celander.app.account

import com.ce.kit.auth.AccountPhotos
import com.ce.kit.auth.PhotoProvider
import com.ce.kit.auth.TokenProvider
import android.content.Context
import com.celander.app.BuildConfig
import com.ce.kit.auth.GoogleAuth
import com.ce.kit.auth.MicrosoftAuth
import com.ce.kit.auth.TokenStore
import com.celander.app.account.google.GoogleCalendarApi
import com.celander.app.account.google.GoogleCalendarProvider
import com.celander.app.account.ics.IcsUrlProvider
import com.celander.app.account.microsoft.GraphCalendarApi
import com.celander.app.account.microsoft.MicrosoftCalendarProvider
import com.celander.app.core.database.CelanderDatabase
import com.celander.app.core.di.IoDispatcher
import com.celander.app.core.model.AccountType
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import okhttp3.OkHttpClient

@Module
@InstallIn(SingletonComponent::class)
object AccountModule {
    @Provides @Singleton
    fun tokenStore(@ApplicationContext context: Context) = TokenStore(context, AuthConfig.TOKEN_ALIAS, AuthConfig.TOKEN_PREFS)

    @Provides @Singleton
    fun googleAuth(@ApplicationContext context: Context) = GoogleAuth(context, BuildConfig.GOOGLE_OAUTH_CLIENT_ID, AuthConfig.GOOGLE_SCOPES)

    @Provides @Singleton
    fun microsoftAuth(@ApplicationContext context: Context) = MicrosoftAuth(context, BuildConfig.MICROSOFT_OAUTH_CLIENT_ID, AuthConfig.MICROSOFT_SCOPES, AuthConfig.MICROSOFT_REDIRECT)

    @Provides @Singleton
    fun icsUrlProvider(client: OkHttpClient, @IoDispatcher io: CoroutineDispatcher) = IcsUrlProvider(client, io)

    @Provides @Singleton
    fun accountPhotos(@ApplicationContext context: Context, client: OkHttpClient, tokens: TokenStore, google: GoogleAuth, microsoft: MicrosoftAuth) =
        AccountPhotos(context, client) { key, provider ->
            TokenProvider(tokens).accessToken(AccountTokens.key(key.toLong())) {
                if (provider == PhotoProvider.GOOGLE) google.freshAccessToken(it) else microsoft.freshAccessToken(it)
            }
        }

    @Provides @Singleton
    fun accountSync(
        db: CelanderDatabase,
        client: OkHttpClient,
        tokens: TokenStore,
        google: GoogleAuth,
        microsoft: MicrosoftAuth,
        ics: IcsUrlProvider,
        birthdays: BirthdayPrefs,
        origins: com.celander.app.intake.ImportNotes,
        @IoDispatcher io: CoroutineDispatcher,
    ): AccountSync = AccountSync(
        db, db.accountDao(), db.calendarDao(), db.eventDao(), db.exceptionDao(),
        providers = AccountTokens(tokens, google, microsoft).let { accountTokens ->
            mapOf(
                AccountType.GOOGLE to GoogleCalendarProvider(GoogleCalendarApi(client, io), accountTokens, birthdays = birthdays, people = com.celander.app.account.google.PeopleApi(client, io)),
                AccountType.MICROSOFT to MicrosoftCalendarProvider(GraphCalendarApi(client, io), accountTokens),
                AccountType.ICS_URL to ics,
            )
        },
        origins = origins,
    )
}

@Module
@InstallIn(SingletonComponent::class)
abstract class AccountBindings {
    @dagger.Binds
    abstract fun scheduler(impl: WorkManagerAccountSyncScheduler): AccountSyncScheduler

    @dagger.Binds
    abstract fun accountsReset(impl: AccountRepository): AccountsReset
}
