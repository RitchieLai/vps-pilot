package com.vpspilot.core.model

/**
 * 测试目标站点。
 *
 * 用户可自行添加、删除、编辑；内置项标记 [builtin] = true（不可删，可禁用）。
 */
data class TestTarget(
    val name: String,
    val url: String,
    val category: String = "其他",
    val enabled: Boolean = true,
    val builtin: Boolean = false
)

