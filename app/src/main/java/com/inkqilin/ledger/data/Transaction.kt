package com.inkqilin.ledger.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

enum class TransactionType {
    EXPENSE, INCOME, REPAYMENT, TRANSFER
}

/** 外部账单的导入来源；手动记账、周期账单、通知自动记账等没有来源，保持 null。 */
enum class ImportSource(val label: String) {
    ALIPAY("支付宝导入"),
    WECHAT("微信导入");

    companion object {
        /** 从本 APP 导出文件回读：兼容枚举名与中文标签，未知值返回 null。 */
        fun fromStored(raw: String): ImportSource? {
            val value = raw.trim()
            if (value.isEmpty()) return null
            return entries.firstOrNull { it.name.equals(value, ignoreCase = true) || it.label == value }
        }
    }
}

@Entity(
    tableName = "transactions",
    indices = [
        Index("date"),
        Index("type"),
        Index("category"),
        Index("currency"),
        Index("uuid"),
        Index("cycleBillId"),
        Index("bankAccountId"),
        Index("transferToAccountId"),
    ]
)
data class Transaction(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val amount: Double,
    val category: String,
    val note: String,
    val date: Long,
    val type: TransactionType,
    val currency: String = "CNY",
    val uuid: String? = null,
    val cycleBillId: Long? = null,
    val bankAccountId: Long? = null,
    @androidx.room.ColumnInfo(defaultValue = "NULL") val transferToAccountId: Long? = null,
    /** 支付宝/微信账单导入时写入的来源标记；其他入口与旧数据为 null。 */
    @androidx.room.ColumnInfo(defaultValue = "NULL") val importSource: ImportSource? = null,
)
