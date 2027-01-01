package com.atomind.chat.ui.design

import com.atomind.chat.ui.theme.DesignStyle
import java.util.Calendar
import java.util.Locale
import kotlin.random.Random

/**
 * Dual-style greeting pool:
 * - WARM (Claude): rich time-of-day + weekday/weekend greetings grounded in Claude.ai's
 *   real i18n phrasing (warm, calm, literary, never lecturing late-night users).
 * - AURORA (Gemini): clean, time-agnostic rotating prompts grounded in Gemini's modern
 *   homepage copy ('Hi {name}, what's on your mind?', 'Where should we start?', etc.).
 *
 * Uses a lightweight per-(style, locale, bucket) non-repeating shuffle index so consecutive
 * visits never get stuck on the same two lines.
 */
object GreetingPool {

    enum class Slot { MORNING, FORENOON, NOON, AFTERNOON, DUSK, EVENING, LATE, DAWN, WEEKEND }

    private data class GreetingEntry(val withName: String, val noName: String)

    private val lastIndexByKey = HashMap<String, Int>()

    fun currentSlot(calendar: Calendar = Calendar.getInstance()): Slot {
        val hour = calendar.get(Calendar.HOUR_OF_DAY)
        val day = calendar.get(Calendar.DAY_OF_WEEK)
        val isWeekend = day == Calendar.SATURDAY || day == Calendar.SUNDAY
        return when {
            hour in 1..4 -> Slot.DAWN
            hour in 22..23 || hour == 0 -> Slot.LATE
            // On weekends, keep morning (5-9) as MORNING so users still see fresh morning lines.
            isWeekend && hour in 10..20 -> Slot.WEEKEND
            hour in 5..9 -> Slot.MORNING
            hour in 10..11 -> Slot.FORENOON
            hour in 12..13 -> Slot.NOON
            hour in 14..16 -> Slot.AFTERNOON
            hour in 17..18 -> Slot.DUSK
            else -> Slot.EVENING
        }
    }

    fun pick(
        style: DesignStyle,
        nickname: String,
        seed: Int,
        locale: Locale = Locale.getDefault(),
        calendar: Calendar = Calendar.getInstance()
    ): String {
        val lang = locale.language.lowercase()
        val dayOfWeek = calendar.get(Calendar.DAY_OF_WEEK)
        val list: List<GreetingEntry>
        val key: String
        if (style == DesignStyle.AURORA) {
            list = when (lang) {
                "zh" -> auroraZh()
                "ja" -> auroraJa()
                else -> auroraEn()
            }
            key = "AURORA:$lang"
        } else {
            val slot = currentSlot(calendar)
            list = when (lang) {
                "zh" -> warmZh(slot, dayOfWeek)
                "ja" -> warmJa(slot)
                else -> warmEn(slot, dayOfWeek)
            }
            key = "WARM:$lang:${slot.name}"
        }
        val index = nextNonRepeatingIndex(key, list.size, seed)
        return applyName(list[index], nickname)
    }

    private fun nextNonRepeatingIndex(key: String, size: Int, seed: Int): Int {
        if (size <= 1) return 0
        val candidate = Math.floorMod(seed, size)
        val prev = lastIndexByKey[key]
        val chosen = if (prev != null && candidate == prev) {
            val step = 1 + Random(seed.toLong() * 31L + key.hashCode()).nextInt(size - 1)
            (prev + step) % size
        } else {
            candidate
        }
        lastIndexByKey[key] = chosen
        return chosen
    }

    private fun applyName(entry: GreetingEntry, nickname: String): String {
        val cleanName = nickname.trim()
        return if (cleanName.isNotEmpty()) entry.withName.replace("{name}", cleanName) else entry.noName
    }

    private fun weekdayGreetingZh(dayOfWeek: Int): GreetingEntry? = when (dayOfWeek) {
        Calendar.MONDAY -> GreetingEntry("周一加油，{name}", "新的一周，慢慢来")
        Calendar.TUESDAY -> GreetingEntry("周二安好，{name}", "周二稳稳推进")
        Calendar.WEDNESDAY -> GreetingEntry("过半啦，{name}", "这周已经过半了")
        Calendar.THURSDAY -> GreetingEntry("周四好，{name}", "离周末不远了")
        Calendar.FRIDAY -> GreetingEntry("周五快乐，{name}", "熬到周五了，辛苦")
        Calendar.SATURDAY -> GreetingEntry("周六惬意，{name}", "周六放松一下")
        Calendar.SUNDAY -> GreetingEntry("周日悠闲，{name}", "今天适合慢慢聊")
        else -> null
    }

    private fun weekdayGreetingEn(dayOfWeek: Int): GreetingEntry? = when (dayOfWeek) {
        Calendar.MONDAY -> GreetingEntry("Happy Monday, {name}", "Happy Monday")
        Calendar.TUESDAY -> GreetingEntry("Happy Tuesday, {name}", "Happy Tuesday")
        Calendar.WEDNESDAY -> GreetingEntry("Happy Wednesday, {name}", "Happy Wednesday")
        Calendar.THURSDAY -> GreetingEntry("Happy Thursday, {name}", "Happy Thursday")
        Calendar.FRIDAY -> GreetingEntry("That Friday feeling, {name}", "That Friday feeling")
        Calendar.SATURDAY -> GreetingEntry("Happy Saturday, {name}", "Happy Saturday")
        Calendar.SUNDAY -> GreetingEntry("Sunday session, {name}?", "Sunday session?")
        else -> null
    }

    /* ------------------------------------------------------------ WARM (Claude.ai style) */

    private fun warmZh(slot: Slot, dayOfWeek: Int): List<GreetingEntry> = when (slot) {
        Slot.MORNING -> buildList {
            add(GreetingEntry("早安，{name}", "早安，睡得还好吗？"))
            add(GreetingEntry("早上好，{name}", "吃早饭了吗？"))
            add(GreetingEntry("新的一天，{name}", "早起辛苦了，慢慢来"))
            add(GreetingEntry("早呀，{name}", "今天先办哪件事？"))
            add(GreetingEntry("泡杯茶，{name}", "泡杯热茶，开始今天？"))
            add(GreetingEntry("{name}，今天想聊点啥？", "今天想聊点啥？"))
            weekdayGreetingZh(dayOfWeek)?.let { add(it) }
        }

        Slot.FORENOON -> buildList {
            add(GreetingEntry("上午好，{name}", "上午好，忙不忙？"))
            add(GreetingEntry("久坐记得起身，{name}", "记得喝口水"))
            add(GreetingEntry("{name}，今天有啥安排？", "有什么想梳理的？"))
            add(GreetingEntry("在呢，{name}", "随时开工，我在"))
            weekdayGreetingZh(dayOfWeek)?.let { add(it) }
        }

        Slot.NOON -> listOf(
            GreetingEntry("中午好，{name}", "吃午饭了吗？"),
            GreetingEntry("午休时间，{name}", "歇会儿再聊也不迟"),
            GreetingEntry("{name}，中午吃点好的", "吃点好的，下午有精神"),
            GreetingEntry("在呢，{name}", "饭后随手聊聊？")
        )

        Slot.AFTERNOON -> listOf(
            GreetingEntry("下午好，{name}", "下午好，犯困了吗？"),
            GreetingEntry("喝口茶提提神，{name}", "喝杯茶，慢慢说"),
            GreetingEntry("{name}，进度怎么样？", "卡壳的话随时叫我"),
            GreetingEntry("歇口气，{name}", "有什么灵感记一下？")
        )

        Slot.DUSK -> listOf(
            GreetingEntry("傍晚好，{name}", "快下班 / 放学了吧？"),
            GreetingEntry("辛苦一天，{name}", "晚饭想好吃什么了吗？"),
            GreetingEntry("{name}，今天还顺利吗？", "今天过得还顺心吗？"),
            GreetingEntry("收尾啦，{name}", "忙完这阵就歇歇")
        )

        Slot.EVENING -> listOf(
            GreetingEntry("晚上好，{name}", "晚上好，吃过饭了吗？"),
            GreetingEntry("忙完一天啦，{name}", "今晚轻松点聊"),
            GreetingEntry("{name}，今晚有什么安排？", "今晚想折腾点什么？"),
            GreetingEntry("夜风挺好，{name}", "晚间时间归你了")
        )

        Slot.LATE -> listOf(
            GreetingEntry("还不睡呀，{name}", "夜深了，别熬太晚"),
            GreetingEntry("夜猫子，{name}", "事办完记得早点歇"),
            GreetingEntry("还在呢，{name}", "安静的时候好想事情")
        )

        Slot.DAWN -> listOf(
            GreetingEntry("凌晨了，{name}", "熬夜伤身，弄完快睡"),
            GreetingEntry("夜很静，{name}", "我在这儿，慢慢说"),
            GreetingEntry("早点休息呀，{name}", "凌晨的念头我先记着")
        )

        Slot.WEEKEND -> buildList {
            add(GreetingEntry("周末愉快，{name}", "周末就该慢慢来"))
            add(GreetingEntry("睡到自然醒了吗，{name}？", "今天不用赶时间"))
            add(GreetingEntry("好好歇两天，{name}", "周末想找点什么乐子？"))
            weekdayGreetingZh(dayOfWeek)?.let { add(it) }
        }
    }

    private fun warmEn(slot: Slot, dayOfWeek: Int): List<GreetingEntry> = when (slot) {
        Slot.MORNING -> buildList {
            add(GreetingEntry("Good morning, {name}", "Good morning"))
            add(GreetingEntry("Welcome, {name}", "Welcome"))
            add(GreetingEntry("Hey there, {name}", "Hey there"))
            add(GreetingEntry("Coffee and thoughts, {name}?", "Coffee and a quiet chat?"))
            add(GreetingEntry("What's on your mind, {name}?", "What's on your mind?"))
            add(GreetingEntry("Back at it, {name}", "Back at it!"))
            add(GreetingEntry("Fresh start today, {name}", "Ready when you are"))
            weekdayGreetingEn(dayOfWeek)?.let { add(it) }
        }

        Slot.FORENOON, Slot.NOON -> buildList {
            add(GreetingEntry("Welcome back, {name}", "Welcome back"))
            add(GreetingEntry("What's on your mind, {name}?", "What's on your mind?"))
            add(GreetingEntry("How is your day going, {name}?", "Ready when you are"))
            add(GreetingEntry("Back at it, {name}", "Back at it!"))
            add(GreetingEntry("Hey there, {name}", "How's it going?"))
            weekdayGreetingEn(dayOfWeek)?.let { add(it) }
        }

        Slot.AFTERNOON -> listOf(
            GreetingEntry("Good afternoon, {name}", "Good afternoon"),
            GreetingEntry("Afternoon, {name}", "Afternoon"),
            GreetingEntry("Hi {name}, how are you?", "How are you today?"),
            GreetingEntry("What's new, {name}?", "What's on your mind today?"),
            GreetingEntry("Back at it, {name}", "Back at it!")
        )

        Slot.DUSK -> listOf(
            GreetingEntry("Golden hour thinking, {name}", "Golden hour thinking"),
            GreetingEntry("Good evening, {name}", "Good evening"),
            GreetingEntry("How was your day, {name}?", "How was your day?"),
            GreetingEntry("Welcome back, {name}", "What's on your mind?")
        )

        Slot.EVENING -> listOf(
            GreetingEntry("Good evening, {name}", "Good evening"),
            GreetingEntry("Evening, {name}", "Evening"),
            GreetingEntry("{name} returns!", "What's on your mind tonight?"),
            GreetingEntry("How was your day, {name}?", "Evening thoughts"),
            GreetingEntry("What's on your mind tonight?", "What's on your mind tonight?")
        )

        Slot.LATE, Slot.DAWN -> listOf(
            GreetingEntry("Hello, night owl", "Hello, night owl"),
            GreetingEntry("It's late-night, {name}", "It's late-night"),
            GreetingEntry("What's on your mind tonight?", "What's on your mind tonight?"),
            GreetingEntry("How's it going, {name}?", "Quiet hours, take your time")
        )

        Slot.WEEKEND -> buildList {
            add(GreetingEntry("Welcome to the weekend, {name}", "Welcome to the weekend"))
            add(GreetingEntry("Unhurried weekend, {name}", "Slow weekend session?"))
            add(GreetingEntry("What's on your mind, {name}?", "Good weekend to you"))
            weekdayGreetingEn(dayOfWeek)?.let { add(it) }
        }
    }

    private fun warmJa(slot: Slot): List<GreetingEntry> = when (slot) {
        Slot.MORNING -> listOf(
            GreetingEntry("おはよう、{name}", "おはよう"),
            GreetingEntry("良い朝ですね、{name}", "良い朝ですね"),
            GreetingEntry("コーヒーでも飲みながら話しましょう", "コーヒーでも飲みながら話しましょう"),
            GreetingEntry("今日もよろしくお願いします、{name}", "今日は何から始めますか？")
        )
        Slot.FORENOON, Slot.NOON, Slot.AFTERNOON -> listOf(
            GreetingEntry("こんにちは、{name}", "こんにちは"),
            GreetingEntry("おかえりなさい、{name}", "おかえりなさい"),
            GreetingEntry("今日はどんな一日ですか、{name}？", "何を話しましょう？"),
            GreetingEntry("少しひと息つきましょうか", "今考えていることはありますか？")
        )
        Slot.DUSK, Slot.EVENING -> listOf(
            GreetingEntry("こんばんは、{name}", "こんばんは"),
            GreetingEntry("今日も一日お疲れさま、{name}", "今日も一日お疲れさま"),
            GreetingEntry("夜のひととき、{name}", "今夜は何を話しますか？")
        )
        Slot.LATE, Slot.DAWN -> listOf(
            GreetingEntry("夜更かしですね、{name}", "夜更かしですね"),
            GreetingEntry("ゆっくり話しましょう、{name}", "ゆっくり話しましょう"),
            GreetingEntry("静かな夜ですね", "静かな夜ですね")
        )
        Slot.WEEKEND -> listOf(
            GreetingEntry("よい週末を、{name}", "よい週末を"),
            GreetingEntry("のんびりした週末を、{name}", "のんびり話しましょう")
        )
    }

    /* ------------------------------------------------------------ AURORA (Gemini style) */
    // Modern Gemini homepage is time-agnostic: short friendly greeting + rotating prompts.

    private fun auroraZh(): List<GreetingEntry> = listOf(
        GreetingEntry("嗨，{name}", "嗨"),
        GreetingEntry("{name}，你好", "你好"),
        GreetingEntry("嗨 {name}，在想什么呢？", "今天想做点什么？"),
        GreetingEntry("欢迎回来，{name}", "欢迎回来"),
        GreetingEntry("{name}，今天从哪儿开始？", "今天从哪儿开始？"),
        GreetingEntry("{name}，有什么可以帮你的？", "我能帮你什么？"),
        GreetingEntry("嗨，今天搞点什么？", "嗨，今天搞点什么？"),
        GreetingEntry("{name}，随便问，我在", "随便问，我在"),
        GreetingEntry("准备好开始了吗，{name}？", "准备好开始了吗？"),
        GreetingEntry("今天聊点啥，{name}？", "今天聊点啥？")
    )

    private fun auroraEn(): List<GreetingEntry> = listOf(
        GreetingEntry("Hi, {name}", "Hi"),
        GreetingEntry("Hello, {name}", "Hello"),
        GreetingEntry("Hi {name}, what's on your mind?", "What's on your mind?"),
        GreetingEntry("Where should we start, {name}?", "Where should we start?"),
        GreetingEntry("How can I help, {name}?", "How can I help?"),
        GreetingEntry("What can I help you with?", "What can I help you with?"),
        GreetingEntry("Ask away, {name}", "Ask away"),
        GreetingEntry("The mic is yours, {name}", "The mic is yours"),
        GreetingEntry("Welcome back, {name}", "Welcome back")
    )

    private fun auroraJa(): List<GreetingEntry> = listOf(
        GreetingEntry("こんにちは、{name}", "こんにちは"),
        GreetingEntry("やあ、{name}", "やあ"),
        GreetingEntry("{name}、何から始めよう？", "何から始めよう？"),
        GreetingEntry("今日はどんなお手伝いができますか？", "何かお手伝いできますか？"),
        GreetingEntry("気になること、何でも聞いてね", "何でも聞いてね"),
        GreetingEntry("おかえりなさい、{name}", "おかえりなさい")
    )
}
