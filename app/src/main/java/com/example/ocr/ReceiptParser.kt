package com.example.ocr

import com.example.data.local.CategoryRuleEntity
import com.example.data.local.MoneyUtils
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

sealed interface ReceiptParseResult {
    data class ExpenseDetected(
        val amountCents: Long,
        val merchant: String,
        val category: String,
        val paymentChannel: String,
        val transactionTimeMillis: Long,
        val confidenceScore: Float,
        val isRefund: Boolean,
        val note: String,
        val fingerprint: String
    ) : ReceiptParseResult

    data class NonExpense(val reason: String) : ReceiptParseResult
}

object ReceiptParser {

    val allCategories = listOf("餐饮", "交通", "购物", "居住", "娱乐", "医疗", "教育", "其他")
    val allChannels = listOf("微信支付", "支付宝", "银行卡", "云闪付", "现金", "其他")

    private val positiveKeywords = listOf(
        "支付成功", "付款成功", "交易成功", "扣款", "实付", "合计",
        "订单金额", "已支付", "账单详情", "消费", "付款金额", "支付金额",
        "￥", "¥", "元"
    )

    private val refundKeywords = listOf("退款成功", "已退款", "退款到账", "退回")

    private val strongNegativeKeywords = listOf(
        "验证码", "动态密码", "聊天记录", "收款成功", "已收款",
        "收款到账", "二维码收款", "转入成功", "工资到账"
    )

    private val currencyAmountRegex = Regex(
        """(?:¥|￥|RMB|CNY)\s*([0-9]{1,7}(?:,[0-9]{3})*(?:\.[0-9]{1,2})?)"""
    )
    private val labeledAmountRegex = Regex(
        """(?:实付|付款金额|支付金额|订单金额|合计|金额|消费|扣款|退款金额)\s*[:：]?\s*[¥￥-]?\s*([0-9]{1,7}(?:,[0-9]{3})*(?:\.[0-9]{1,2})?)"""
    )
    private val standaloneDecimalAmountRegex = Regex(
        """(?:^|\s)[-+]?([0-9]{1,6}\.[0-9]{2})(?:\s|元|$)"""
    )

    private val fullDateTimeRegex = Regex(
        """(20[0-9]{2}[-/.年][01]?[0-9][-/.月][0-3]?[0-9][日]?\s+[0-2]?[0-9]:[0-5][0-9](?::[0-5][0-9])?)"""
    )
    private val monthDayTimeRegex = Regex(
        """([01]?[0-9][-/.月][0-3]?[0-9][日]?\s+[0-2]?[0-9]:[0-5][0-9](?::[0-5][0-9])?)"""
    )

    private val merchantFieldRegex = Regex(
        """(?:收款方|商户全称|商户名称|收款商户|付款给|交易对方|对方账户|店铺|商家)\s*[:：]?\s*(.+)"""
    )

    private val ignoredMerchantLines = setOf(
        "支付成功", "付款成功", "交易成功", "账单详情", "微信支付", "支付宝",
        "云闪付", "已完成", "全部账单", "完成", "确定", "返回", "查看账单"
    )

    fun parse(
        rawText: String,
        fallbackTimeMillis: Long,
        rules: List<CategoryRuleEntity>
    ): ReceiptParseResult {
        val normalized = rawText
            .replace("\r\n", "\n")
            .replace('：', ':')
            .trim()
        if (normalized.isBlank()) {
            return ReceiptParseResult.NonExpense("未识别到有效文字")
        }

        val lines = normalized.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        // 1. Check strong non-expense negatives first
        val negativeHit = strongNegativeKeywords.firstOrNull { kw ->
            normalized.contains(kw) && !normalized.contains("收款方")
        }
        if (negativeHit != null) {
            return ReceiptParseResult.NonExpense("命中排除关键词：$negativeHit")
        }

        // Handle "收入" or "到账" unless it's a refund receipt
        val isRefund = refundKeywords.any { normalized.contains(it) }
        if (!isRefund && (normalized.contains("收入") || normalized.contains("到账")) &&
            !normalized.contains("付款") && !normalized.contains("支付成功") && !normalized.contains("实付")
        ) {
            return ReceiptParseResult.NonExpense("识别为入账/收入通知，非支出凭证")
        }

        // 2. Positive expense signal check
        val positiveHits = positiveKeywords.count { normalized.contains(it) }
        if (positiveHits == 0 && !isRefund) {
            return ReceiptParseResult.NonExpense("缺少支付/交易/金额强特征词")
        }

        // 3. Extract amount in cents
        val amountCents = extractAmountCents(lines, normalized)
            ?: return ReceiptParseResult.NonExpense("未能解析有效交易金额")

        if (amountCents <= 0L || amountCents > 50_000_000L) {
            return ReceiptParseResult.NonExpense("金额超出合理账单范围")
        }

        // 4. Detect payment channel
        val channel = detectChannel(normalized)

        // 5. Extract merchant name
        val merchant = extractMerchant(lines, normalized, channel)

        // 6. Extract transaction time
        val txTimeMillis = extractTimestamp(normalized, fallbackTimeMillis)

        // 7. Auto classify using rules (custom rules first)
        val category = classifyMerchant(merchant, normalized, rules)

        // 8. Confidence score
        val confidence = computeConfidence(
            positiveHits = positiveHits,
            hasExplicitCurrency = currencyAmountRegex.containsMatchIn(normalized) ||
                labeledAmountRegex.containsMatchIn(normalized),
            hasKnownChannel = channel != "其他",
            hasExplicitMerchant = merchant != "未知商户" && merchant != "日常消费",
            hasExplicitTime = fullDateTimeRegex.containsMatchIn(normalized) ||
                monthDayTimeRegex.containsMatchIn(normalized)
        )

        val note = if (isRefund) "OCR识别退款冲销" else "OCR自动解析 · $channel"
        val fingerprint = buildFingerprint(merchant)

        return ReceiptParseResult.ExpenseDetected(
            amountCents = amountCents,
            merchant = merchant,
            category = category,
            paymentChannel = channel,
            transactionTimeMillis = txTimeMillis,
            confidenceScore = confidence,
            isRefund = isRefund,
            note = note,
            fingerprint = fingerprint
        )
    }

    private fun extractAmountCents(lines: List<String>, fullText: String): Long? {
        // Priority 1: Labeled amounts like "实付 ¥38.00" or "付款金额: 38.00"
        labeledAmountRegex.findAll(fullText).forEach { match ->
            val cents = MoneyUtils.parseYuanToCents(match.groupValues[1])
            if (cents != null && cents > 0L) return cents
        }

        // Priority 2: Currency symbol amounts like "¥38.50" or "￥128"
        val currencyCandidates = currencyAmountRegex.findAll(fullText)
            .mapNotNull { MoneyUtils.parseYuanToCents(it.groupValues[1]) }
            .filter { it in 1L..50_000_000L }
            .toList()
        if (currencyCandidates.isNotEmpty()) {
            // Usually main transaction amount on payment screens appears early or is the prominent decimal
            return currencyCandidates.firstOrNull { it % 100L != 0L } ?: currencyCandidates.first()
        }

        // Priority 3: Standalone XX.XX line near the top of receipt
        for (line in lines.take(12)) {
            if (line.contains("单号") || line.contains("流水") || line.contains("尾号")) continue
            val m = standaloneDecimalAmountRegex.find(line)
            if (m != null) {
                val cents = MoneyUtils.parseYuanToCents(m.groupValues[1])
                if (cents != null && cents > 0L) return cents
            }
        }
        return null
    }

    private fun detectChannel(text: String): String {
        return when {
            text.contains("微信支付") || text.contains("微信零钱") || text.contains("零钱通") ||
                (text.contains("微信") && text.contains("零钱")) -> "微信支付"
            text.contains("支付宝") || text.contains("花呗") || text.contains("余额宝") ||
                text.contains("蚂蚁") -> "支付宝"
            text.contains("云闪付") || text.contains("银联") -> "云闪付"
            text.contains("储蓄卡") || text.contains("信用卡") || text.contains("银行") ||
                Regex("""尾号\s*[0-9]{4}""").containsMatchIn(text) -> "银行卡"
            text.contains("现金") -> "现金"
            else -> "其他"
        }
    }

    private fun extractMerchant(lines: List<String>, fullText: String, channel: String): String {
        // 1. Explicit key-value fields
        merchantFieldRegex.find(fullText)?.let { match ->
            val candidate = cleanMerchant(match.groupValues[1])
            if (candidate.isNotBlank() && !isNoiseLine(candidate)) {
                return candidate
            }
        }

        // 2. Line directly preceding/following currency amount in WeChat/Alipay detail screens
        for (i in lines.indices) {
            val line = lines[i]
            if (line.contains("支付成功") || line.contains("付款成功") || line.contains("交易成功")) {
                // Look at next 1..2 lines for merchant name before amount
                for (offset in 1..2) {
                    val next = lines.getOrNull(i + offset) ?: continue
                    val cleaned = cleanMerchant(next)
                    if (cleaned.length in 2..24 &&
                        !currencyAmountRegex.containsMatchIn(next) &&
                        !isNoiseLine(cleaned)
                    ) {
                        return cleaned
                    }
                }
            }
            if (currencyAmountRegex.containsMatchIn(line) || standaloneDecimalAmountRegex.containsMatchIn(line)) {
                val prev = lines.getOrNull(i - 1)?.let(::cleanMerchant)
                if (!prev.isNullOrBlank() && prev.length in 2..24 && !isNoiseLine(prev)) {
                    return prev
                }
            }
        }

        // 3. Brand/platform fallback
        val knownBrand = listOf(
            "美团外卖", "美团", "饿了么", "星巴克", "瑞幸咖啡", "瑞幸", "麦当劳", "肯德基",
            "滴滴出行", "高德打车", "淘宝", "天猫", "京东", "拼多多", "盒马", "山姆",
            "Apple", "Netflix", "中国移动", "中国联通", "中国电信"
        ).firstOrNull { fullText.contains(it, ignoreCase = true) }

        return knownBrand ?: if (channel != "其他") "${channel}消费" else "日常消费"
    }

    private fun cleanMerchant(raw: String): String {
        return raw
            .replace(Regex("""^[¥￥\s:：-]+"""), "")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .take(28)
    }

    private fun isNoiseLine(line: String): Boolean {
        if (ignoredMerchantLines.any { line.equals(it, ignoreCase = true) }) return true
        if (line.all { it.isDigit() || it == '.' || it == '-' || it == ':' || it == '/' }) return true
        if (line.contains("单号") || line.contains("时间") || line.contains("方式") ||
            line.contains("状态") || line.contains("优惠") || line.contains("说明")
        ) return true
        return false
    }

    private fun extractTimestamp(text: String, fallbackMillis: Long): Long {
        fullDateTimeRegex.find(text)?.groupValues?.getOrNull(1)?.let { raw ->
            parseDatePatterns(
                raw,
                listOf(
                    "yyyy-MM-dd HH:mm:ss",
                    "yyyy-MM-dd HH:mm",
                    "yyyy/MM/dd HH:mm:ss",
                    "yyyy/MM/dd HH:mm",
                    "yyyy.MM.dd HH:mm:ss",
                    "yyyy.MM.dd HH:mm",
                    "yyyy年M月d日 HH:mm:ss",
                    "yyyy年M月d日 HH:mm"
                )
            )?.let { return it }
        }

        monthDayTimeRegex.find(text)?.groupValues?.getOrNull(1)?.let { raw ->
            val year = Calendar.getInstance().get(Calendar.YEAR)
            val normalized = raw
                .replace("月", "-")
                .replace("日", "")
                .replace('/', '-')
                .replace('.', '-')
            parseDatePatterns(
                "$year-$normalized",
                listOf("yyyy-MM-dd HH:mm:ss", "yyyy-MM-dd HH:mm")
            )?.let { return it }
        }

        return fallbackMillis
    }

    private fun parseDatePatterns(input: String, patterns: List<String>): Long? {
        val cleaned = input.trim().replace(Regex("""\s+"""), " ")
        for (pattern in patterns) {
            runCatching {
                val sdf = SimpleDateFormat(pattern, Locale.CHINA).apply { isLenient = false }
                sdf.parse(cleaned)?.time
            }.getOrNull()?.let { return it }
        }
        return null
    }

    private fun classifyMerchant(
        merchant: String,
        fullText: String,
        rules: List<CategoryRuleEntity>
    ): String {
        val target = "$merchant\n$fullText"
        // Custom rules are ordered first by DAO
        rules.firstOrNull { rule ->
            rule.keyword.isNotBlank() && target.contains(rule.keyword, ignoreCase = true)
        }?.let { return it.category }

        return "其他"
    }

    private fun computeConfidence(
        positiveHits: Int,
        hasExplicitCurrency: Boolean,
        hasKnownChannel: Boolean,
        hasExplicitMerchant: Boolean,
        hasExplicitTime: Boolean
    ): Float {
        var score = 0.25f
        score += (positiveHits.coerceAtMost(3) * 0.12f)
        if (hasExplicitCurrency) score += 0.20f
        if (hasKnownChannel) score += 0.15f
        if (hasExplicitMerchant) score += 0.12f
        if (hasExplicitTime) score += 0.08f
        return score.coerceIn(0f, 0.99f)
    }

    fun buildFingerprint(merchant: String): String {
        return merchant
            .lowercase(Locale.ROOT)
            .replace(Regex("""[\s\-_()（）【】\[\].,，。:：]+"""), "")
            .take(24)
    }

    fun defaultCategoryRules(): List<CategoryRuleEntity> = listOf(
        // 餐饮
        CategoryRuleEntity(keyword = "星巴克", category = "餐饮"),
        CategoryRuleEntity(keyword = "瑞幸", category = "餐饮"),
        CategoryRuleEntity(keyword = "喜茶", category = "餐饮"),
        CategoryRuleEntity(keyword = "霸王茶姬", category = "餐饮"),
        CategoryRuleEntity(keyword = "奈雪", category = "餐饮"),
        CategoryRuleEntity(keyword = "蜜雪冰城", category = "餐饮"),
        CategoryRuleEntity(keyword = "麦当劳", category = "餐饮"),
        CategoryRuleEntity(keyword = "肯德基", category = "餐饮"),
        CategoryRuleEntity(keyword = "美团外卖", category = "餐饮"),
        CategoryRuleEntity(keyword = "饿了么", category = "餐饮"),
        CategoryRuleEntity(keyword = "海底捞", category = "餐饮"),
        CategoryRuleEntity(keyword = "餐厅", category = "餐饮"),
        CategoryRuleEntity(keyword = "餐饮", category = "餐饮"),
        CategoryRuleEntity(keyword = "咖啡", category = "餐饮"),
        CategoryRuleEntity(keyword = "奶茶", category = "餐饮"),
        CategoryRuleEntity(keyword = "便利店", category = "餐饮"),
        CategoryRuleEntity(keyword = "罗森", category = "餐饮"),
        CategoryRuleEntity(keyword = "全家", category = "餐饮"),
        CategoryRuleEntity(keyword = "7-Eleven", category = "餐饮"),
        // 交通
        CategoryRuleEntity(keyword = "滴滴", category = "交通"),
        CategoryRuleEntity(keyword = "高德", category = "交通"),
        CategoryRuleEntity(keyword = "地铁", category = "交通"),
        CategoryRuleEntity(keyword = "公交", category = "交通"),
        CategoryRuleEntity(keyword = "12306", category = "交通"),
        CategoryRuleEntity(keyword = "铁路", category = "交通"),
        CategoryRuleEntity(keyword = "航空", category = "交通"),
        CategoryRuleEntity(keyword = "加油", category = "交通"),
        CategoryRuleEntity(keyword = "中石化", category = "交通"),
        CategoryRuleEntity(keyword = "中石油", category = "交通"),
        CategoryRuleEntity(keyword = "充电桩", category = "交通"),
        CategoryRuleEntity(keyword = "停车", category = "交通"),
        CategoryRuleEntity(keyword = "哈啰", category = "交通"),
        // 购物
        CategoryRuleEntity(keyword = "淘宝", category = "购物"),
        CategoryRuleEntity(keyword = "天猫", category = "购物"),
        CategoryRuleEntity(keyword = "京东", category = "购物"),
        CategoryRuleEntity(keyword = "拼多多", category = "购物"),
        CategoryRuleEntity(keyword = "盒马", category = "购物"),
        CategoryRuleEntity(keyword = "山姆", category = "购物"),
        CategoryRuleEntity(keyword = "超市", category = "购物"),
        CategoryRuleEntity(keyword = "优衣库", category = "购物"),
        CategoryRuleEntity(keyword = "Apple", category = "购物"),
        CategoryRuleEntity(keyword = "小米之家", category = "购物"),
        // 居住
        CategoryRuleEntity(keyword = "电费", category = "居住"),
        CategoryRuleEntity(keyword = "水费", category = "居住"),
        CategoryRuleEntity(keyword = "燃气", category = "居住"),
        CategoryRuleEntity(keyword = "物业", category = "居住"),
        CategoryRuleEntity(keyword = "房租", category = "居住"),
        CategoryRuleEntity(keyword = "宽带", category = "居住"),
        CategoryRuleEntity(keyword = "中国移动", category = "居住"),
        CategoryRuleEntity(keyword = "中国联通", category = "居住"),
        CategoryRuleEntity(keyword = "中国电信", category = "居住"),
        // 娱乐
        CategoryRuleEntity(keyword = "电影", category = "娱乐"),
        CategoryRuleEntity(keyword = "猫眼", category = "娱乐"),
        CategoryRuleEntity(keyword = "淘票票", category = "娱乐"),
        CategoryRuleEntity(keyword = "Steam", category = "娱乐"),
        CategoryRuleEntity(keyword = "腾讯视频", category = "娱乐"),
        CategoryRuleEntity(keyword = "爱奇艺", category = "娱乐"),
        CategoryRuleEntity(keyword = "网易云", category = "娱乐"),
        CategoryRuleEntity(keyword = "QQ音乐", category = "娱乐"),
        CategoryRuleEntity(keyword = "KTV", category = "娱乐"),
        // 医疗
        CategoryRuleEntity(keyword = "医院", category = "医疗"),
        CategoryRuleEntity(keyword = "药房", category = "医疗"),
        CategoryRuleEntity(keyword = "大药房", category = "医疗"),
        CategoryRuleEntity(keyword = "诊所", category = "医疗"),
        CategoryRuleEntity(keyword = "体检", category = "医疗"),
        // 教育
        CategoryRuleEntity(keyword = "书店", category = "教育"),
        CategoryRuleEntity(keyword = "得到", category = "教育"),
        CategoryRuleEntity(keyword = "课程", category = "教育"),
        CategoryRuleEntity(keyword = "考试", category = "教育")
    )
}
