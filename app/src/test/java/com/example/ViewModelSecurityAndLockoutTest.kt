package com.example

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.preferences.SettingsStore
import com.example.data.preferences.UserSettings
import com.example.data.repository.IronWillRepository
import com.example.security.JournalCryptoManager
import com.example.security.KeyStoreKeyProvider
import com.example.ui.IronWillViewModel
import com.example.ui.PinCheckOutcome
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ViewModelSecurityAndLockoutTest {

    private class InMemoryAesKeyProvider : KeyStoreKeyProvider {
        private val key: SecretKey = KeyGenerator.getInstance("AES").apply {
            init(256)
        }.generateKey()

        override fun getOrCreateKey(): SecretKey = key
    }

    private class FailingKeyProvider : KeyStoreKeyProvider {
        override fun getOrCreateKey(): SecretKey {
            throw IllegalStateException("Keystore unavailable")
        }
    }

    private class InMemorySettingsStore(initial: UserSettings = UserSettings()) : SettingsStore {
        private val state = MutableStateFlow(initial)
        override val userSettings: Flow<UserSettings> = state
        override suspend fun getSnapshot(): UserSettings = state.value

        override suspend fun ensureInitialized(defaultNowMillis: Long) {
            if (state.value.streakStartTimestampMillis == 0L) {
                state.value = state.value.copy(streakStartTimestampMillis = defaultNowMillis)
            }
        }

        override suspend fun setStreakStartTimestamp(timestampMillis: Long) {
            state.value = state.value.copy(streakStartTimestampMillis = timestampMillis)
        }

        override suspend fun updateBestStreakIfGreater(durationMillis: Long) {
            if (durationMillis > state.value.bestStreakMillis) {
                state.value = state.value.copy(bestStreakMillis = durationMillis)
            }
        }

        override suspend fun recordReset(newStartTimestampMillis: Long, previousDurationMillis: Long) {
            state.value = state.value.copy(
                streakStartTimestampMillis = newStartTimestampMillis,
                bestStreakMillis = maxOf(state.value.bestStreakMillis, previousDurationMillis),
                totalRelapses = state.value.totalRelapses + 1,
                goalNotifiedDays = 0
            )
        }

        override suspend fun setTheme(themeId: String) {
            state.value = state.value.copy(selectedThemeId = themeId)
        }

        override suspend fun setCustomQuote(quote: String) {
            state.value = state.value.copy(customQuote = quote)
        }

        override suspend fun setBadge(label: String, iconId: String) {
            state.value = state.value.copy(badgeLabel = label, badgeIconId = iconId)
        }

        override suspend fun setActiveGoal(days: Int, milestoneTitle: String?) {
            state.value = state.value.copy(
                activeGoalDays = days,
                personalMilestoneTitle = milestoneTitle ?: state.value.personalMilestoneTitle
            )
        }

        override suspend fun setPersonalMilestoneTitle(title: String) {
            state.value = state.value.copy(personalMilestoneTitle = title)
        }

        override suspend fun setReminder(enabled: Boolean, hour: Int, minute: Int) {
            state.value = state.value.copy(reminderEnabled = enabled, reminderHour = hour, reminderMinute = minute)
        }

        override suspend fun addUnlockedAchievements(ids: Set<String>) {
            state.value = state.value.copy(unlockedAchievementIds = state.value.unlockedAchievementIds + ids)
        }

        override suspend fun markGoalNotified(days: Int) {
            state.value = state.value.copy(goalNotifiedDays = days)
        }

        override suspend fun setJournalLock(enabled: Boolean, encryptedPinPayload: String?) {
            state.value = state.value.copy(
                journalLockEnabled = enabled,
                journalPinEncrypted = encryptedPinPayload ?: state.value.journalPinEncrypted
            )
        }

        override suspend fun setJournalBiometricEnabled(enabled: Boolean) {
            state.value = state.value.copy(journalBiometricEnabled = enabled)
        }

        override suspend fun setJournalLockTimeoutMinutes(minutes: Int) {
            state.value = state.value.copy(journalLockTimeoutMinutes = minutes)
        }

        override suspend fun setPinLockoutState(
            failedAttempts: Int,
            lockoutStage: Int,
            lockoutUntilElapsedMillis: Long,
            lockoutSetAtElapsedMillis: Long,
            lockoutBootCount: Int
        ) {
            state.value = state.value.copy(
                pinFailedAttempts = failedAttempts,
                pinLockoutStage = lockoutStage,
                pinLockoutUntilElapsedMillis = lockoutUntilElapsedMillis,
                pinLockoutSetAtElapsedMillis = lockoutSetAtElapsedMillis,
                pinLockoutBootCount = lockoutBootCount
            )
        }

        override suspend fun clearPinLockoutState() {
            setPinLockoutState(0, 0, 0L, 0L, -1)
        }

        override suspend fun restoreSettings(settings: UserSettings) {
            state.value = settings
        }

        override suspend fun resetAll(nowMillis: Long) {
            state.value = UserSettings(streakStartTimestampMillis = nowMillis)
        }
    }

    private lateinit var database: AppDatabase
    private lateinit var application: Application
    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        application = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(application, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        database.close()
        Dispatchers.resetMain()
    }

    private fun createRepository(
        settingsStore: InMemorySettingsStore,
        journalKeyProvider: KeyStoreKeyProvider = InMemoryAesKeyProvider()
    ): IronWillRepository {
        return IronWillRepository(
            streakRecordDao = database.streakRecordDao(),
            journalDao = database.journalDao(),
            goalDao = database.goalDao(),
            dailyScoreDao = database.dailyScoreDao(),
            preferences = settingsStore,
            journalCrypto = JournalCryptoManager(journalKeyProvider)
        )
    }

    @Test
    fun pinLockout_escalatesThroughStagesPersistsAcrossViewModelRecreationAndClearsOnReboot() = runTest {
        var elapsedNow = 10_000L
        var bootCount = 7
        val pinKeyProvider = InMemoryAesKeyProvider()
        val settingsStore = InMemorySettingsStore(
            UserSettings(
                streakStartTimestampMillis = 1_700_000_000_000L,
                journalLockEnabled = true
            )
        )
        val repository = createRepository(settingsStore)
        var vm = IronWillViewModel(
            application = application,
            repository = repository,
            elapsedRealtimeProvider = { elapsedNow },
            bootCountProvider = { bootCount },
            pinKeyProvider = pinKeyProvider
        )
        vm.enableJournalLockWithPin("4829")

        // Stage 1: 5 wrong attempts -> 30s lockout
        repeat(4) { attempt ->
            val outcome = vm.verifyAndUnlockJournalPinDetailed("0000")
            assertEquals(PinCheckOutcome.WrongPin(4 - attempt, 0), outcome)
        }
        val stage1 = vm.verifyAndUnlockJournalPinDetailed("0000")
        assertEquals(PinCheckOutcome.LockedOut(30), stage1)

        // Survives ViewModel recreation (process death)
        vm = IronWillViewModel(
            application = application,
            repository = repository,
            elapsedRealtimeProvider = { elapsedNow + 10_000L },
            bootCountProvider = { bootCount },
            pinKeyProvider = pinKeyProvider
        )
        val persistedStage1 = vm.verifyAndUnlockJournalPinDetailed("4829")
        assertEquals(PinCheckOutcome.LockedOut(20), persistedStage1)

        // Advance past 30s -> Stage 2 (120s)
        elapsedNow += 31_000L
        repeat(4) { vm.verifyAndUnlockJournalPinDetailed("1111") }
        val stage2 = vm.verifyAndUnlockJournalPinDetailed("1111")
        assertEquals(PinCheckOutcome.LockedOut(120), stage2)

        // Advance past 120s -> Stage 3 (600s)
        elapsedNow += 121_000L
        repeat(4) { vm.verifyAndUnlockJournalPinDetailed("2222") }
        val stage3 = vm.verifyAndUnlockJournalPinDetailed("2222")
        assertEquals(PinCheckOutcome.LockedOut(600), stage3)

        // Simulated device reboot clears stale elapsed deadline safely instead of locking forever
        bootCount = 8
        elapsedNow = 500L
        val unlockedAfterReboot = vm.verifyAndUnlockJournalPinDetailed("4829")
        assertEquals(PinCheckOutcome.Unlocked, unlockedAfterReboot)
        assertEquals(0, repository.userSettings.first().pinLockoutStage)
        assertEquals(0, repository.userSettings.first().pinFailedAttempts)
    }

    @Test
    fun pinLockout_clearsOnBiometricUnlockAndDoesNotPenalizeKeystoreUnavailable() = runTest {
        var elapsedNow = 50_000L
        val pinKeyProvider = InMemoryAesKeyProvider()
        val settingsStore = InMemorySettingsStore(
            UserSettings(
                streakStartTimestampMillis = 1_700_000_000_000L,
                journalLockEnabled = true
            )
        )
        val repository = createRepository(settingsStore)
        val workingVm = IronWillViewModel(
            application = application,
            repository = repository,
            elapsedRealtimeProvider = { elapsedNow },
            bootCountProvider = { 1 },
            pinKeyProvider = pinKeyProvider
        )
        workingVm.enableJournalLockWithPin("194827")

        // 3 wrong attempts, then biometric unlock -> clears failed attempts & lockout stage
        repeat(3) { workingVm.verifyAndUnlockJournalPinDetailed("999999") }
        assertEquals(3, repository.userSettings.first().pinFailedAttempts)

        workingVm.markJournalBiometricUnlocked()
        assertEquals(0, repository.userSettings.first().pinFailedAttempts)
        assertEquals(0, repository.userSettings.first().pinLockoutStage)

        // Keystore unavailable must return KeystoreUnavailable without incrementing attempts
        val brokenKeyVm = IronWillViewModel(
            application = application,
            repository = repository,
            elapsedRealtimeProvider = { elapsedNow },
            bootCountProvider = { 1 },
            pinKeyProvider = FailingKeyProvider()
        )
        val outcome = brokenKeyVm.verifyAndUnlockJournalPinDetailed("194827")
        assertEquals(PinCheckOutcome.KeystoreUnavailable, outcome)
        assertEquals(0, repository.userSettings.first().pinFailedAttempts)
    }

    @Test
    fun externalFlowSuppressionAndTimeoutAndForgotPinResetWorkCorrectly() = runTest {
        var elapsedNow = 100_000L
        val pinKeyProvider = InMemoryAesKeyProvider()
        val settingsStore = InMemorySettingsStore(
            UserSettings(
                streakStartTimestampMillis = 1_700_000_000_000L,
                journalLockEnabled = true,
                journalLockTimeoutMinutes = 0,
                selectedThemeId = "midnight_abyss"
            )
        )
        val repository = createRepository(settingsStore)
        val vm = IronWillViewModel(
            application = application,
            repository = repository,
            elapsedRealtimeProvider = { elapsedNow },
            bootCountProvider = { 3 },
            pinKeyProvider = pinKeyProvider
        )
        val collectJob = backgroundScope.launch { vm.uiState.collect {} }

        vm.enableJournalLockWithPin("4829")
        vm.addJournalEntry("Title", "Confidential entry", "Note", "Focused")
        assertTrue(vm.uiState.value.isJournalUnlocked)

        // Config change must NOT lock 0-minute journal
        vm.onAppBackgrounded(isChangingConfig = true)
        vm.onAppForegrounded()
        assertTrue(vm.uiState.value.isJournalUnlocked)

        // External SAF / permission flow suppression must NOT lock on ON_STOP -> ON_START
        vm.markExternalFlowLaunched()
        vm.onAppBackgrounded(isChangingConfig = false)
        vm.onAppForegrounded()
        assertTrue(vm.uiState.value.isJournalUnlocked)

        // Normal backgrounding with 0-min timeout locks immediately
        vm.onAppBackgrounded(isChangingConfig = false)
        assertFalse(vm.uiState.value.isJournalUnlocked)

        // Unlock again and test "Forgot PIN" nuclear journal erase
        assertEquals(PinCheckOutcome.Unlocked, vm.verifyAndUnlockJournalPinDetailed("4829"))
        assertTrue(vm.uiState.value.isJournalUnlocked)

        vm.resetForgottenJournalLock()
        assertFalse(vm.uiState.value.settings.journalLockEnabled)
        assertTrue(vm.uiState.value.journalEntries.isEmpty())
        assertEquals("midnight_abyss", vm.uiState.value.settings.selectedThemeId)

        collectJob.cancel()
    }
}
