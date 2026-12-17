package com.vpspilot.data.net

import com.vpspilot.core.model.TestTarget

/**
 * 默认测试站点清单。
 *
 * 需求列出的 25 个站点，按分类组织。
 *
 * 选址原则（需求要求）：
 * - 公开、轻量、适合低频访问的 HTTPS 地址
 * - 不进行自动登录、不提交凭据、不绕过任何访问限制
 */
object DefaultTargets {

    val all: List<TestTarget> = listOf(
        // ── AI 服务 ──
        TestTarget("ChatGPT", "https://chatgpt.com/", "AI"),
        TestTarget("OpenAI", "https://openai.com/", "AI"),
        TestTarget("Gemini", "https://gemini.google.com/", "AI"),
        TestTarget("Claude", "https://claude.ai/", "AI"),
        TestTarget("Google AI Studio", "https://aistudio.google.com/", "AI"),
        TestTarget("Perplexity", "https://www.perplexity.ai/", "AI"),
        TestTarget("Grok", "https://grok.com/", "AI"),

        // ── Google 服务 ──
        TestTarget("Google", "https://www.google.com/", "Google"),
        TestTarget("YouTube", "https://www.youtube.com/", "Google"),
        TestTarget("Gmail", "https://mail.google.com/", "Google"),
        TestTarget("Google Drive", "https://drive.google.com/", "Google"),
        TestTarget("Google Play", "https://play.google.com/", "Google"),

        // ── 开发服务 ──
        TestTarget("GitHub", "https://github.com/", "开发"),
        TestTarget("GitLab", "https://gitlab.com/", "开发"),
        TestTarget("Docker Hub", "https://hub.docker.com/", "开发"),
        TestTarget("Stack Overflow", "https://stackoverflow.com/", "开发"),

        // ── 社交 ──
        TestTarget("X", "https://x.com/", "社交"),
        TestTarget("Reddit", "https://www.reddit.com/", "社交"),
        TestTarget("Instagram", "https://www.instagram.com/", "社交"),
        TestTarget("Facebook", "https://www.facebook.com/", "社交"),
        TestTarget("Telegram Web", "https://web.telegram.org/", "社交"),

        // ── 流媒体 ──
        TestTarget("Netflix", "https://www.netflix.com/", "流媒体"),
        TestTarget("Disney+", "https://www.disneyplus.com/", "流媒体"),
        TestTarget("Spotify", "https://www.spotify.com/", "流媒体"),
        TestTarget("Twitch", "https://www.twitch.tv/", "流媒体"),

        // ── 基础网络 ──
        TestTarget("Cloudflare", "https://www.cloudflare.com/", "基础网络"),
        TestTarget("Microsoft", "https://www.microsoft.com/", "基础网络"),
        TestTarget("Apple", "https://www.apple.com/", "基础网络"),
        TestTarget("Amazon", "https://www.amazon.com/", "基础网络"),
        TestTarget("Wikipedia", "https://www.wikipedia.org/", "基础网络")
    )

    /** 按分类分组 */
    fun byCategory(): Map<String, List<TestTarget>> = all.groupBy { it.category }

    /** 默认启用的站点数 */
    val defaultCount: Int get() = all.size
}
