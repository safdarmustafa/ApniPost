package com.example.apnipost.core.startup

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Single entry point for application startup orchestration.
 *
 * - Registers [StartupTask]s
 * - Runs CRITICAL → IMPORTANT → BACKGROUND (BACKGROUND skipped here; see
 *   [BackgroundStartupManager])
 * - Runs tasks in parallel within the same priority
 * - Returns [StartupResult]
 * - Prevents duplicate initialization in one process launch
 * - No UI, navigation, or Compose
 *
 * Feature modules register their own tasks; this object never hardcodes them.
 */
object AppInitializer {

    @Volatile
    var isCompleted: Boolean = false
        private set

    /**
     * When true, HomeViewModel should skip a duplicate cold fetch after a
     * successful startup. Consumed once.
     */
    @Volatile
    private var suppressNextHomeNetworkFetch: Boolean = false

    private val mutex = Mutex()
    private val registeredTasks = CopyOnWriteArrayList<StartupTask>()

    fun register(task: StartupTask) {
        registeredTasks += task
    }

    fun register(tasks: Collection<StartupTask>) {
        registeredTasks.addAll(tasks)
    }

    fun consumeSuppressHomeNetworkFetch(): Boolean {
        if (!suppressNextHomeNetworkFetch) return false
        suppressNextHomeNetworkFetch = false
        return true
    }

    /**
     * Executes registered startup tasks.
     *
     * Only [StartupPriority.CRITICAL] and [StartupPriority.IMPORTANT] run here.
     * [StartupPriority.BACKGROUND] tasks are left for [BackgroundStartupManager].
     */
    suspend fun initialize(): StartupResult = mutex.withLock {
        if (isCompleted) {
            suppressNextHomeNetworkFetch = true
            return@withLock StartupResult.Success
        }

        val snapshot = registeredTasks.toList()
        val critical = snapshot.filter { it.priority == StartupPriority.CRITICAL }
        val important = snapshot.filter { it.priority == StartupPriority.IMPORTANT }

        val criticalResult = executeParallel(critical)
        if (criticalResult is StartupResult.Failure) {
            return@withLock criticalResult
        }

        val importantResult = executeParallel(important)
        if (importantResult is StartupResult.Failure) {
            return@withLock importantResult
        }

        isCompleted = true
        suppressNextHomeNetworkFetch = true
        StartupResult.Success
    }

    /**
     * Compatibility bridge for current Splash (`Result<Unit>`).
     * Prefer [initialize] for new call sites.
     */
    suspend fun initializeAsResult(): Result<Unit> {
        return when (val result = initialize()) {
            StartupResult.Success -> Result.success(Unit)
            is StartupResult.Failure -> Result.failure(
                result.cause ?: IllegalStateException(result.reason),
            )
        }
    }

    private suspend fun executeParallel(tasks: List<StartupTask>): StartupResult {
        if (tasks.isEmpty()) return StartupResult.Success

        return coroutineScope {
            val outcomes = tasks.map { task ->
                async {
                    runCatching { task.execute() }.fold(
                        onSuccess = { it },
                        onFailure = { error ->
                            StartupResult.Failure(
                                reason = error.message ?: "Startup task failed",
                                cause = error,
                            )
                        },
                    )
                }
            }.awaitAll()

            outcomes.firstOrNull { it is StartupResult.Failure }
                ?: StartupResult.Success
        }
    }
}
