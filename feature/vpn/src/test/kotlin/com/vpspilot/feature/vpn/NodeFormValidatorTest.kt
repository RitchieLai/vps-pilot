package com.vpspilot.feature.vpn

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 节点表单校验器单元测试。
 */
class NodeFormValidatorTest {
    @Test fun preserveMissingImportedShortIdOnly() {
        val imported = vless().copy(editingId = 12L, originalEmptyShortId = true, realityShortId = "", flow = "")
        assertTrue(NodeFormValidator.validate(imported.copy(name = "Renamed")).isEmpty())
        assertTrue("realityShortId" in NodeFormValidator.validate(imported.copy(realityShortId = "xyz")))
        assertTrue("realityShortId" in NodeFormValidator.validate(imported.copy(originalEmptyShortId = false)))
    }


    private fun vless() = NodeForm(
        name = "香港-VLESS",
        protocol = NodeProtocolUi.VLESS,
        server = "192.0.2.10",
        port = "443",
        credential = "11111111-2222-4333-8444-555555555555",
        security = NodeSecurityUi.REALITY,
        sni = "www.microsoft.com",
        realityPublicKey = "TEST_PUBLIC_KEY_0000000000000000000000000000",
        realityShortId = "0123456789abcdef"
    )

    @Test
    fun `合法 VLESS 表单通过`() {
        assertTrue(NodeFormValidator.validate(vless()).isEmpty())
    }

    @Test
    fun `名称为空被拒`() {
        assertTrue(NodeFormValidator.validate(vless().copy(name = "")).containsKey("name"))
    }

    @Test
    fun `地址为空被拒`() {
        assertTrue(NodeFormValidator.validate(vless().copy(server = "")).containsKey("server"))
    }

    @Test
    fun `端口非法被拒`() {
        assertTrue(NodeFormValidator.validate(vless().copy(port = "abc")).containsKey("port"))
        assertTrue(NodeFormValidator.validate(vless().copy(port = "0")).containsKey("port"))
    }

    @Test
    fun `UUID 非法被拒`() {
        assertTrue(NodeFormValidator.validate(vless().copy(credential = "not-a-uuid"))
            .containsKey("credential"))
    }

    @Test
    fun `UUID 校验规则正确`() {
        assertTrue(NodeFormValidator.isUuid("11111111-2222-4333-8444-555555555555"))
        assertFalse(NodeFormValidator.isUuid("11111111-2222-4333-8444"))
        assertFalse(NodeFormValidator.isUuid(""))
        assertFalse(NodeFormValidator.isUuid("gggggggg-2222-4333-8444-555555555555"))
    }

    @Test
    fun `REALITY 缺 SNI 被拒`() {
        assertTrue(NodeFormValidator.validate(vless().copy(sni = "")).containsKey("sni"))
    }

    @Test
    fun `REALITY 缺公钥被拒`() {
        assertTrue(NodeFormValidator.validate(vless().copy(realityPublicKey = ""))
            .containsKey("realityPublicKey"))
    }

    @Test
    fun `REALITY 缺 shortId 被拒`() {
        assertTrue(NodeFormValidator.validate(vless().copy(realityShortId = ""))
            .containsKey("realityShortId"))
    }

    @Test
    fun `TLS 不需要 REALITY 字段`() {
        val f = vless().copy(
            security = NodeSecurityUi.TLS,
            sni = "example.com",
            realityPublicKey = "",
            realityShortId = ""
        )
        assertTrue(NodeFormValidator.validate(f).isEmpty())
    }

    @Test
    fun `Hysteria2 不需要 UUID 格式校验`() {
        val f = NodeForm(
            name = "香港-HY2",
            protocol = NodeProtocolUi.HYSTERIA2,
            server = "192.0.2.10",
            port = "443",
            credential = "any-password-string",
            security = NodeSecurityUi.TLS
        )
        val e = NodeFormValidator.validate(f)
        assertFalse(e.containsKey("credential"))
    }

    @Test
    fun `Hysteria2 空密码被拒`() {
        val f = NodeForm(
            name = "HY2",
            protocol = NodeProtocolUi.HYSTERIA2,
            server = "192.0.2.10",
            port = "443",
            credential = ""
        )
        assertTrue(NodeFormValidator.validate(f).containsKey("credential"))
    }
}
