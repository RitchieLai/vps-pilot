package com.vpspilot.core.ui.util

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * IpMasking 单元测试。
 */
class IpMaskingTest {

    @Test
    fun `关闭隐私模式时原样返回`() {
        assertEquals("192.0.2.138", IpMasking.mask("192.0.2.138", privacyMode = false))
        assertEquals("example.com", IpMasking.mask("example.com", false))
    }

    @Test
    fun `IPv4 隐藏末段`() {
        assertEquals("192.0.2.***", IpMasking.mask("192.0.2.138", true))
        assertEquals("10.0.0.***", IpMasking.mask("10.0.0.1", true))
    }

    @Test
    fun `域名隐藏中间段`() {
        assertEquals("sub.***.com", IpMasking.mask("sub.example.com", true))
        assertEquals("***.com", IpMasking.mask("example.com", true))
    }

    @Test
    fun `IPv6 压缩形式隐藏`() {
        assertEquals("2001:db8::***", IpMasking.mask("2001:db8::1", true))
    }
    @Test
    fun `IPv6 完整形式隐藏末段`() {
        assertEquals("2001:db8:0:0:0:0:0:***", IpMasking.mask("2001:db8:0:0:0:0:0:1", true))
    }

    @Test
    fun `空串返回空串`() {
        assertEquals("", IpMasking.mask("", true))
    }

    @Test
    fun `host port 形式脱敏保留端口`() {
        assertEquals("192.0.2.***:22", IpMasking.maskHostPort("192.0.2.138:22", true))
        assertEquals("192.0.2.138:22", IpMasking.maskHostPort("192.0.2.138:22", false))
    }

    @Test
    fun `单段非标准输入打码`() {
        assertEquals("***", IpMasking.mask("localhost", true))
    }
}
