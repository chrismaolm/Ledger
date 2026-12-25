package com.example

import com.example.data.local.MoneyUtils
import com.example.ocr.ReceiptParseResult
import com.example.ocr.ReceiptParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReceiptParserTest {

    private val rules = ReceiptParser.defaultCategoryRules()

    @Test
    fun parsesWeChatPaymentScreenshotCorrectly() {
        val sample = """
            支付成功
            星巴克咖啡(国贸店)
            ¥38.50
            当前状态 支付成功
            支付时间 2026-12-17 09:24:10
            支付方式 微信零钱
            商户全称 星巴克企业管理有限公司
        """.trimIndent()

        val result = ReceiptParser.parse(sample, 1000L, rules)
        assertTrue(result is ReceiptParseResult.ExpenseDetected)
        val detected = result as ReceiptParseResult.ExpenseDetected
        assertEquals(3850L, detected.amountCents)
        assertEquals("餐饮", detected.category)
        assertEquals("微信支付", detected.paymentChannel)
        assertTrue(detected.confidenceScore >= 0.78f)
    }

    @Test
    fun parsesAlipayDidiRideCorrectly() {
        val sample = """
            账单详情
            滴滴出行
            -26.40
            交易成功
            付款方式 花呗
            创建时间 2026-12-17 18:15
            订单金额 ¥26.40
        """.trimIndent()

        val result = ReceiptParser.parse(sample, 1000L, rules)
        assertTrue(result is ReceiptParseResult.ExpenseDetected)
        val detected = result as ReceiptParseResult.ExpenseDetected
        assertEquals(2640L, detected.amountCents)
        assertEquals("交通", detected.category)
        assertEquals("支付宝", detected.paymentChannel)
    }

    @Test
    fun excludesVerificationCodeAndIncomingPayment() {
        val otpText = "您的验证码是 482910，实付金额请勿泄露给他人"
        val otpResult = ReceiptParser.parse(otpText, 1000L, rules)
        assertTrue(otpResult is ReceiptParseResult.NonExpense)

        val incomeText = "微信收款到账 ¥88.00 收款成功"
        val incomeResult = ReceiptParser.parse(incomeText, 1000L, rules)
        assertTrue(incomeResult is ReceiptParseResult.NonExpense)
    }

    @Test
    fun formatsAndParsesExactCentsWithoutFloatDrift() {
        val cents = MoneyUtils.parseYuanToCents("19.99")
        assertEquals(1999L, cents)
        assertEquals("¥19.99", MoneyUtils.formatCents(1999L))
    }
}
