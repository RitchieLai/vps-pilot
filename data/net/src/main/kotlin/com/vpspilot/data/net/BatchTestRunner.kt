package com.vpspilot.data.net

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/**
 * 批量测速的任务描述。
 */
data class BatchTask(
    val targetName: String,
    val targetUrl: String,
    val nodeId: Long? = null,
    val nodeName: String? = null
)

/**
 * 批量测速的进度与结果。
 */
data class BatchProgress(
    val total: Int = 0,
    val completed: Int = 0,
    val succeeded: Int = 0,
    val failed: Int = 0,
    val running: Boolean = false,
    val cancelled: Boolean = false,
    /** 是否因 429 触发退避中 */
    val throttled: Boolean = false
) {
    val percent: Int
        get() = if (total > 0) (completed * 100 / total) else 0
}

/**
 * 批量测速调度器。
 *
 * 需求要求：
 * - 默认并发数为 3，可配置
 * - 支持暂停 / 取消
 * - 支持进度
 * - **对单一网站限制请求频率**
 * - **收到 429 时停止或退避**
 * - 避免不必要的流量消耗
 */
class BatchTestRunner(
    private val tester: WebsiteTester,
    private val concurrency: Int = 3,
    /** 同一站点的最小请求间隔（毫秒），避免打爆目标站 */
    private val perSiteIntervalMs: Long = 1_500L,
    /** 收到 429 后的退避时间 */
    private val throttleBackoffMs: Long = 10_000L,
    private val sleep: suspend (Long) -> Unit = { kotlinx.coroutines.delay(it) }
) {

    private val _progress = MutableStateFlow(BatchProgress())
    val progress: StateFlow<BatchProgress> = _progress.asStateFlow()

    @Volatile
    private var cancelRequested = false

    @Volatile
    private var paused = false

    /** 每个站点上一次请求的时间戳（用于限频） */
    private val lastRequestAt = java.util.concurrent.ConcurrentHashMap<String, Long>()

    /** 重试计数 */
    private val retriesUsed = java.util.concurrent.ConcurrentHashMap<String, Int>()

    private val maxRetries = 2

    fun requestCancel() { cancelRequested = true }
    fun requestPause() { paused = true }
    fun requestResume() { paused = false }

    /**
     * 执行一批任务。
     *
     * @param tasks 任务列表
     * @param onResult 每条结果回调
     */
    suspend fun run(
        tasks: List<BatchTask>,
        onResult: (BatchTask, com.vpspilot.core.model.TestResult) -> Unit
    ) = coroutineScope {
        cancelRequested = false
        _progress.value = BatchProgress(total = tasks.size, running = true)

        val semaphore = Semaphore(concurrency)

        val jobs = tasks.map { task ->
            async {
                semaphore.withPermit {
                    if (cancelRequested) return@withPermit

                    // 等待暂停解除
                    while (paused && !cancelRequested) sleep(500)

                    // 同站点限频
                    throttlePerSite(task.targetUrl)

                    if (cancelRequested) return@withPermit

                    var result = tester.test(
                        url = task.targetUrl,
                        name = task.targetName,
                        mode = com.vpspilot.core.model.TestMode.VIA_NODE,
                        nodeId = task.nodeId,
                        protocol = null
                    )

                    // 429 退避重试
                    var attempt = retriesUsed.getOrDefault(task.targetUrl, 0)
                    while (result.statusCode == 429 && attempt < maxRetries && !cancelRequested) {
                        _progress.value = _progress.value.copy(throttled = true)
                        sleep(throttleBackoffMs)
                        attempt++
                        retriesUsed[task.targetUrl] = attempt
                        throttlePerSite(task.targetUrl)
                        result = tester.test(
                            url = task.targetUrl,
                            name = task.targetName,
                            mode = com.vpspilot.core.model.TestMode.VIA_NODE,
                            nodeId = task.nodeId
                        )
                    }
                    _progress.value = _progress.value.copy(throttled = false)

                    onResult(task, result)

                    _progress.value = _progress.value.let { p ->
                        p.copy(
                            completed = p.completed + 1,
                            succeeded = p.succeeded + if (result.success) 1 else 0,
                            failed = p.failed + if (result.success) 0 else 1
                        )
                    }
                }
            }
        }

        jobs.awaitAll()

        _progress.value = _progress.value.copy(
            running = false,
            cancelled = cancelRequested
        )
    }

    /**
     * 同一站点限频：距上次请求不足 interval 则等待。
     */
    private suspend fun throttlePerSite(url: String) {
        val host = runCatching { java.net.URI(url).host }.getOrNull() ?: url
        val last = lastRequestAt[host]
        if (last != null) {
            val elapsed = System.currentTimeMillis() - last
            if (elapsed < perSiteIntervalMs) {
                sleep(perSiteIntervalMs - elapsed)
            }
        }
        lastRequestAt[host] = System.currentTimeMillis()
    }
}
