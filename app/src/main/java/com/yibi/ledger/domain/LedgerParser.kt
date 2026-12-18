package com.yibi.ledger.domain

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

data class ParseContext(
    val categories: List<Category>,
    val learnedRules: List<LearnedRule> = emptyList(),
    val now: Long,
    val zone: ZoneId = ZoneId.systemDefault(),
)

sealed interface ParseResult {
    data class Success(val drafts: List<EntryDraft>, val transcript: String) : ParseResult
    data class Failure(val message: String, val transcript: String) : ParseResult
}

/**
 * Deterministic Chinese voice/text ledger parser.
 *
 * Handles amount extraction (Arabic + Chinese numerals + colloquial forms), income/expense
 * direction, date hints, multi-entry utterances, auto-classification (explicit category name,
 * learned phrases, category keywords, built-in fallback) and note cleanup.
 */
object LedgerParser {
    const val EMPTY_INPUT_MESSAGE = "还没有说话或输入内容"
    const val NO_AMOUNT_MESSAGE = "没有听出金额，再说一次试试，比如“午饭 25 块”"
    const val FOREIGN_CURRENCY_MESSAGE = "目前只支持人民币记账，外币暂时记不了"
    const val PROMOTION_MESSAGE = "满减、折扣暂时不会自动算，告诉我实际付了多少吧"
    const val GENERIC_NO_ITEM_HINT = "未说明用途"

    private val FOREIGN_CURRENCY_WORDS = listOf(
        "美元", "美金", "欧元", "日元", "港币", "英镑", "韩元", "加元", "澳元", "外币",
        "usd", "eur", "jpy", "hkd", "gbp", "$", "€", "£", "₩", "₽",
    )

    private val PROMOTION_REGEXES = listOf(
        Regex("满[¥￥]?[0-9一二两三四五六七八九十百千万点.]+(?:元|块钱|块|圆)?(?:立减|减了?|送了?)[¥￥]?[0-9一二两三四五六七八九十百千万点.]+(?:元|块钱|块|圆)?"),
        Regex("(?:买|购)[¥￥]?[0-9一二两三四五六七八九十百千万点.]+(?:元|块钱|块|圆)?(?:立减|减了?|送了?)[¥￥]?[0-9一二两三四五六七八九十百千万点.]+(?:元|块钱|块|圆)?"),
        Regex("(?:打)?[0-9一二两三四五六七八九十]+点?[0-9一二三四五六七八九]?折"),
        Regex("(?:优惠|立减|便宜了?|省了?|减了?)[¥￥]?[0-9一二两三四五六七八九十百千万点.]+(?:元|块钱|块|圆)?"),
    )
    private val REFERENCE_PRICE_REGEX = Regex(
        "(?:原价|标价|定价|门市价|参考价|原价是)[¥￥]?[0-9一二两三四五六七八九十百千万点.]+(?:元|块钱|块|圆)?"
    )
    // Only explicit balance/snapshot phrasing is protected; numbers in payment phrases such as
    // "还信用卡欠款2000" / "余额充值100" must stay parseable.
    private val BALANCE_REGEX = Regex(
        "(?:账户余额|卡里还剩|余额(?!宝)|还剩|可用额度|花呗额度|信用卡额度)(?:还剩|还有|剩|有|是|为|显示)?[¥￥]?(?:[0-9]+(?:\\.[0-9]+)?|[零一二两三四五六七八九十百千万]+)(?:元|块钱|块|圆|毛|角)?(?:钱)?(?:左右)?"
    )

    private val PAYMENT_PREFIX_NOISE = listOf(
        "微信支付", "支付宝支付", "微信转账", "支付宝转账", "云闪付", "现金支付", "刷卡支付", "支付宝",
    ).sortedByDescending { it.length }
    private val PAYMENT_SUFFIX_NOISE = (
        PAYMENT_PREFIX_NOISE + listOf("微信", "现金", "刷卡", "花呗", "白条", "银行卡", "谢谢", "谢了", "感谢", "麻烦了", "麻烦")
        ).sortedByDescending { it.length }
    private val TOTAL_PREFIX_REGEX = Regex("^(?:一共|总共|合计|总计|共计|共(?!享))")
    private val PRICE_CORRECTION = Regex("^(?:哦?不对|哦不|说错了?|改成|应该是)(?:改成|应该是|是)?$")
    // Ignore a quoted unit price only when an explicit total immediately follows.
    private val UNIT_PRICE_BEFORE_TOTAL = Regex(
        "(?:单价|每[杯份个件斤瓶盒张本支袋碗次]|(?<=[，,、])一[杯份个件斤瓶盒张本支袋碗次])" +
            "[0-9.零〇一二两三四五六七八九十百千万点]+(?:块钱|块|元|圆|毛|角)?(?:[0-9零一二两三四五六七八九][毛角]?)?" +
            "[，,、]?(?=(?:一共|总共|合计|总计|共计|实付)(?:花了|付了)?[0-9零一二两三四五六七八九十百千万])"
    )
    private val CLOCK_WITH_MINUTES = Regex(
        "[0-9零〇一二两三四五六七八九十]{1,3}点(?:半|[0-9零〇一二两三四五六七八九十]{1,3}分(?!钱))" +
            "|(?:[01]?\\d|2[0-3]):[0-5]\\d" +
            "|(?<=凌晨|早上|早晨|上午|中午|下午|傍晚|晚上|夜里|今早|今晚|昨晚)[0-9零〇一二两三四五六七八九十]{1,3}点[0-5]\\d(?![0-9元块圆])"
    )

    private val PRODUCT_MODEL_MARKERS = listOf(
        "iphone", "ipad", "macbook", "airpods", "apple watch", "watch",
        "mate", "nova", "pura", "redmi", "honor", "vivo", "oppo", "oneplus", "pixel", "galaxy",
        "小米", "华为", "荣耀", "红米", "一加", "魅族", "三星", "苹果", "联想", "戴尔", "索尼",
        "佳能", "尼康", "型号", "model",
    )
    private val LOOSE_IGNORE_NUMBERS = setOf("10086", "10010", "95588", "95533", "95599", "95566", "12306")

    private val WS = Regex("\\s+")
    private const val TOKEN_SEP = '\u0001'

    private val SPACE_BEFORE_DATE_PART = Regex("(?<=[0-9一二两三四五六七八九十〇零])\\s+(?=[年月日号])")
    private val SPACE_AFTER_MONTH = Regex("(?<=[年月])\\s+(?=[0-9一二两三四五六七八九十〇零])")
    private val SPACE_BEFORE_UNIT = Regex("(?<=[0-9一二两三四五六七八九十百千万])\\s+(?=块钱|元|块|圆|毛|角|分|rmb)")
    private val SPACE_AFTER_UNIT = Regex("(?<=[元块圆毛角])\\s+(?=[0-9一二两三四五六七八九十百千万])")
    private val SPOKEN_DECIMAL = Regex("(?<=\\d)点([0-9零〇一二两三四五六七八九]{1,2})(?=元|块|圆|[，,。；;！!？?、]|$)")
    private val FULL_WIDTH_GROUPED_NUMBER = Regex("(?<!\\d)\\d{1,3}(?:，\\d{3})+(?!\\d)")

    private val TOP_SPLIT_REGEX = Regex(
        "[，。；;！!？?、+\\n\\r\\t]+|(?<!\\d),|,(?!\\d{3}(?!\\d))|\\.(?!\\d)|然后|(?<!余额)还有|另外|以及|加上|再加|接着|顺便" +
            "|(?<=[0-9零一二两三四五六七八九十百千万元块圆毛角分钱])(?=今天|昨天|前天|大前天|昨晚|今晚|今早|昨日|今日|一共)"
    )

    private val CATEGORY_COMMANDS = listOf("记到", "记在", "归到", "归为", "算到", "分类到", "放到", "分类", "记")
    private val RECEIPT_CUES = setOf("收入", "收到了", "收到", "收到一笔", "收到了一笔", "收了", "到账", "进账", "入账", "收款")
    private val AMOUNT_ONLY_PREFIX = Regex(
        "(?:我|嗯|啊|呃|是|共|共计|合计|总计|总共|一共|花掉|花费|花|用|付|支付|实付|实际支付|消费|支出|金额|为|了|钱|整|左右|吧|元|块)*"
    )

    private val RELATIVE_DATES: List<Pair<String, Long>> = listOf(
        "大前天" to -3L,
        "前天" to -2L,
        "昨天" to -1L,
        "昨日" to -1L,
        "昨晚" to -1L,
        "昨晚上" to -1L,
        "昨夜" to -1L,
        "昨儿" to -1L,
        "今天" to 0L,
        "今日" to 0L,
        "今晚" to 0L,
        "今晚上" to 0L,
        "今早" to 0L,
        "今早上" to 0L,
        "今儿" to 0L,
    )

    private val DATE_TIME_FILLERS: List<String> = (
        RELATIVE_DATES.map { it.first } + listOf(
            "凌晨", "早上", "早晨", "上午", "中午", "下午", "傍晚", "晚上", "夜里", "夜间",
            "刚才", "刚刚",
        )
        ).sortedByDescending { it.length }

    private val EXPLICIT_DATE_ARABIC = Regex("(\\d{4})年(\\d{1,2})月(\\d{1,2})[日号]")
    private val EXPLICIT_DATE_MONTH_DAY = Regex("(\\d{1,2})月(\\d{1,2})[日号]")
    private val EXPLICIT_DATE_CHINESE = Regex("([一二三四五六七八九十]{1,3})月([一二三四五六七八九十]{1,3})[日号]")

    private val CN_DIGITS = mapOf(
        '零' to 0, '〇' to 0, '一' to 1, '二' to 2, '两' to 2, '三' to 3, '四' to 4,
        '五' to 5, '六' to 6, '七' to 7, '八' to 8, '九' to 9,
    )
    private const val CN_NUM_CHARS = "零〇一二两三四五六七八九十百千万亿"
    private val CN_SMALL_UNITS = mapOf('十' to 10L, '百' to 100L, '千' to 1000L)

    /** Characters that mean a preceding bare number is a quantity/duration/etc., not money. */
    private const val BARE_EXCLUDE_CHARS =
        "个杯件瓶袋盒包份张本支双套台部只条根颗粒次人位天周年岁斤两克升米里层楼号线点折期届门科碗盘串顿场节篇页题道罐桶箱束朵棵株片辆架艘座间把副幅枚块分月季周秒对提听匹头群批堆排列组笔趟单晚"

    private val BARE_EXCLUDE_PREFIXES = listOf("分钟", "小时", "公里", "千米", "千克", "公斤", "厘米", "毫米", "个月", "星期", "单元")

    private val MEASURE_AFTER_DIGIT = BARE_EXCLUDE_CHARS + "条张只"

    private val CURRENCY_ONLY_TOKENS = setOf("元", "块", "块钱", "圆", "毛", "角", "分", "钱", "rmb")
    private val CLAUSE_CONJUNCTIONS = setOf("和", "及", "与", "以及", "加", "再", "还有", "然后", "另外", "顺便")

    private val TRAILING_PARTICLES_REGEX = Regex(
        "^(?:左右|上下|来着|就行|就好|就成|即可|多|来|几|整|吧|啊|呀|呢|哦|嘛|哈|啦|了|呗|钱)*$"
    )

    private val AMOUNT_CUES: List<String> = listOf(
        "支付了", "消费了", "总共", "合计", "一共", "花了", "用了", "付了", "买了", "收到",
        "收了", "赚了", "赚到", "到账", "支出", "收入", "发了", "转了", "交了", "充了",
        "充值", "消费", "支付", "花", "用", "付", "买", "交", "充", "缴", "还", "捐",
    ).sortedByDescending { it.length }

    private val META_FILLERS: List<String> = listOf(
        "帮我记一笔", "帮我记录一下", "帮我记一下", "帮我记录", "帮我记", "麻烦记一下", "麻烦记",
        "记一笔", "记一下", "记个账", "记录一下", "记账", "请记一下", "请记",
    ).sortedByDescending { it.length }

    private val LEADING_FILLERS: List<String> = listOf(
        "我们", "我", "嗯", "呃", "那个", "这个", "就是说", "麻烦", "谢谢", "又", "一共", "总共", "合计",
        "刚才", "刚刚", "另外", "然后", "就", "那", "的",
    ).sortedByDescending { it.length }

    private val LEADING_AMOUNT_VERBS: List<String> = listOf(
        "一共花了", "总共花了", "花掉了", "支付了", "消费了", "花了", "用了", "付了", "支付",
        "支出", "收入", "消费", "一共", "总共", "合计", "收到", "收了", "赚了", "赚到", "到账",
        "入账", "进账", "交了", "充了", "充值", "发了", "转了", "实付", "实际支付", "实际花了",
        "收到了", "收到一笔", "收到了一笔", "发了个", "花费了", "花费",
    ).sortedByDescending { it.length }

    private val PURCHASE_VERBS: List<String> = listOf(
        "买了个", "买了", "买", "吃了", "吃", "喝了", "喝", "点了", "点", "叫了", "叫",
    ).sortedByDescending { it.length }

    private val GUARDED_REMNANTS = setOf("东西", "单", "菜", "饭", "水")

    private val TRAILING_VERBS: List<String> = listOf(
        "一共花了", "总共花了", "花掉了", "支付了", "消费了", "花了", "用了", "付了", "支付",
        "支出", "收入", "消费", "一共", "总共", "合计", "到账", "入账", "进账", "收到", "收了",
        "赚了", "赚到", "整", "左右", "上下", "吧", "啊", "呀", "呢", "哦", "嘛", "哈", "啦",
        "了", "来着", "就行", "就好", "就成", "即可", "的", "钱", "实付", "实际支付", "实际花了", "花费了", "花费",
    ).sortedByDescending { it.length }

    private val PUNCT_REGEX = Regex("[，,。；;！!？?、：:~～·\"'“”‘’()（）\\[\\]【】.+＋]")

    private val INCOME_SIGNALS: List<String> = listOf(
        "发工资", "工资", "薪水", "薪资", "月薪", "底薪", "薪酬", "奖金", "年终奖", "绩效",
        "提成", "佣金", "全勤奖", "项目奖", "季度奖", "十三薪", "奖励",
        "到账", "进账", "入账", "收入", "收款", "收到", "收了", "收红包", "抢红包", "收礼",
        "收压岁钱", "赚了", "赚到", "挣钱", "挣了", "挣到", "赚",
        "利息", "收益", "分红", "股息", "余额宝",
        "报销", "退款", "退钱", "退费", "返现", "返利",
        "中奖", "补贴", "赔偿", "理赔",
        "卖了", "卖出", "卖掉", "卖东西", "卖二手", "转卖", "出售", "闲鱼",
        "兼职", "外快", "副业", "稿费",
        "还我", "还给我", "还款给我", "转给我", "借给我", "借了", "借到",
        "给我转了", "给我转", "转给我了", "转我了", "转我", "微信转我", "微信转我了",
        "发我了", "发我", "借我了", "借我", "还我了",
        "收到还款", "收到欠款", "收房租", "收租金", "收利息", "收款", "收钱",
        "收微信红包", "领了红包", "领红包", "抢了红包", "卖旧", "卖闲置",
    )

    private val EXPENSE_SIGNALS: List<String> = listOf(
        "花了", "花钱", "花", "用了", "用", "付了", "付款", "支付", "支出", "消费",
        "交了", "交费", "缴费", "交", "充了", "充值", "充",
        "买了", "买",
        "发红包", "包红包", "给红包", "随礼", "份子钱", "随份子", "请客", "请吃饭", "借给",
        "借出", "捐款", "捐", "罚款", "还款", "还了", "还信用卡", "还花呗",
        "转了", "转给", "给了", "扣款", "扣费", "扣了", "打赏",
    )

    fun parse(rawInput: String, context: ParseContext, source: EntrySource = EntrySource.TEXT): ParseResult {
        val transcript = rawInput.trim()
        if (transcript.isEmpty()) return ParseResult.Failure(EMPTY_INPUT_MESSAGE, transcript)

        val normalized = normalizeText(transcript, source)
        if (FOREIGN_CURRENCY_WORDS.any { normalized.contains(it) }) {
            return ParseResult.Failure(FOREIGN_CURRENCY_MESSAGE, transcript)
        }
        val today = DateTimes.today(context.zone, context.now)
        val rawClauses = normalized.replace(UNIT_PRICE_BEFORE_TOTAL, "")
            .split(TOP_SPLIT_REGEX)
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        val clauses = mutableListOf<String>()
        for (clause in rawClauses) {
            val compact = removeWhitespace(clause)
            // Keep a spoken instruction after a pause with the preceding entry.
            if (clauses.isNotEmpty() && CATEGORY_COMMANDS.any { compact.startsWith(it) } &&
                extractTrailingCategoryHint(compact, context.categories)?.second == compact
            ) {
                clauses[clauses.lastIndex] += compact
            } else if (clauses.isNotEmpty() && isModelOnlyChunk(clauses.last()) && isPriceOnly(compact)) {
                // Preserve the gap between model and price, just like "小米14 3000元".
                clauses[clauses.lastIndex] += TOKEN_SEP + compact
            } else {
                clauses += expandWhitespaceClauses(clause, today)
            }
        }

        var inheritedDate: LocalDate? = null
        var pendingTopic = ""
        var dateWasMentioned = false
        var sawPromotion = false
        var promoBlocked = false
        val drafts = mutableListOf<EntryDraft>()
        val totalDraftIndices = mutableListOf<Int>()

        for (clause in clauses) {
            val compact = removeWhitespace(clause)
            if (compact.isEmpty()) continue
            val dateResult = extractDate(compact, today)
            if (dateResult.date != null) {
                if (dateResult.date != (inheritedDate ?: today)) pendingTopic = ""
                inheritedDate = dateResult.date
                dateWasMentioned = true
            }
            val protected = protectClause(dateResult.remaining)
            if (protected.sawPromotion) sawPromotion = true
            var text = protected.text
            if (text.isEmpty()) {
                if (protected.sawPromotion) promoBlocked = true
                continue
            }

            // Trailing explicit category instruction: "午饭25记工作餐" / "稿费800记兼职".
            val explicitHint = extractTrailingCategoryHint(text, context.categories)
            val categoryHintId = explicitHint?.first
            if (explicitHint != null) {
                text = text.removeSuffix(explicitHint.second).trim()
            }
            if (text.isEmpty()) {
                if (protected.sawPromotion) promoBlocked = true
                continue
            }

            val spans = findAmountSpans(text)
            if (spans.isEmpty()) {
                if (protected.sawPromotion) promoBlocked = true
                // SenseVoice often inserts a comma before the price ("两杯奶茶，一共28块").
                // Carry an unpriced topic once. Filler-only pauses don't replace the topic.
                val topic = cleanMatchText(text)
                if (topic.isNotBlank() && !AMOUNT_ONLY_PREFIX.matches(topic) && topic !in LEADING_FILLERS) {
                    // A second pause can separate the receipt verb from its object and price.
                    pendingTopic = if (pendingTopic in RECEIPT_CUES && topic !in RECEIPT_CUES) {
                        pendingTopic + text
                    } else text
                }
                continue
            }

            val segments = splitByAmountSpans(text, spans)
            val topic = pendingTopic
            pendingTopic = ""
            for ((index, segment) in segments.withIndex()) {
                val effectiveDate = inheritedDate ?: today
                val occurredAt = resolveOccurredAt(effectiveDate, today, context.now, context.zone)
                val item = segment.text.removeRange(segment.span.start, segment.span.end)
                val prefix = if (index == 0 && topic.isNotEmpty() &&
                    (topic in RECEIPT_CUES || AMOUNT_ONLY_PREFIX.matches(cleanMatchText(item)) || item in RECEIPT_CUES)
                ) topic else ""
                val withoutAmount = prefix + item
                val matchText = cleanMatchText(withoutAmount)
                // A price-only self-correction updates just the last draft. Never fold a
                // different item or a different calendar day into the previous purchase.
                val previous = drafts.lastOrNull()
                if (previous != null && PRICE_CORRECTION.matches(matchText) &&
                    DateTimes.toLocalDate(previous.occurredAt, context.zone) == effectiveDate
                ) {
                    drafts[drafts.lastIndex] = previous.copy(
                        amountCents = segment.span.cents,
                        rawText = previous.rawText + "，" + prefix + segment.text,
                    )
                    continue
                }
                var note = cleanNote(withoutAmount)
                val hintCategory = if (index == segments.lastIndex && categoryHintId != null) {
                    context.categories.firstOrNull { it.id == categoryHintId }
                } else null
                val type = hintCategory?.type ?: detectDirection(matchText, context.categories)
                val classification: CategorySuggestion
                if (hintCategory != null) {
                    classification = CategorySuggestion(hintCategory.id, "提及分类「${hintCategory.name}」")
                } else {
                    classification = classify(matchText, note, type, context, source)
                }
                if (classification.reason.startsWith("提及分类")) {
                    val name = context.categories.firstOrNull { it.id == classification.categoryId }?.name
                    if (!name.isNullOrBlank()) note = stripExplicitCategorySuffix(note, name)
                }
                val rawText = prefix + segment.text
                if (TOTAL_PREFIX_REGEX.containsMatchIn(rawText) && AMOUNT_ONLY_PREFIX.matches(matchText)) {
                    totalDraftIndices.add(drafts.size)
                }
                drafts.add(
                    EntryDraft(
                        type = type,
                        amountCents = segment.span.cents,
                        categoryId = classification.categoryId,
                        note = note,
                        occurredAt = occurredAt,
                        source = source,
                        rawText = rawText,
                        autoClassified = classification.categoryId.isNotEmpty(),
                        classificationReason = classification.reason,
                        categoryNeedsReview = classification.needsReview,
                        dateInferred = dateWasMentioned && inheritedDate != null,
                    )
                )
            }
        }

        // "午饭25，晚饭30，一共花了55": when itemized entries exist, the stated total is a summary,
        // not a third purchase. Keep the total only when it is the only amount in the utterance.
        if (totalDraftIndices.isNotEmpty() && totalDraftIndices.size < drafts.size) {
            val drop = totalDraftIndices.toSet()
            val kept = drafts.filterIndexed { index, _ -> index !in drop }
            drafts.clear()
            drafts.addAll(kept)
        }

        if (drafts.isEmpty() || promoBlocked) {
            return ParseResult.Failure(
                if (sawPromotion || promoBlocked) PROMOTION_MESSAGE else NO_AMOUNT_MESSAGE,
                transcript,
            )
        }
        return ParseResult.Success(drafts, transcript)
    }

    private data class ProtectedClause(val text: String, val sawPromotion: Boolean)

    private fun protectClause(text: String): ProtectedClause {
        var s = text
        var sawPromotion = false
        for (regex in PROMOTION_REGEXES) {
            if (regex.containsMatchIn(s)) {
                sawPromotion = true
                s = regex.replace(s, "")
            }
        }
        s = REFERENCE_PRICE_REGEX.replace(s, "")
        s = BALANCE_REGEX.replace(s, "")
        // Payment-method / politeness noise at clause boundaries must not hide a bare amount:
        // "午饭25微信支付", "交房租2000微信", "昨天午饭25谢谢".
        var trimmed = s.trim()
        var changed = true
        while (changed) {
            changed = false
            for (prefix in PAYMENT_PREFIX_NOISE) {
                if (trimmed.startsWith(prefix) && trimmed.length > prefix.length) {
                    trimmed = trimmed.substring(prefix.length).trim()
                    changed = true
                    break
                }
            }
            for (suffix in PAYMENT_SUFFIX_NOISE) {
                if (trimmed.endsWith(suffix) && trimmed.length > suffix.length) {
                    trimmed = trimmed.removeSuffix(suffix).trim()
                    changed = true
                    break
                }
            }
        }
        return ProtectedClause(trimmed, sawPromotion)
    }

    /** Returns (categoryId, matchedSuffix) when the utterance ends with "记到/记/分类 + 分类名". */
    private fun extractTrailingCategoryHint(text: String, categories: List<Category>): Pair<String, String>? {
        val sorted = categories.sortedByDescending { it.name.length }
        for (category in sorted) {
            if (category.name.isBlank()) continue
            val baseName = category.name.lowercase()
            for (prefix in CATEGORY_COMMANDS) {
                val suffix = prefix + baseName
                if (text.endsWith(suffix)) {
                    return category.id to suffix
                }
            }
        }
        return null
    }

    private fun stripExplicitCategorySuffix(note: String, name: String): String {
        var s = note
        for (prefix in CATEGORY_COMMANDS) {
            val suffix = prefix + name
            if (s.endsWith(suffix)) {
                s = s.removeSuffix(suffix)
                break
            }
        }
        return s.trim()
    }

    data class CategorySuggestion(
        val categoryId: String,
        val reason: String,
        val needsReview: Boolean = false,
    )

    /** Re-runs classification for a given direction (used when toggling 支出/收入 in preview). */
    fun suggestCategory(
        text: String,
        type: EntryType,
        context: ParseContext,
        source: EntrySource = EntrySource.TEXT,
    ): CategorySuggestion {
        val cleaned = cleanMatchText(text)
        val note = cleanNote(text)
        return classify(cleaned, note, type, context, source)
    }

    // ---------------------------------------------------------------------------------------------
    // Normalisation & clause splitting
    // ---------------------------------------------------------------------------------------------

    private fun normalizeText(raw: String, source: EntrySource): String {
        val sb = StringBuilder(raw.length)
        for (ch in raw) {
            when (ch) {
                in '０'..'９' -> sb.append('0' + (ch - '０'))
                in 'Ａ'..'Ｚ' -> sb.append(('A' + (ch - 'Ａ')))
                in 'ａ'..'ｚ' -> sb.append(('a' + (ch - 'ａ')))
                '．' -> sb.append('.')
                '。' -> sb.append('。')
                '；' -> sb.append(';')
                '：' -> sb.append(':')
                '￥' -> sb.append('¥')
                '　' -> sb.append(' ')
                else -> sb.append(ch)
            }
        }
        // Typed full-width thousands separators are common. Voice commas mark pauses.
        val text = CLOCK_WITH_MINUTES.replace(sb.toString(), "")
        val grouped = if (source == EntrySource.VOICE) text else FULL_WIDTH_GROUPED_NUMBER.replace(text) {
            if (isProductModelNumber(text, it.range.first)) it.value else it.value.replace('，', ',')
        }
        val decimals = SPOKEN_DECIMAL.replace(grouped) { match ->
            "." + match.groupValues[1].map { numericDigitValue(it) }.joinToString("")
        }
        // "几百块" / "几十块": treat 几 as an approximate 一 so the numeral parser can read it.
        val normalized = Regex("几(?=[十百千万])").replace(decimals, "一")
        return normalized.lowercase()
    }

    private fun removeWhitespace(text: String): String = text.filterNot { it.isWhitespace() }

    private fun joinSpacedDateAndUnitTokens(clause: String): String {
        var s = clause
        s = SPACE_BEFORE_DATE_PART.replace(s, "")
        s = SPACE_AFTER_MONTH.replace(s, "")
        s = SPACE_BEFORE_UNIT.replace(s, "")
        s = SPACE_AFTER_UNIT.replace(s, "")
        return s
    }

    private fun isUnitPriceToken(token: String): Boolean =
        token.length == 2 && token[0] == '一' && token[1] in "个杯件瓶袋盒包份张本支双套台部只条根颗粒次位斤两克升米里层楼碗盘串顿份间把副幅枚"

    /** A number token may glue onto the previous word only when that word isn't a model name/number. */
    private fun canAbsorbNumberToken(previous: String): Boolean {
        val p = previous.trimEnd(TOKEN_SEP)
        if (p.isEmpty()) return false
        val last = p.last()
        if (last.isAsciiDigit() || last.isAsciiLetter()) return false
        return PRODUCT_MODEL_MARKERS.none { p.endsWith(it) }
    }

    private fun expandWhitespaceClauses(clause: String, today: LocalDate): List<String> {
        if (clause.none { it.isWhitespace() }) return listOf(clause)
        val prepared = joinSpacedDateAndUnitTokens(clause)
        val tokens = prepared.trim().split(WS).filter { it.isNotEmpty() }
        if (tokens.size < 2) return listOf(removeWhitespace(prepared))

        val merged = mutableListOf<String>()
        for (token in tokens) {
            when {
                token in CLAUSE_CONJUNCTIONS -> Unit
                merged.isNotEmpty() && token in CURRENCY_ONLY_TOKENS -> {
                    merged[merged.lastIndex] = merged.last() + token
                }
                merged.isNotEmpty() && (isPureNumberToken(token) || isUnitPriceToken(token)) &&
                    canAbsorbNumberToken(merged.last()) -> {
                    merged[merged.lastIndex] = merged.last() + token
                }
                else -> merged.add(token)
            }
        }

        if (merged.size == 1) return merged

        // Only trust whitespace splitting when every chunk independently parses to an amount.
        // Otherwise keep token boundaries as separators so numbers across spaces ("iPhone15 8000元")
        // never merge, and let the normal scanner work through the clause.
        val allHaveAmount = merged.all { chunk ->
            val withoutDate = extractDate(chunk, today).remaining
            withoutDate.isNotEmpty() && !isModelOnlyChunk(withoutDate) && findAmountSpans(withoutDate).isNotEmpty()
        }
        return if (allHaveAmount) {
            merged
        } else {
            listOf(tokens.joinToString(TOKEN_SEP.toString()))
        }
    }

    private fun isPureNumberToken(token: String): Boolean {
        val compact = removeWhitespace(token)
        if (compact.isEmpty()) return false
        if (compact.all { it.isAsciiDigit() || it == '.' }) return compact.any { it.isAsciiDigit() }
        return compact.all { it in CN_NUM_CHARS || it in "十百千万亿" } && compact.any { it in CN_DIGITS }
    }

    // ---------------------------------------------------------------------------------------------
    // Date extraction
    // ---------------------------------------------------------------------------------------------

    private data class DateExtraction(val date: LocalDate?, val remaining: String)

    private data class DateCandidate(val start: Int, val end: Int, val date: LocalDate)

    private fun extractDate(text: String, today: LocalDate): DateExtraction {
        val candidates = mutableListOf<DateCandidate>()

        for ((word, offset) in RELATIVE_DATES) {
            val index = text.indexOf(word)
            if (index >= 0) {
                candidates.add(DateCandidate(index, index + word.length, today.plusDays(offset)))
            }
        }

        for (match in EXPLICIT_DATE_ARABIC.findAll(text)) {
            val year = match.groupValues[1].toIntOrNull() ?: continue
            val month = match.groupValues[2].toIntOrNull() ?: continue
            val day = match.groupValues[3].toIntOrNull() ?: continue
            val date = safeDate(year, month, day) ?: continue
            candidates.add(DateCandidate(match.range.first, match.range.last + 1, date))
        }

        for (match in EXPLICIT_DATE_MONTH_DAY.findAll(text)) {
            val month = match.groupValues[1].toIntOrNull() ?: continue
            val day = match.groupValues[2].toIntOrNull() ?: continue
            val date = resolveMonthDay(month, day, today) ?: continue
            candidates.add(DateCandidate(match.range.first, match.range.last + 1, date))
        }

        for (match in EXPLICIT_DATE_CHINESE.findAll(text)) {
            val month = parseChineseInteger(match.groupValues[1])?.takeIf { it in 1L..12L }?.toInt() ?: continue
            val day = parseChineseInteger(match.groupValues[2])?.takeIf { it in 1L..31L }?.toInt() ?: continue
            val date = resolveMonthDay(month, day, today) ?: continue
            candidates.add(DateCandidate(match.range.first, match.range.last + 1, date))
        }

        if (candidates.isEmpty()) return DateExtraction(null, text)

        // Prefer the most specific mention when spans overlap ("大前天" over "前天", full date over
        // "12月1日") and the rightmost mention when several dates appear
        // ("今天帮我记昨天午饭25" -> yesterday).
        val distinct = candidates.filter { c ->
            candidates.none { other ->
                other !== c && other.start <= c.start && other.end >= c.end &&
                    (other.start < c.start || other.end > c.end)
            }
        }
        val best = distinct.sortedWith(
            compareBy<DateCandidate> { it.start }.thenByDescending { it.end - it.start }
        ).last()
        val remaining = text.removeRange(best.start, best.end)
        return DateExtraction(best.date, remaining)
    }

    private fun safeDate(year: Int, month: Int, day: Int): LocalDate? = try {
        LocalDate.of(year, month, day)
    } catch (_: Exception) {
        null
    }

    private fun resolveMonthDay(month: Int, day: Int, today: LocalDate): LocalDate? {
        if (month !in 1..12 || day !in 1..31) return null
        val currentYear = safeDate(today.year, month, day) ?: return null
        // A month-day later than today is treated as last year's occurrence (ledgers are historical).
        return if (currentYear.isAfter(today)) {
            safeDate(today.year - 1, month, day)
        } else {
            currentYear
        }
    }

    private fun resolveOccurredAt(date: LocalDate, today: LocalDate, now: Long, zone: ZoneId): Long =
        if (date == today) {
            now
        } else {
            date.atTime(LocalTime.NOON).atZone(zone).toInstant().toEpochMilli()
        }

    // ---------------------------------------------------------------------------------------------
    // Amount scanning
    // ---------------------------------------------------------------------------------------------

    data class AmountSpan(val start: Int, val end: Int, val cents: Long, val explicit: Boolean)

    private data class RawAmount(val start: Int, val end: Int, val cents: Long, val explicit: Boolean)

    private data class NumberCore(val value: BigDecimal, val end: Int)

    private data class CurrencyResult(val value: BigDecimal, val end: Int)

    private data class MinorResult(val extraCents: Long, val end: Int)

    private data class DigitToken(val value: Int, val digits: String, val end: Int)

    private data class Segment(val text: String, val span: AmountSpan)

    private fun findAmountSpans(text: String): List<AmountSpan> {
        val strict = mutableListOf<AmountSpan>()
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            val raw: RawAmount? = when {
                ch == '¥' -> scanWithPrefix(text, i)
                ch.isAsciiDigit() -> scanArabicAmount(text, i)
                ch in CN_NUM_CHARS -> scanChineseAmount(text, i)
                else -> null
            }
            if (raw != null && raw.cents > 0) {
                strict.add(AmountSpan(raw.start, raw.end, raw.cents, raw.explicit))
                i = raw.end.coerceAtLeast(i + 1)
            } else {
                i++
            }
        }
        if (strict.isEmpty()) return strict

        // "午饭25打车18" / "收入工资8000和奖金1000" / "午饭25块打车18买水3": some bare amounts sit
        // mid-clause between accepted spans, so strict scanning alone drops them. Mask accepted spans
        // and look for additional item+amount pairs in the gaps.
        val masked = StringBuilder(text)
        for (span in strict) {
            for (idx in span.start until span.end) masked.setCharAt(idx, TOKEN_SEP)
        }
        val loose = findLooseBareSpans(masked.toString())
        if (loose.isEmpty()) return strict
        val combined = (strict + loose).sortedBy { it.start }
        return if (isPlausibleLooseSplit(text, combined)) combined else strict
    }

    private fun findLooseBareSpans(text: String): List<AmountSpan> {
        val result = mutableListOf<AmountSpan>()
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            val raw: RawAmount? = when {
                ch.isAsciiDigit() -> scanLooseArabic(text, i)
                ch in CN_NUM_CHARS -> scanLooseChinese(text, i)
                else -> null
            }
            if (raw != null && raw.cents > 0) {
                result.add(AmountSpan(raw.start, raw.end, raw.cents, explicit = false))
                i = raw.end.coerceAtLeast(i + 1)
            } else {
                i++
            }
        }
        return result
    }

    private fun scanLooseArabic(text: String, start: Int): RawAmount? {
        if (start > 0) {
            val prev = text[start - 1]
            if (prev.isAsciiLetter() || prev.isAsciiDigit() || prev == '.' || prev == '/' || prev == ':' || prev == '-' || prev == '第') return null
        }
        val core = parseArabicCore(text, start) ?: return null
        return finishLooseCandidate(text, start, core, requireMultiChar = false)
    }

    private fun scanLooseChinese(text: String, start: Int): RawAmount? {
        if (start > 0) {
            val prev = text[start - 1]
            if (prev.isAsciiLetter() || prev == '第' || prev in CN_NUM_CHARS) return null
        }
        val core = parseChineseCore(text, start) ?: return null
        // A single Chinese digit mid-sentence is usually part of a word (五花肉, 三明治, 一点点).
        val runLength = text.substring(start, core.end).count { it in CN_NUM_CHARS }
        return finishLooseCandidate(text, start, core, requireMultiChar = runLength < 2)
    }

    private fun finishLooseCandidate(
        text: String,
        start: Int,
        core: NumberCore,
        requireMultiChar: Boolean,
    ): RawAmount? {
        // Currency-marked amounts are handled by the strict pass.
        if (parseCurrency(text, core.end, core.value) != null) return null
        val nextIndex = nextSignificantIndex(text, core.end)
        if (nextIndex >= text.length) return null
        val next = text[nextIndex]
        if (next.isAsciiLetter()) return null
        if (isBareExcludedAt(text, nextIndex)) return null
        if (isProductModelNumber(text, start)) return null
        val rawDigits = text.substring(start, core.end)
        if (rawDigits.all { it.isAsciiDigit() || it == ',' }) {
            if (rawDigits.replace(",", "") in LOOSE_IGNORE_NUMBERS) return null
        }
        if (requireMultiChar && rawDigits.all { it in CN_NUM_CHARS } && rawDigits.length < 2) return null
        val cents = toCents(core.value) ?: return null
        // Require some meaningful text before the number (e.g. "午饭" before 25).
        val before = text.substring(0, start).filter { it.isLetterOrDigit() }
        if (before.length < 2) return null
        return RawAmount(start, core.end, cents, explicit = false)
    }

    private fun isPriceOnly(text: String): Boolean {
        val price = findAmountSpans(text).singleOrNull() ?: return false
        return AMOUNT_ONLY_PREFIX.matches(text.removeRange(price.start, price.end))
    }

    /** "小米14" / "苹果15" as a whitespace-separated chunk is a model prefix, not a price. */
    private fun isModelOnlyChunk(chunk: String): Boolean {
        var digitsStart = chunk.length
        while (digitsStart > 0 && chunk[digitsStart - 1].isAsciiDigit()) digitsStart--
        if (digitsStart == 0 || digitsStart == chunk.length) return false
        return isProductModelNumber(chunk, digitsStart)
    }

    private fun isProductModelNumber(text: String, start: Int): Boolean {
        val before = text.substring(0, start).trimEnd(TOKEN_SEP).trimEnd().lowercase()
        return PRODUCT_MODEL_MARKERS.any { marker -> before.endsWith(marker) }
    }

    private fun isPlausibleLooseSplit(text: String, spans: List<AmountSpan>): Boolean {
        if (spans.size < 2) return false
        for (index in 0 until spans.size - 1) {
            val a = spans[index]
            val b = spans[index + 1]
            if (a.end > b.start) return false
            val gap = text.substring(a.end, b.start)
            val cleaned = stripLooseConnectors(gap).filter { it.isLetterOrDigit() }
            if (cleaned.length < 2) return false
        }
        return true
    }

    private fun stripLooseConnectors(text: String): String {
        var s = text
        var changed = true
        while (changed) {
            changed = false
            for (connector in listOf("还有", "然后", "另外", "以及", "加上", "接着", "顺便", "和", "及", "与", "再", "加", "再买", "又")) {
                if (s.startsWith(connector)) {
                    if (connector == "加" && s.startsWith("加油")) break
                    if (connector == "和" && s.startsWith("和牛")) break
                    s = s.substring(connector.length)
                    changed = true
                    break
                }
            }
        }
        return s
    }

    private fun splitByAmountSpans(text: String, spans: List<AmountSpan>): List<Segment> {
        if (spans.size == 1) {
            return listOf(Segment(text, spans[0]))
        }
        val segments = mutableListOf<Segment>()
        var cursor = 0
        for (index in spans.indices) {
            val span = spans[index]
            val end = if (index == spans.lastIndex) text.length else span.end
            var chunk = text.substring(cursor, end)
            var localStart = span.start - cursor
            var localEnd = span.end - cursor
            if (index > 0) {
                for (connector in listOf("还有", "然后", "另外", "以及", "和", "及", "与", "再", "加")) {
                    if (chunk.startsWith(connector)) {
                        if (connector == "加" && chunk.startsWith("加油")) break
                        if (connector == "和" && chunk.startsWith("和牛")) break
                        chunk = chunk.substring(connector.length)
                        localStart -= connector.length
                        localEnd -= connector.length
                        break
                    }
                }
            }
            val localSpan = AmountSpan(
                start = localStart,
                end = localEnd,
                cents = span.cents,
                explicit = span.explicit,
            )
            segments.add(Segment(chunk, localSpan))
            cursor = end
        }
        return segments
    }

    private fun scanWithPrefix(text: String, at: Int): RawAmount? {
        if (at + 1 >= text.length) return null
        val start = at + 1
        val core = when {
            text[start].isAsciiDigit() -> parseArabicCore(text, start) ?: return null
            text[start] in CN_NUM_CHARS -> parseChineseCore(text, start) ?: return null
            else -> return null
        }
        var value = core.value
        var end = core.end
        val currency = parseCurrency(text, end, value)
        if (currency != null) {
            value = currency.value
            end = currency.end
        }
        val cents = toCents(value) ?: return null
        return RawAmount(at, end, cents, explicit = true)
    }

    private fun scanArabicAmount(text: String, start: Int): RawAmount? {
        if (start > 0) {
            val prev = text[start - 1]
            // Reject digits glued to a product name or to another digit that was already evaluated.
            if (prev.isAsciiLetter() || prev.isAsciiDigit() || prev == '.' || prev == '/' || prev == ':' || prev == '-') return null
            if (prev == '第') return null
        }
        val core = parseArabicCore(text, start) ?: return null
        return finishNumericCandidate(text, start, core)
    }

    private fun finishNumericCandidate(text: String, start: Int, core: NumberCore): RawAmount? {
        val hasApprox = core.end < text.length && text[core.end] in "多来几"
        var currency = parseCurrency(text, core.end, core.value)
        if (currency == null && hasApprox) {
            currency = parseCurrency(text, core.end + 1, core.value)
        }
        if (currency != null) {
            val cents = toCents(currency.value) ?: return null
            return RawAmount(start, currency.end, cents, explicit = true)
        }
        val rawNumber = text.substring(start, core.end)
        // Long bare digit strings are usually order numbers, phone numbers or model numbers.
        if (rawNumber.all { it.isAsciiDigit() || it == ',' } && rawNumber.replace(",", "").length >= 7) {
            return null
        }
        // Digits that are part of a product model ("小米14", "苹果15") are not prices, unless the
        // phrase is explicitly a unit-price construction ("苹果25一斤").
        val nextAfterNumber = nextSignificantIndex(text, core.end)
        val isAtValueEnd = isBareValueEnd(text, core.end)
        if (!isAtValueEnd && !followedByUnitPriceSuffix(text, nextAfterNumber) && isProductModelNumber(text, start)) {
            return null
        }
        // A lone Chinese digit right after 买/花 is usually the first character of an item word
        // (买五花肉, 买三明治, 买二手书); it may only count as an amount at value end or with a unit.
        val singleChineseDigit = rawNumber.length == 1 && rawNumber[0] in "一二两三四五六七八九"
        if (!acceptBareAmount(text, start, core.end, allowCue = !singleChineseDigit)) return null
        val spanEnd = if (hasApprox && isBareValueEnd(text, core.end + 1)) core.end + 1 else core.end
        val cents = toCents(core.value) ?: return null
        return RawAmount(start, spanEnd, cents, explicit = false)
    }

    private fun parseArabicCore(text: String, start: Int): NumberCore? {
        var i = start
        val digits = StringBuilder()
        var dotSeen = false
        var hasDigit = false
        while (i < text.length) {
            val c = text[i]
            when {
                c.isAsciiDigit() -> {
                    digits.append(c)
                    hasDigit = true
                    i++
                }
                c == ',' && hasDigit && i + 1 < text.length && text[i + 1].isAsciiDigit() -> i++
                c == '.' && !dotSeen && hasDigit && i + 1 < text.length && text[i + 1].isAsciiDigit() -> {
                    dotSeen = true
                    digits.append('.')
                    i++
                }
                else -> break
            }
        }
        if (!hasDigit) return null
        var value = digits.toString().toBigDecimalOrNull() ?: return null
        var magnitudeUnit: Long? = null
        if (i < text.length && text[i] in "万千百") {
            val unit = when (text[i]) {
                '万' -> 10_000L
                '千' -> 1_000L
                else -> 100L
            }
            value = value.multiply(BigDecimal(unit))
            magnitudeUnit = unit
            var zeroBreak = false
            i++
            while (i < text.length) {
                if (text[i] == '零' || text[i] == '〇') {
                    zeroBreak = true
                    magnitudeUnit = 1L
                    i++
                    continue
                }
                if (text[i].isAsciiDigit()) {
                    var j = i
                    while (j < text.length && (text[j].isAsciiDigit() || text[j] == ',')) j++
                    val run = text.substring(i, j).replace(",", "")
                    val nextUnit = if (j < text.length && text[j] in "千百十") unitOf(text[j]) else null
                    val number = run.toBigDecimalOrNull() ?: break
                    if (nextUnit != null && (zeroBreak || (magnitudeUnit != null && nextUnit < magnitudeUnit))) {
                        value = value.add(number.multiply(BigDecimal(nextUnit)))
                        magnitudeUnit = nextUnit
                        zeroBreak = false
                        i = j + 1
                        continue
                    }
                    if (!zeroBreak && run.length == 1 && magnitudeUnit != null && magnitudeUnit >= 100L) {
                        value = value.add(number.multiply(BigDecimal(magnitudeUnit / 10L)))
                    } else {
                        value = value.add(number)
                    }
                    i = j
                    break
                } else if (text[i] in CN_DIGITS && text[i] !in "零〇") {
                    val digit = CN_DIGITS[text[i]]!!
                    val nextUnitIndex = i + 1
                    val nextUnit = if (nextUnitIndex < text.length && text[nextUnitIndex] in "千百十") {
                        unitOf(text[nextUnitIndex])
                    } else {
                        null
                    }
                    if (nextUnit != null && (zeroBreak || (magnitudeUnit != null && nextUnit < magnitudeUnit))) {
                        value = value.add(BigDecimal(digit * nextUnit))
                        magnitudeUnit = nextUnit
                        zeroBreak = false
                        i = nextUnitIndex + 1
                        continue
                    }
                    if (zeroBreak) {
                        value = value.add(BigDecimal(digit))
                        i++
                        break
                    }
                    if (magnitudeUnit != null && magnitudeUnit >= 100L) {
                        value = value.add(BigDecimal(digit * (magnitudeUnit / 10L)))
                        magnitudeUnit /= 10L
                        i++
                        continue
                    }
                    break
                } else {
                    break
                }
            }
        }
        return NumberCore(value, i)
    }

    private fun scanChineseAmount(text: String, start: Int): RawAmount? {
        if (start > 0) {
            val prev = text[start - 1]
            // Only begin at the first character of a Chinese numeral run.
            if (prev.isAsciiLetter() || prev == '第' || prev in CN_NUM_CHARS) return null
        }
        val core = parseChineseCore(text, start) ?: return null
        return finishNumericCandidate(text, start, core)
    }

    private fun parseChineseCore(text: String, start: Int): NumberCore? {
        var i = start
        val chars = StringBuilder()
        while (i < text.length && text[i] in CN_NUM_CHARS) {
            chars.append(text[i])
            i++
        }
        if (chars.isEmpty()) return null
        val integerText = chars.toString()
        val integerValue = parseChineseInteger(integerText) ?: return null
        var value = integerValue.toBigDecimal()

        if (i < text.length && text[i] == '点' && i + 1 < text.length && isNumericDigitChar(text[i + 1])) {
            var j = i + 1
            val frac = StringBuilder()
            while (j < text.length && isNumericDigitChar(text[j]) && frac.length < 4) {
                frac.append(numericDigitValue(text[j]))
                j++
            }
            if (frac.isNotEmpty()) {
                value = value.add(BigDecimal("0.$frac"))
                i = j
            }
        }
        return NumberCore(value, i)
    }

    private fun parseChineseInteger(chars: String): Long? {
        if (chars.isEmpty()) return null
        var result = 0L
        var section = 0L
        var number = 0L
        var lastUnit = 1L
        var lastScopeResult = false
        var zeroPending = false
        var sawAny = false
        for (c in chars) {
            if (c == '零' || c == '〇') {
                zeroPending = true
                number = 0L
                sawAny = true
                continue
            }
            val digit = CN_DIGITS[c]
            if (digit != null) {
                number = digit.toLong()
                sawAny = true
                continue
            }
            val smallUnit = CN_SMALL_UNITS[c]
            if (smallUnit != null) {
                if (number == 0L && smallUnit == 10L) number = 1L
                if (number == 0L) return null
                section += number * smallUnit
                number = 0L
                lastUnit = smallUnit
                lastScopeResult = false
                zeroPending = false
                sawAny = true
                continue
            }
            if (c == '万') {
                // Colloquial "两百五万" = 250万, not 205万; "两百零五万" keeps 205万.
                if (!zeroPending && number in 1L..9L && lastUnit >= 100L && section > 0L) {
                    section += number * (lastUnit / 10L)
                } else {
                    section += number
                }
                number = 0L
                section *= 10_000L
                result += section
                section = 0L
                lastUnit = 10_000L
                lastScopeResult = true
                zeroPending = false
                sawAny = true
                continue
            }
            if (c == '亿') {
                result = (result + section + number) * 100_000_000L
                section = 0L
                number = 0L
                lastUnit = 100_000_000L
                lastScopeResult = true
                zeroPending = false
                sawAny = true
                continue
            }
            return null
        }
        if (!sawAny) return null
        if (number != 0L) {
            when {
                zeroPending -> {
                    if (lastScopeResult) result += number else section += number
                }
                lastUnit == 1L || lastUnit == 10L -> section += number
                lastUnit >= 100L -> {
                    val add = number * (lastUnit / 10L)
                    if (lastScopeResult) result += add else section += add
                }
                else -> section += number
            }
        }
        val total = result + section
        if (total < 0L || total > 9_999_999_999_999L) return null
        return total
    }

    private fun parseCurrency(text: String, start: Int, base: BigDecimal): CurrencyResult? {
        if (start >= text.length) return null
        return when {
            text.startsWith("块钱", start) -> parseMajorCurrency(text, start + 2, base)
            text.startsWith("rmb", start) -> parseMajorCurrency(text, start + 3, base)
            text[start] == '元' || text[start] == '圆' -> parseMajorCurrency(text, start + 1, base)
            text[start] == '块' -> {
                if (isBlockCurrency(text, start + 1)) parseMajorCurrency(text, start + 1, base) else null
            }
            text[start] == '毛' -> parseDirectMinor(text, start + 1, base)
            text.startsWith("分钱", start) -> CurrencyResult(base.movePointLeft(2), start + 2)
            text[start] == '角' -> {
                if (isJiaoCurrency(text, start + 1)) parseDirectMinor(text, start + 1, base) else null
            }
            else -> null
        }
    }

    private val BLOCK_MEASURE_NOUN_STARTS = listOf(
        "蛋糕", "肉", "糖", "糖果", "巧克力", "手表", "表", "布", "布料", "砖", "砖头", "石头", "豆腐",
        "饼", "月饼", "橡皮", "橡皮擦", "肥皂", "香皂", "玻璃", "木头", "木板", "骨头", "奶酪",
        "黄油", "芝士", "饼干", "西瓜", "南瓜", "冬瓜", "面包", "糕点", "年糕", "发糕", "地",
        "田", "三明治", "寿司", "披萨", "鸡排", "牛排", "猪排", "鱼排", "羊排", "肉排", "排骨",
        "炸鸡", "炸串", "鸡翅", "鸡腿", "五花肉", "五花", "里脊", "鱼", "鱼肉", "虾", "水果",
        "电池", "镜子", "镜", "玉", "金", "铁", "银", "铜", "纸", "皮", "皮革", "毛毯",
        "地毯", "毛巾", "抹布", "海绵", "画", "匾", "碑", "瓷砖", "地板", "黑板", "白板",
        "香肠", "火腿", "腊肉", "培根", "牛排", "汉堡", "热狗", "蛋糕卷", "奶酪块",
    )

    private val AFTER_BLOCK_MINOR_ALLOWED_CONTENT = "买吃喝打坐交充付给去看用住行玩做包发收转的"

    private fun isBlockCurrency(text: String, afterBlock: Int): Boolean {
        if (afterBlock >= text.length) return true
        val next = text[afterBlock]
        if (next == '儿') return false
        if (next == '钱' || next == '毛' || next == '角' || next == '分' || next == '半' || next == '零' || next == '〇') return true
        if (next in "整左右上下吧啊呀呢哦嘛哈啦了多来") return true
        if (next in "，,。.；;！!？?、和及与再加") return true
        if (isNumericDigitChar(next)) {
            if (BLOCK_MEASURE_NOUN_STARTS.any { text.startsWith(it, afterBlock) }) return false
            // "一块五花肉" / "一块三明治" are measure phrases: a digit followed by a content noun.
            // "十二块五买咖啡" / "一块五的咖啡" / "十块一斤" stay currency.
            var digitEnd = afterBlock
            if (next.isAsciiDigit()) {
                while (digitEnd < text.length && text[digitEnd].isAsciiDigit() && digitEnd - afterBlock < 2) digitEnd++
            } else {
                digitEnd = afterBlock + 1
            }
            if (digitEnd >= text.length) return true
            val afterDigit = text[digitEnd]
            if (afterDigit in "毛角分钱整左右上下吧啊呀呢哦嘛哈啦了多来") return true
            if (isNumericDigitChar(afterDigit)) return true
            if (afterDigit in MEASURE_AFTER_DIGIT) return true
            if (afterDigit in AFTER_BLOCK_MINOR_ALLOWED_CONTENT) return true
            // A run-on next item can follow a spoken decimal ("早餐8块5午饭20").
            return text.substring(digitEnd + 1).any { it.isAsciiDigit() || it in CN_NUM_CHARS }
        }
        if (BLOCK_MEASURE_NOUN_STARTS.any { text.startsWith(it, afterBlock) }) return false
        return true
    }

    private fun parseMajorCurrency(text: String, afterUnit: Int, base: BigDecimal): CurrencyResult {
        var end = afterUnit
        var value = base
        if (end < text.length && text[end] == '钱') end++
        if (end < text.length && text[end] == '半') {
            return CurrencyResult(value.add(BigDecimal("0.5")), end + 1)
        }
        val minor = parseMinorAfterMajor(text, end)
        if (minor != null) {
            value = value.add(BigDecimal(minor.extraCents).movePointLeft(2))
            end = minor.end
        }
        if (end < text.length && text[end] in "多来" && isBareValueEnd(text, end + 1)) {
            end++
        }
        return CurrencyResult(value, end)
    }

    /** 角 is also a common noun character (八角, 三角尺), so require a currency-like follow context. */
    private fun isJiaoCurrency(text: String, afterJiao: Int): Boolean {
        if (afterJiao >= text.length) return true
        val next = text[afterJiao]
        if (isNumericDigitChar(next) && text.getOrNull(afterJiao + 1) == '分') return true
        if (next == '钱' || next == '分' || next == '整') return true
        if (next in "左右上下吧啊呀呢哦嘛哈啦了多来") return true
        if (next == '一' && afterJiao + 1 < text.length) {
            val unit = text[afterJiao + 1]
            if (unit in "个杯件瓶袋盒包份张本支双套台部只条根颗粒次位斤两克升米里层楼碗盘串顿间把副幅枚") return true
        }
        return false
    }

    /** A second digit after 毛/角 is fen. 分 is valid here, but 分钟 is a duration. */
    private fun readFen(text: String, start: Int): MinorResult? {
        val token = readDigitToken(text, start) ?: return null
        if (token.digits.length != 1) return null
        val end = token.end
        return when {
            text.startsWith("分钟", end) -> null
            text.startsWith("分", end) -> MinorResult(token.value.toLong(), end + 1)
            isMeasureOrExcludedAfter(text, end) -> null
            else -> MinorResult(token.value.toLong(), end)
        }
    }

    private fun parseDirectMinor(text: String, afterUnit: Int, base: BigDecimal): CurrencyResult {
        val end = if (text.getOrNull(afterUnit) == '钱') afterUnit + 1 else afterUnit
        val fen = readFen(text, end)
        val value = base.movePointLeft(1).add(BigDecimal.valueOf(fen?.extraCents ?: 0L, 2))
        return CurrencyResult(value, fen?.end ?: end)
    }

    private fun parseMinorAfterMajor(text: String, start: Int): MinorResult? {
        if (start >= text.length) return null
        val offset = if (text[start] in "零〇") 1 else 0
        val token = readDigitToken(text, start + offset) ?: return null
        val end = token.end
        val next = text.getOrNull(end)
        if (next == '分' && !text.startsWith("分钟", end)) {
            return MinorResult(token.value.toLong(), end + 1)
        }
        if (next == '角' || next == '毛') {
            val fen = readFen(text, end + 1)
            return MinorResult(token.value * 10L + (fen?.extraCents ?: 0L), fen?.end ?: end + 1)
        }
        if (isMeasureOrExcludedAfter(text, end)) return null
        if (token.digits.length == 2) return MinorResult(token.value.toLong(), end)
        // Preserve the existing spoken convention "十块零五" = 10.50, "十块零五分" = 10.05.
        val fen = readFen(text, end)
        return MinorResult(token.value * 10L + (fen?.extraCents ?: 0L), fen?.end ?: end)
    }

    private fun readDigitToken(text: String, start: Int): DigitToken? {
        if (start >= text.length) return null
        val c = text[start]
        val cn = CN_DIGITS[c]
        if (cn != null) {
            return DigitToken(cn, cn.toString(), start + 1)
        }
        if (c.isAsciiDigit()) {
            var j = start
            while (j < text.length && text[j].isAsciiDigit() && j - start < 2) j++
            val digits = text.substring(start, j)
            return DigitToken(digits.toInt(), digits, j)
        }
        return null
    }

    private fun isMeasureOrExcludedAfter(text: String, index: Int): Boolean {
        if (index >= text.length) return false
        val c = text[index]
        if (c in MEASURE_AFTER_DIGIT) return true
        if (c.isAsciiLetter()) return true
        for (prefix in BARE_EXCLUDE_PREFIXES) {
            if (text.startsWith(prefix, index)) return true
        }
        return c in "%:/-"
    }

    private fun acceptBareAmount(text: String, start: Int, end: Int, allowCue: Boolean = true): Boolean {
        val nextIndex = nextSignificantIndex(text, end)
        if (nextIndex < text.length) {
            val next = text[nextIndex]
            if (next.isAsciiLetter()) return false
            if (isBareExcludedAt(text, nextIndex)) return false
        }
        if (start > 0) {
            val prev = text[start - 1]
            if (prev.isAsciiLetter() || prev == '.' || prev == '/' || prev == '-' || prev == ':' || prev == '第') return false
        }
        if (isBareValueEnd(text, end)) return true
        if (followedByUnitPriceSuffix(text, nextIndex)) return true
        if (allowCue) {
            val prefixStart = (start - 5).coerceAtLeast(0)
            val prefix = text.substring(prefixStart, start).trimEnd(TOKEN_SEP)
            if (AMOUNT_CUES.any { prefix.endsWith(it) }) return true
        }
        return false
    }

    private fun nextSignificantIndex(text: String, from: Int): Int {
        var i = from
        while (i < text.length && (text[i] == TOKEN_SEP || text[i].isWhitespace())) i++
        return i
    }

    private fun isBareExcludedAt(text: String, index: Int): Boolean {
        if (isMeasureOrExcludedAfter(text, index)) return true
        val c = text[index]
        return c in "年月日号周季岁块分钟秒"
    }

    private fun isBareValueEnd(text: String, end: Int): Boolean {
        if (end >= text.length) return true
        val rest = text.substring(end).filterNot { it == TOKEN_SEP || it.isWhitespace() }
        return rest.isEmpty() || TRAILING_PARTICLES_REGEX.matches(rest)
    }

    private fun followedByUnitPriceSuffix(text: String, end: Int): Boolean {
        if (end + 1 >= text.length) return false
        if (text[end] != '一') return false
        val next = text[end + 1]
        return next in "个杯件瓶袋盒包份张本支双套台部只条根颗粒次位斤两克升米里层楼碗盘串顿份间把副幅枚"
    }

    private fun toCents(value: BigDecimal): Long? {
        if (value.signum() <= 0) return null
        return try {
            val cents = value.movePointRight(2).setScale(0, RoundingMode.HALF_UP).longValueExact()
            cents.takeIf { it in 1..Money.MAX_CENTS }
        } catch (_: Exception) {
            null
        }
    }

    private fun unitOf(c: Char): Long = when (c) {
        '十' -> 10L
        '百' -> 100L
        '千' -> 1_000L
        '万' -> 10_000L
        else -> 1L
    }

    private fun Char.isAsciiDigit(): Boolean = this in '0'..'9'
    private fun Char.isAsciiLetter(): Boolean = this in 'a'..'z' || this in 'A'..'Z'
    private fun isNumericDigitChar(c: Char): Boolean = c.isAsciiDigit() || c in CN_DIGITS
    private fun numericDigitValue(c: Char): Int = if (c.isAsciiDigit()) c - '0' else CN_DIGITS[c] ?: 0

    // ---------------------------------------------------------------------------------------------
    // Direction detection
    // ---------------------------------------------------------------------------------------------

    private fun detectDirection(matchText: String, categories: List<Category>): EntryType {
        if (matchText.isEmpty()) return EntryType.EXPENSE

        // Payer-context constructions are outflows even though they contain income nouns:
        // 给员工发工资/奖金, 支付利息/赔偿 (but 支付宝收款 stays income and is handled by signals).
        if (matchText.startsWith("支付") && !matchText.startsWith("支付宝")) return EntryType.EXPENSE
        if (Regex("给(?!我|自己).{1,6}(发工资|发奖金|发提成|发绩效|发补贴|发红包)").containsMatchIn(matchText)) {
            return EntryType.EXPENSE
        }

        // "报销打车费" describes the expense item; only explicit receipt ("报销到账/收到报销") is income.
        if (matchText.contains("报销") &&
            !matchText.contains("到账") && !matchText.contains("收到") && !matchText.contains("报销款")
        ) {
            val after = matchText.substringAfter("报销")
            if (after.contains("费") || after.contains("打车") || after.contains("买") ||
                after.contains("医院") || after.contains("药") || after.contains("餐")
            ) {
                return EntryType.EXPENSE
            }
        }

        var bestEnd = -1
        var bestLength = -1
        var bestType: EntryType? = null

        fun consider(signals: List<String>, type: EntryType) {
            for (signal in signals) {
                if (signal.isEmpty()) continue
                var from = 0
                while (true) {
                    val index = matchText.indexOf(signal, from)
                    if (index < 0) break
                    val end = index + signal.length
                    if (end > bestEnd || (end == bestEnd && signal.length > bestLength)) {
                        bestEnd = end
                        bestLength = signal.length
                        bestType = type
                    }
                    from = index + 1
                }
            }
        }
        consider(INCOME_SIGNALS, EntryType.INCOME)
        consider(EXPENSE_SIGNALS, EntryType.EXPENSE)
        bestType?.let { return it }
        // A user-defined income source ("稿酬", "代课费") can be the only direction hint.
        // A matching expense category or an explicit payment verb keeps it an expense.
        val customTypes = categories.asSequence()
            .filter { !it.isBuiltIn }
            .filter { category ->
                (category.name.length >= 2 && matchText.contains(category.name.lowercase())) ||
                    category.keywords.any { it.length >= 2 && matchText.contains(it.lowercase()) }
            }
            .map { it.type }
            .distinct()
        return customTypes.singleOrNull() ?: EntryType.EXPENSE
    }

    // ---------------------------------------------------------------------------------------------
    // Classification
    // ---------------------------------------------------------------------------------------------

    private data class KeywordHit(val keyword: String, val category: Category, val position: Int)
    private val TRIP_END = Regex("(?:去|到|从).+(打车|坐地铁|坐公交|停车|坐高铁)$")

    private fun classify(
        matchText: String,
        note: String,
        type: EntryType,
        context: ParseContext,
        source: EntrySource,
    ): CategorySuggestion {
        val categories = context.categories.filter { it.type == type }.sortedBy { it.sortOrder }
        if (categories.isEmpty()) return CategorySuggestion("", "", needsReview = true)

        val searchText = buildString {
            append(matchText.lowercase())
            if (note.isNotBlank()) append(' ').append(note.lowercase())
        }.replace("交通银行", "交行")

        // An exact correction saved for this note should also work when the note itself
        // contains a category name. An explicit "记到…" command was already handled above.
        val exact = context.learnedRules.firstOrNull {
            it.type == type && note.isNotBlank() && it.phrase.equals(note, ignoreCase = true)
        }
        categories.firstOrNull { it.id == exact?.categoryId }?.let {
            return CategorySuggestion(it.id, "沿用上次的分类")
        }

        // 1. Explicit category name mention (longest name, then sort order).
        val nameMatch = categories
            .filter { it.name.isNotBlank() && searchText.contains(it.name.lowercase()) }
            .sortedWith(compareByDescending<Category> { it.name.length }.thenBy { it.sortOrder })
            .firstOrNull()
        if (nameMatch != null) {
            return CategorySuggestion(nameMatch.id, "提及分类「${nameMatch.name}」")
        }

        // 2. Learned user preferences (longest phrase, then most used, then newest).
        val learnedMatch = context.learnedRules
            .asSequence()
            .filter { rule ->
                rule.type == type && rule.phrase.isNotBlank() && searchText.contains(rule.phrase.lowercase()) &&
                    categories.any { it.id == rule.categoryId }
            }
            .sortedWith(
                compareByDescending<LearnedRule> { it.phrase.length }
                    .thenByDescending { it.hits }
                    .thenByDescending { it.updatedAt }
            )
            .firstOrNull()
        val learnedCategory = learnedMatch?.let { rule -> categories.firstOrNull { it.id == rule.categoryId } }
        val learnedLength = if (learnedCategory != null) learnedMatch!!.phrase.length else 0

        // 3. At equal specificity prefer the user's own keywords over bundled ones.
        val hits = mutableListOf<KeywordHit>()
        for (category in categories) {
            val keywords = if (category.keywords.isEmpty() && !category.isBuiltIn) {
                DefaultCategories.LEXICON_BY_NAME[category.name] ?: emptyList()
            } else {
                category.keywords
            }
            for (rawKeyword in keywords) {
                val keyword = DefaultCategories.normalizeKeyword(rawKeyword)
                if (keyword.isEmpty()) continue
                val position = searchText.indexOf(keyword)
                if (position >= 0) {
                    hits.add(KeywordHit(keyword, category, position))
                }
            }
        }
        // "去医院打车" names a destination and a paid service. Prefer the service.
        val tripAction = TRIP_END.find(note)?.groupValues?.get(1)
        val bestHit = hits.sortedWith(
            compareByDescending<KeywordHit> { tripAction != null && it.keyword in tripAction }
                .thenByDescending { it.keyword.length }
                .thenBy { it.category.isBuiltIn }
                .thenBy { it.position }
                .thenBy { it.category.sortOrder }
        ).firstOrNull()

        // A longer keyword is more specific than a shorter learned phrase ("苹果手机" vs "苹果").
        // On equal length, the user's learned phrase wins over the built-in lexicon.
        if (learnedCategory != null && (bestHit == null || learnedLength >= bestHit.keyword.length)) {
            return CategorySuggestion(learnedCategory.id, "沿用上次的分类")
        }
        if (bestHit != null) {
            return CategorySuggestion(bestHit.category.id, "根据「${bestHit.keyword}」自动分类")
        }

        // Voice-only alternatives are deliberately weaker than any real match. Preserve
        // both the literal transcript and the note so the user can verify or teach a correction.
        if (source == EntrySource.VOICE && type == EntryType.EXPENSE) {
            val alternative = when (note) {
                "大车", "打扯" -> "打车"
                "地贴", "第铁" -> "地铁"
                "午反", "五饭" -> "午饭"
                else -> null
            }
            if (alternative != null) {
                val target = categories.filter { alternative in it.keywords }.minByOrNull { it.isBuiltIn }
                if (target != null) {
                    return CategorySuggestion(target.id, "可能听成了「$note」，请核对是否为「$alternative」", needsReview = true)
                }
            }
        }

        // Fallback to the generic bucket if it still exists.
        val fallbackNames = if (type == EntryType.EXPENSE) {
            listOf("其他", "其它", "其他支出")
        } else {
            listOf("其他收入", "其他", "其它")
        }
        val fallback = categories.firstOrNull { it.name in fallbackNames }
        if (fallback != null) {
            return CategorySuggestion(fallback.id, "没有匹配到具体分类，点这里更改", needsReview = true)
        }
        return CategorySuggestion("", "", needsReview = true)
    }

    // ---------------------------------------------------------------------------------------------
    // Cleaning
    // ---------------------------------------------------------------------------------------------

    private fun cleanMatchText(textWithoutAmount: String): String {
        var s = textWithoutAmount.replace(TOKEN_SEP.toString(), "")
        for (filler in META_FILLERS) {
            s = s.replace(filler, "")
        }
        for (filler in DATE_TIME_FILLERS) {
            s = s.replace(filler, "")
        }
        s = PUNCT_REGEX.replace(s, "")
        s = s.filterNot { it.isWhitespace() }
        s = s.trim()
        // Keep verbs such as 买/花/收 for classification; trailing cleanup happens in cleanNote.
        return s
    }

    private fun cleanNote(textWithoutAmount: String): String {
        var s = textWithoutAmount.replace(TOKEN_SEP.toString(), "")
        for (filler in META_FILLERS) {
            s = s.replace(filler, "")
        }
        for (filler in DATE_TIME_FILLERS) {
            s = s.replace(filler, "")
        }
        s = PUNCT_REGEX.replace(s, "")
        s = s.filterNot { it.isWhitespace() }

        repeat(3) {
            s = stripLeadingFillers(s)
            s = stripLeadingFromList(s, LEADING_AMOUNT_VERBS)
            // Remove trailing amount verbs first ("吃饭花了" -> "吃饭"), otherwise a purchase verb
            // could strip 吃 and leave only 饭.
            s = stripTrailingFromList(s, TRAILING_VERBS)

            // Strip a leading purchase verb only when a meaningful item remains.
            for (verb in PURCHASE_VERBS) {
                if (s.startsWith(verb)) {
                    val rest = s.substring(verb.length)
                    if (rest.length >= 2 && rest !in GUARDED_REMNANTS) {
                        s = rest
                    }
                    break
                }
            }
            s = stripLeadingFillers(s)
            s = stripTrailingFromList(s, TRAILING_VERBS)
            s = s.trimEnd('了', '的', ' ', '，', ',', '。', '；', ';')
            s = stripLeadingFillers(s)
        }

        s = s.trim()
        s = s.trim('，', ',', '。', '；', ';', '、', '：', ':', '-', '—')
        if (s in LEFTOVER_ONLY_WORDS) {
            return ""
        }
        if (s.length > 40) s = s.take(40)
        return s
    }

    private val LEFTOVER_ONLY_WORDS = setOf(
        "钱", "块", "元", "花了", "买了", "一共", "左右", "的", "了", "整",
        "花", "用", "付", "交", "充", "是", "要", "共", "买", "吃", "喝", "点", "叫",
        "转", "发", "收", "给", "毛", "角", "分", "整",
    )

    private fun stripLeadingConjunctions(text: String): String {
        var s = text
        for (connector in listOf("还有", "然后", "另外", "以及", "加上", "接着", "顺便", "和", "再", "及", "加")) {
            if (s.startsWith(connector)) {
                val rest = s.substring(connector.length)
                if (rest.isNotEmpty()) {
                    s = rest
                    break
                }
            }
        }
        return s
    }

    private fun stripLeadingFillers(text: String): String {
        var s = text
        var changed = true
        while (changed) {
            changed = false
            for (filler in LEADING_FILLERS) {
                if (s.startsWith(filler)) {
                    if (filler == "的" && s.startsWith("的士")) continue
                    val rest = s.substring(filler.length)
                    if (rest.isNotEmpty()) {
                        s = rest
                        changed = true
                        break
                    }
                }
            }
        }
        return s
    }

    private fun stripLeadingFromList(text: String, list: List<String>): String {
        var s = text
        var changed = true
        while (changed) {
            changed = false
            for (item in list) {
                if (s.startsWith(item)) {
                    val rest = s.substring(item.length)
                    if (rest.isNotEmpty()) {
                        s = rest
                        changed = true
                        break
                    } else {
                        return ""
                    }
                }
            }
        }
        return s
    }

    private fun stripTrailingFromList(text: String, list: List<String>): String {
        var s = text
        var changed = true
        while (changed) {
            changed = false
            for (item in list) {
                if (s.endsWith(item)) {
                    val rest = s.substring(0, s.length - item.length)
                    if (rest.isNotEmpty()) {
                        // Never strip a trailing character of a real item word: require >= 1 char left,
                        // and avoid stripping 钱/块 if the whole remainder is empty.
                        s = rest
                        changed = true
                        break
                    }
                }
            }
        }
        return s
    }
}
