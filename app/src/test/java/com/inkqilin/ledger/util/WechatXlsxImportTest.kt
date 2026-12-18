package com.inkqilin.ledger.util

import com.inkqilin.ledger.data.ImportSource
import com.inkqilin.ledger.data.TransactionType
import com.inkqilin.ledger.data.WECHAT_WALLET_EXPORT_KEY
import org.apache.poi.ss.usermodel.Sheet
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import org.junit.Assert.assertEquals
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Locale

/**
 * 微信账单 Excel 解析回归：只过滤「当前状态」列精确等于「已全额退款」的记录，
 * 其他列里出现同样文字、或其他状态都不应被误过滤。
 */
class WechatXlsxImportTest {

    private val standardHeader = listOf(
        "交易时间", "交易类型", "交易对方", "商品", "收/支", "金额(元)",
        "支付方式", "当前状态", "交易单号", "商户单号", "备注",
    )

    private fun putRow(sheet: Sheet, rowIndex: Int, values: List<String>) {
        val row = sheet.createRow(rowIndex)
        values.forEachIndexed { cellIndex, value ->
            row.createCell(cellIndex).setCellValue(value)
        }
    }

    private fun parseSheet(rows: List<List<String>>): List<BillImporter.ParsedBill> =
        XSSFWorkbook().use { workbook ->
            val sheet: Sheet = workbook.createSheet("微信支付账单明细")
            rows.forEachIndexed { rowIndex, values -> putRow(sheet, rowIndex, values) }
            BillImporter.parseWechatSheet(sheet)
        }

    private fun wechatRow(
        date: String,
        tradeType: String,
        counterparty: String,
        product: String,
        direction: String,
        amount: String,
        status: String,
        payment: String = "零钱",
        note: String = "/",
    ) = listOf(
        date, tradeType, counterparty, product, direction, amount,
        payment, status, "TX-$date", "M-$date", note,
    )

    @Test
    fun skipsFullyRefundedWechatTransactions() {
        val bills = parseSheet(
            listOf(
                listOf("微信支付账单明细"),
                listOf("微信昵称：[测试]"),
                listOf("导出时间：[2026-12-01 10:00:00]"),
                listOf("共5笔记录"),
                listOf("----------------------微信支付账单明细列表--------------------"),
                standardHeader,
                wechatRow("2026-11-27 09:58:00", "商户消费", "肯德基", "KFC套餐", "支出", "¥39.90", "支付成功"),
                wechatRow("2026-11-27 10:00:00", "商户消费", "京东", "日用品", "支出", "¥100.00", "已全额退款"),
                wechatRow("2026-11-26 08:00:00", "转账", "张三", "/", "收入", "¥200.00", "已收款"),
                wechatRow("2026-11-25 08:00:00", "商户消费", "某商户", "商品", "支出", "¥59.00", " 已全额退款 "),
                wechatRow("2026-11-24 08:00:00", "转账", "李四", "/", "收入", "¥30.00", "已全额退款"),
            )
        )

        assertEquals(listOf(39.90, 200.00), bills.map { it.amount })
        assertEquals(listOf(TransactionType.EXPENSE, TransactionType.INCOME), bills.map { it.type })
        assertEquals("KFC套餐", bills[0].note)
        assertEquals(listOf(ImportSource.WECHAT, ImportSource.WECHAT), bills.map { it.importSource })
        // 微信账单按来源统一归入默认钱包「微信余额」。
        assertEquals(
            listOf(WECHAT_WALLET_EXPORT_KEY, WECHAT_WALLET_EXPORT_KEY),
            bills.map { it.bankAccount?.exportKey },
        )
        assertEquals(listOf("微信余额", "微信余额"), bills.map { it.bankAccount?.name })
    }

    @Test
    fun filtersOnlyByWechatStatusColumn() {
        val bills = parseSheet(
            listOf(
                standardHeader,
                // 商品列出现「已全额退款」，但当前状态是支付成功：不应被误过滤。
                wechatRow("2026-11-27 09:58:00", "商户消费", "某商户", "已全额退款", "支出", "¥10.00", "支付成功"),
                // 备注列出现「已全额退款」，但当前状态是支付成功：不应被误过滤。
                wechatRow("2026-11-27 10:58:00", "商户消费", "某商户", "商品", "支出", "¥20.00", "支付成功", note = "已全额退款"),
                // 其他状态保持原有导入行为。
                wechatRow("2026-11-27 11:58:00", "商户消费", "某商户", "商品", "支出", "¥30.00", "已部分退款"),
            )
        )

        assertEquals(listOf(10.00, 20.00, 30.00), bills.map { it.amount })
    }

    @Test
    fun locatesWechatStatusColumnByHeaderName() {
        // 「当前状态」不在固定的第 8 列，而是按表头名定位到最后一列。
        val reorderedHeader = listOf(
            "交易时间", "交易类型", "交易对方", "商品", "收/支", "金额(元)",
            "支付方式", "交易单号", "商户单号", "备注", "当前状态",
        )
        val bills = parseSheet(
            listOf(
                reorderedHeader,
                listOf("2026-11-27 09:58:00", "商户消费", "肯德基", "KFC套餐", "支出", "¥39.90", "零钱", "TX1", "M1", "/", "支付成功"),
                listOf("2026-11-27 10:00:00", "商户消费", "京东", "日用品", "支出", "¥100.00", "零钱", "TX2", "M2", "/", "已全额退款"),
            )
        )

        assertEquals(listOf(39.90), bills.map { it.amount })
    }

    @Test
    fun filtersRefundsWhenDateCellsAreExcelDates() {
        XSSFWorkbook().use { workbook ->
            val sheet = workbook.createSheet("微信支付账单明细")
            val dateStyle = workbook.createCellStyle().apply {
                dataFormat = workbook.creationHelper.createDataFormat().getFormat("yyyy-mm-dd hh:mm:ss")
            }
            standardHeader.forEachIndexed { index, name ->
                sheet.createRow(0).createCell(index).setCellValue(name)
            }
            val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
            fun addRow(index: Int, date: String, amount: String, status: String) {
                val row = sheet.createRow(index)
                row.createCell(0).setCellValue(fmt.parse(date)!!)
                row.getCell(0).cellStyle = dateStyle
                row.createCell(1).setCellValue("商户消费")
                row.createCell(2).setCellValue("某商户")
                row.createCell(3).setCellValue("商品")
                row.createCell(4).setCellValue("支出")
                row.createCell(5).setCellValue(amount)
                row.createCell(6).setCellValue("零钱")
                row.createCell(7).setCellValue(status)
                row.createCell(8).setCellValue("TX$index")
                row.createCell(9).setCellValue("M$index")
                row.createCell(10).setCellValue("/")
            }
            addRow(1, "2026-11-27 09:58:00", "¥39.90", "支付成功")
            addRow(2, "2026-11-27 10:00:00", "¥100.00", "已全额退款")

            val bills = BillImporter.parseWechatSheet(sheet)

            assertEquals(listOf(39.90), bills.map { it.amount })
        }
    }

    @Test
    fun skipsWechatRowsWithUnparsableDateText() {
        val bills = parseSheet(
            listOf(
                standardHeader,
                wechatRow("不是日期", "商户消费", "某商户", "商品", "支出", "¥10.00", "支付成功"),
                wechatRow("2026-11-27 09:58:00", "商户消费", "某商户", "商品", "支出", "¥20.00", "支付成功"),
            )
        )

        assertEquals(listOf(20.00), bills.map { it.amount })
    }

    @Test
    fun readsRowsAfterEmptyGapsInWorksheet() {
        XSSFWorkbook().use { workbook ->
            val sheet: Sheet = workbook.createSheet("微信支付账单明细")
            putRow(sheet, 0, listOf("微信支付账单明细"))
            putRow(sheet, 2, standardHeader)
            putRow(sheet, 4, wechatRow("2026-11-27 09:58:00", "商户消费", "肯德基", "KFC套餐", "支出", "¥39.90", "支付成功"))
            // 空行不产生物理行，physicalNumberOfRows 会小于 lastRowNum + 1；
            // 末尾及空行之后的记录不能被提前结束的循环漏掉。
            putRow(sheet, 9, wechatRow("2026-11-26 08:00:00", "转账", "张三", "/", "收入", "¥200.00", "已收款"))
            putRow(sheet, 10, wechatRow("2026-11-25 08:00:00", "转账", "李四", "/", "收入", "¥30.00", "已全额退款"))

            val bills = BillImporter.parseWechatSheet(sheet)

            assertEquals(listOf(39.90, 200.00), bills.map { it.amount })
        }
    }
}
