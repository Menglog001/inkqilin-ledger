package com.inkqilin.ledger.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

enum class BankAccountType { DEBIT, CREDIT }

const val WECHAT_WALLET_EXPORT_KEY = "wallet-wechat-v1"
const val ALIPAY_WALLET_EXPORT_KEY = "wallet-alipay-v1"

/** 支付宝/微信账单导入默认归入的钱包账户（与 seedDefaultWallets 使用同一 exportKey）。 */
fun defaultWalletAccountFor(source: ImportSource): BankAccount = when (source) {
    ImportSource.WECHAT -> BankAccount(
        name = "微信余额", bankName = "微信", currency = "CNY", openingBalance = 0.0,
        exportKey = WECHAT_WALLET_EXPORT_KEY,
    )
    ImportSource.ALIPAY -> BankAccount(
        name = "支付宝余额", bankName = "支付宝", currency = "CNY", openingBalance = 0.0,
        exportKey = ALIPAY_WALLET_EXPORT_KEY,
    )
}

@Entity(tableName = "bank_accounts", indices = [androidx.room.Index(value = ["exportKey"], unique = true)])
data class BankAccount(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val bankName: String,
    val lastFour: String = "",
    val currency: String = "CNY",
    val openingBalance: Double,
    @ColumnInfo(defaultValue = "''") val exportKey: String = java.util.UUID.randomUUID().toString(),
    @ColumnInfo(defaultValue = "'DEBIT'") val type: BankAccountType = BankAccountType.DEBIT,
)

data class BankAccountBalance(
    @androidx.room.Embedded val account: BankAccount,
    val balance: Double,
)

@Entity(tableName = "notification_account_routes")
data class NotificationAccountRoute(@PrimaryKey val source: String, val accountId: Long)

internal fun seedDefaultWallets(db: androidx.sqlite.db.SupportSQLiteDatabase) {
    listOf(Triple("微信余额", "微信", WECHAT_WALLET_EXPORT_KEY), Triple("支付宝余额", "支付宝", ALIPAY_WALLET_EXPORT_KEY)).forEach { (name, bank, key) ->
        db.execSQL("INSERT INTO bank_accounts(name, bankName, lastFour, currency, openingBalance, exportKey) SELECT ?, ?, '', 'CNY', 0, ? WHERE NOT EXISTS (SELECT 1 FROM bank_accounts WHERE name = ? AND currency = 'CNY')", arrayOf(name, bank, key, name))
    }
}
