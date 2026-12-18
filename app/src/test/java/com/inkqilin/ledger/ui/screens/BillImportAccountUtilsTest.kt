package com.inkqilin.ledger.ui.screens

import com.inkqilin.ledger.data.ALIPAY_WALLET_EXPORT_KEY
import com.inkqilin.ledger.data.BankAccount
import com.inkqilin.ledger.data.ImportSource
import com.inkqilin.ledger.data.WECHAT_WALLET_EXPORT_KEY
import com.inkqilin.ledger.data.defaultWalletAccountFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 导入预览的支付账户解析回归：默认钱包去重、缺失时保留、改名后显示真实账户。 */
class BillImportAccountUtilsTest {

    @Test
    fun defaultWalletAccountMapsSourceToSeededWallet() {
        val wechat = defaultWalletAccountFor(ImportSource.WECHAT)
        assertEquals(WECHAT_WALLET_EXPORT_KEY, wechat.exportKey)
        assertEquals("微信余额", wechat.name)
        assertEquals("微信", wechat.bankName)
        assertEquals("CNY", wechat.currency)
        assertEquals(0.0, wechat.openingBalance, 0.0)

        val alipay = defaultWalletAccountFor(ImportSource.ALIPAY)
        assertEquals(ALIPAY_WALLET_EXPORT_KEY, alipay.exportKey)
        assertEquals("支付宝余额", alipay.name)
        assertEquals("支付宝", alipay.bankName)
        assertEquals("CNY", alipay.currency)
    }

    @Test
    fun previewResolvesParsedWalletToExistingAccountEvenWhenRenamed() {
        val parsed = defaultWalletAccountFor(ImportSource.WECHAT)
        val renamed = BankAccount(
            id = 7, name = "微信钱包", bankName = "微信", currency = "CNY",
            openingBalance = 100.0, exportKey = WECHAT_WALLET_EXPORT_KEY,
        )
        val usd = BankAccount(id = 8, name = "美元卡", bankName = "银行", currency = "USD", openingBalance = 10.0)
        val accounts = listOf(renamed, usd)

        assertEquals(renamed, resolvePreviewAccount(parsed, accounts))
        assertEquals(renamed, previewAccountChoices(parsed, accounts, "CNY").single())
        assertEquals("微信 · 微信钱包", billAccountDisplayName(resolvePreviewAccount(parsed, accounts)!!))
    }

    @Test
    fun previewKeepsParsedWalletAvailableWhenItIsNotInDatabaseYet() {
        val parsed = defaultWalletAccountFor(ImportSource.ALIPAY)
        val card = BankAccount(
            id = 8, name = "储蓄卡", bankName = "建设银行", lastFour = "1811",
            currency = "CNY", openingBalance = 0.0,
        )
        val usd = BankAccount(id = 9, name = "美元卡", bankName = "银行", currency = "USD", openingBalance = 0.0)

        val choices = previewAccountChoices(parsed, listOf(card, usd), "CNY")

        assertEquals(listOf(card.exportKey, parsed.exportKey), choices.map { it.exportKey })
        assertEquals(parsed, resolvePreviewAccount(parsed, listOf(card, usd)))
    }

    @Test
    fun previewDoesNotDuplicateExistingDefaultWalletAndHandlesUnlinkedBills() {
        val parsed = defaultWalletAccountFor(ImportSource.ALIPAY)
        val existing = parsed.copy(id = 3, openingBalance = 50.0)
        val choices = previewAccountChoices(parsed, listOf(existing), "CNY")

        assertEquals(1, choices.size)
        assertEquals(existing, choices.single())
        assertTrue(sameImportAccount(parsed, existing))
        assertTrue(sameImportAccount(null, null))
        assertTrue(!sameImportAccount(null, existing))
        assertNull(resolvePreviewAccount(null, listOf(existing)))
        assertEquals(listOf(existing), previewAccountChoices(null, listOf(existing), "CNY"))
    }

    @Test
    fun accountDisplayNameIncludesBankNameAndLastFour() {
        val card = BankAccount(
            id = 1, name = "储蓄卡", bankName = "建设银行", lastFour = "1811",
            currency = "CNY", openingBalance = 0.0,
        )
        assertEquals("建设银行 · 储蓄卡 · 尾号 1811", billAccountDisplayName(card))
        assertEquals("微信 · 微信余额", billAccountDisplayName(defaultWalletAccountFor(ImportSource.WECHAT)))
    }
}
