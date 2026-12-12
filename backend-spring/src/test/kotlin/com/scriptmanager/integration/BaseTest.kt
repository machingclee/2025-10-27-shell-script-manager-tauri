package com.scriptmanager.integration

import com.scriptmanager.boundedcontext.history.service.SessionHistory
import com.scriptmanager.config.TestcontainersConfiguration
import com.scriptmanager.repository.EventRepository
import org.junit.jupiter.api.BeforeEach
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import
import org.springframework.test.context.ActiveProfiles


@SpringBootTest
@ActiveProfiles("test")
@Import(TestcontainersConfiguration::class)
class BaseTest(
    private val eventRepository: EventRepository
) {
    /**
     * The undo/redo stack is process-wide, not per-request. An undelivered step
     * from one case would make the next case's `Cmd+Z` undo the wrong thing.
     */
    @Autowired
    private lateinit var sessionHistory: SessionHistory

    /**
     * Truncates the event table before each test to ensure clean state.
     * This runs automatically for all tests that extend this class.
     */
    @BeforeEach
    fun truncateEventsBeforeEachTest() {
        println("🧹 [BaseIntegrationTest] Truncating events table before test...")
        eventRepository.deleteAll()
        sessionHistory.clear()
        println("   ✓ Events table cleared, session undo/redo stack cleared")
    }
}
