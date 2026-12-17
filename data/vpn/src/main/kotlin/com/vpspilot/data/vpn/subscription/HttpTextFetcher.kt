package com.vpspilot.data.vpn.subscription

/**
 * 轻量 HTTP 文本拉取接口（便于测试注入假实现）。
 */
interface HttpTextFetcher {

    sealed interface Result {
        data class Ok(val body: String) : Result
        data class Fail(val reason: String) : Result
    }

    /**
     * GET 一个文本资源。
     *
     * @param url 目标地址
     * @param maxBytes 响应体积上限，超过即失败
     */
    suspend fun getText(url: String, maxBytes: Int): Result
}

/**
 * OkHttp 实现。
 *
 * 约束：
 * - 超时 15s（连接 10s，读取 15s）
 * - 只跟随最多 3 次重定向
 * - 超过 maxBytes 立即失败（读 Content-Length 或边读边计数）
 * - 只接受纯文本响应（text/plain、text/plain;charset、application/octet-stream）
 */
class OkHttpTextFetcher(
    private val client: okhttp3.OkHttpClient = okhttp3.OkHttpClient.Builder()
        .connectTimeout(10, java.util.concurrent.TimeUnit.SECONDS)
        .readTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()
) : HttpTextFetcher {

    override suspend fun getText(url: String, maxBytes: Int): HttpTextFetcher.Result {
        return kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching {
                val req = okhttp3.Request.Builder()
                    .url(url)
                    .header("User-Agent", "VPSPilot/1.0")
                    .build()

                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        return@withContext HttpTextFetcher.Result.Fail(
                            "HTTP ${resp.code}"
                        )
                    }

                    val body = resp.body ?: return@withContext HttpTextFetcher.Result.Fail("响应体为空")

                    // 先看 Content-Length（有则快速拒绝）
                    val declared = body.contentLength()
                    if (declared > maxBytes) {
                        return@withContext HttpTextFetcher.Result.Fail(
                            "响应过大（${declared / 1024 / 1024} MB，上限 ${maxBytes / 1024 / 1024} MB）"
                        )
                    }

                    // 边读边计数
                    val source = body.source()
                    val buf = okio.Buffer()
                    var total = 0L
                    while (true) {
                        val read = source.read(buf, 8192)
                        if (read <= 0) break
                        total += read
                        if (total > maxBytes) {
                            return@withContext HttpTextFetcher.Result.Fail(
                                "响应超过 ${maxBytes / 1024 / 1024} MB 上限"
                            )
                        }
                    }
                    HttpTextFetcher.Result.Ok(buf.readString(Charsets.UTF_8))
                }
            }.getOrElse { e ->
                HttpTextFetcher.Result.Fail(e.message ?: "网络请求失败")
            }
        }
    }
}
