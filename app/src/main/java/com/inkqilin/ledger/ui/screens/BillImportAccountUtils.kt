package com.inkqilin.ledger.ui.screens

import com.inkqilin.ledger.data.BankAccount

private fun accountKey(account: BankAccount): String =
    account.exportKey.ifBlank { "id:${account.id}" }

/**
 * 判断预览账单上的账户与账户列表中的账户是否同一账户。
 * 导入默认钱包是解析阶段构造的（id = 0），所以优先按 exportKey 判断，其次才看数据库 id。
 */
internal fun sameImportAccount(a: BankAccount?, b: BankAccount?): Boolean {
    if (a == null || b == null) return a === b
    if (a.exportKey.isNotBlank() && b.exportKey.isNotBlank()) return a.exportKey == b.exportKey
    return a.id != 0L && a.id == b.id
}

/** 预览显示的账户：尽量用数据库里的真实账户（可能改过名/名字带尾号），找不到时保留账单自带账户。 */
internal fun resolvePreviewAccount(billAccount: BankAccount?, existingAccounts: List<BankAccount>): BankAccount? {
    if (billAccount == null) return null
    return existingAccounts.firstOrNull { sameImportAccount(it, billAccount) } ?: billAccount
}

/**
 * 预览可选账户：只给出同币种的已有账户；账单自带但数据库里还没有的账户
 * （例如用户删掉了默认钱包，而支付宝/微信账单默认归入它）也要保留，导入时会按 exportKey 自动创建。
 */
internal fun previewAccountChoices(
    billAccount: BankAccount?,
    existingAccounts: List<BankAccount>,
    currency: String,
): List<BankAccount> {
    val result = existingAccounts.filter { it.currency == currency }.distinctBy(::accountKey).toMutableList()
    val current = billAccount ?: return result
    if (result.none { sameImportAccount(it, current) }) result.add(current)
    return result
}

/** 账户显示名：沿用银行卡选择的展示口径（银行 · 名称 · 尾号）。 */
internal fun billAccountDisplayName(account: BankAccount): String = listOf(
    account.bankName,
    account.name,
    account.lastFour.takeIf { it.isNotBlank() }?.let { "尾号 $it" }.orEmpty(),
).filter { it.isNotBlank() }.distinct().joinToString(" · ").ifBlank { "未命名账户" }
