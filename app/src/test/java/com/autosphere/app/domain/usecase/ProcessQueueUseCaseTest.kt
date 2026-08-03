package com.autosphere.app.domain.usecase

import com.autosphere.app.background.notification.AutoSphereNotifier
import com.autosphere.app.core.common.AppResult
import com.autosphere.app.data.repository.AiProviderResolver
import com.autosphere.app.domain.model.AutomationConfig
import com.autosphere.app.domain.model.PostingWindow
import com.autosphere.app.domain.model.ResolvedAccountConfig
import com.autosphere.app.domain.model.SocialAccount
import com.autosphere.app.domain.model.SocialPlatform
import com.autosphere.app.domain.repository.ConfigRepository
import com.autosphere.app.domain.repository.PostHistoryRepository
import com.autosphere.app.domain.repository.PromptRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Instant
import java.time.LocalTime

/**
 * Covers the posting-window gate, which is what made "Run now" a silent no-op:
 * the manual pass ran the same code as the scheduled one and skipped every
 * account whenever the user pressed the button outside their own schedule.
 */
class ProcessQueueUseCaseTest {

    private val prompts: PromptRepository = mockk(relaxed = true)
    private val accounts = mockk<com.autosphere.app.domain.repository.AccountRepository>(relaxed = true)
    private val configRepository: ConfigRepository = mockk(relaxed = true)
    private val history: PostHistoryRepository = mockk(relaxed = true)
    private val providerResolver: AiProviderResolver = mockk(relaxed = true)
    private val generateContent: GenerateContentUseCase = mockk(relaxed = true)
    private val publishDraft: PublishDraftUseCase = mockk(relaxed = true)
    private val notifier: AutoSphereNotifier = mockk(relaxed = true)

    private lateinit var useCase: ProcessQueueUseCase

    private val account = SocialAccount(
        id = "acc-1",
        platform = SocialPlatform.INSTAGRAM,
        profileName = "anime_feed",
        oauthTokenKey = SocialAccount.tokenKeyFor("acc-1"),
        remoteUserId = "ig-1",
        // No expiry: an expired token short-circuits before the window check and
        // would mask what this test is about.
        tokenExpiresAt = null,
    )

    @Before
    fun setUp() {
        useCase = ProcessQueueUseCase(
            prompts = prompts,
            accounts = accounts,
            configRepository = configRepository,
            history = history,
            providerResolver = providerResolver,
            generateContent = generateContent,
            publishDraft = publishDraft,
            notifier = notifier,
        )

        coEvery { prompts.recoverStaleInFlight() } returns AppResult.Success(0)
        coEvery { history.countPublishedSince(any()) } returns 0
        coEvery { prompts.getDuePromptsForAccount(any(), any(), any()) } returns emptyList()
    }

    /**
     * Builds a config whose window is closed *right now*, whatever the wall
     * clock says when the suite runs — a fixed window would pass or fail
     * depending on the time of day the test executes.
     */
    private fun configWithClosedWindow(): AutomationConfig {
        val nowHour = LocalTime.now().hour
        val start = (nowHour + 2) % 24
        val end = (nowHour + 4) % 24
        return AutomationConfig(postingWindow = PostingWindow.ofHours(start, end))
    }

    private fun stubSingleAccount(config: AutomationConfig) {
        coEvery { configRepository.resolveForAllActive() } returns listOf(
            ResolvedAccountConfig(account = account, config = config, isCustom = false),
        )
    }

    @Test
    fun `scheduled pass skips an account outside its posting window`() = runTest {
        stubSingleAccount(configWithClosedWindow())

        val summary = useCase(now = Instant.now(), manual = false)

        assertTrue(
            "expected a posting-window skip reason, got ${summary.skipReasons}",
            summary.skipReasons.any { it.contains("outside the posting window") },
        )
        // The decisive assertion: it never even looked for work to do.
        coVerify(exactly = 0) { prompts.getDuePromptsForAccount(any(), any(), any()) }
    }

    @Test
    fun `manual pass ignores the posting window and looks for due work`() = runTest {
        stubSingleAccount(configWithClosedWindow())

        val summary = useCase(now = Instant.now(), manual = true)

        assertTrue(
            "manual run should not report a window skip, got ${summary.skipReasons}",
            summary.skipReasons.none { it.contains("outside the posting window") },
        )
        coVerify(exactly = 1) { prompts.getDuePromptsForAccount(account.id, any(), any()) }
    }

    @Test
    fun `manual pass still respects the daily post limit`() = runTest {
        val config = configWithClosedWindow().copy(dailyPostLimit = 3)
        stubSingleAccount(config)
        coEvery { history.countPublishedSince(any()) } returns 3

        val summary = useCase(now = Instant.now(), manual = true)

        assertTrue(
            "expected a daily-limit skip reason, got ${summary.skipReasons}",
            summary.skipReasons.any { it.contains("daily post limit") },
        )
        coVerify(exactly = 0) { prompts.getDuePromptsForAccount(any(), any(), any()) }
    }

    @Test
    fun `a pass with no accounts explains itself instead of failing silently`() = runTest {
        coEvery { configRepository.resolveForAllActive() } returns emptyList()

        val summary = useCase(now = Instant.now(), manual = true)

        assertEquals(0, summary.accountsProcessed)
        assertTrue(summary.skipReasons.any { it.contains("No connected accounts") })
        assertEquals("No connected accounts. Connect one to start automating.", summary.describe())
    }

    @Test
    fun `a manual pass that finds nothing due says so`() = runTest {
        stubSingleAccount(configWithClosedWindow())

        val summary = useCase(now = Instant.now(), manual = true)

        assertTrue(summary.describe().contains("nothing in the queue is due yet"))
    }
}
