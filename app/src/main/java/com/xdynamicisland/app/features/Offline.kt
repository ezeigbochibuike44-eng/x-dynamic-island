package com.xdynamicisland.app.features

/** Text helpers that need no internet and no Android classes. */
object Offline {
    private val small = listOf(
        "zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten", "eleven",
        "twelve", "thirteen", "fourteen", "fifteen", "sixteen", "seventeen", "eighteen", "nineteen"
    )
    private val tens = listOf("twenty", "thirty", "forty", "fifty", "sixty", "seventy", "eighty", "ninety")

    /** Offline speech gives numbers as words, so turn "seven thirty p m" into "7:30 pm". */
    fun digits(text: String): String {
        val words = text.split(" ")
        val out = ArrayList<String>()
        var i = 0
        fun below100(): Int? {
            val word = words.getOrNull(i) ?: return null
            val unit = small.indexOf(word)
            if (unit >= 0) {
                i++
                return unit
            }
            val ten = tens.indexOf(word)
            if (ten < 0) return null
            i++
            var value = (ten + 2) * 10
            val next = small.indexOf(words.getOrNull(i))
            if (next in 1..9) {
                value += next
                i++
            }
            return value
        }
        while (i < words.size) {
            var value = below100()
            if (value == null) {
                out.add(words[i])
                i++
                continue
            }
            if (words.getOrNull(i) == "hundred") {
                i++
                value *= 100
                if (words.getOrNull(i) == "and") i++
                val before = i
                val rest = below100()
                if (rest != null) value += rest else if (words.getOrNull(before - 1) == "and") i = before - 1
            }
            out.add(value.toString())
        }
        return out.joinToString(" ")
            .replace(Regex("\\b([ap]) m\\b"), "$1m")
            .replace(Regex("\\b(\\d{1,2}) (\\d{2}) (am|pm)\\b"), "$1:$2 $3")
    }

    /** Answers a two-number sum such as "what is 25 times 4", or null. */
    fun sum(text: String): String? {
        val m = Regex(
            "^(?:what is |what's |calculate )?(\\d+(?:\\.\\d+)?) (plus|\\+|minus|-|times|x|multiplied by|divided by|/) (\\d+(?:\\.\\d+)?)\\??$"
        ).find(text) ?: return null
        val a = m.groupValues[1].toDouble()
        val b = m.groupValues[3].toDouble()
        val result = when (m.groupValues[2]) {
            "plus", "+" -> a + b
            "minus", "-" -> a - b
            "times", "x", "multiplied by" -> a * b
            else -> if (b == 0.0) return "You cannot divide by zero, sir." else a / b
        }
        val rounded = Math.round(result * 10000) / 10000.0
        val shown = if (rounded == Math.floor(rounded)) rounded.toLong().toString() else rounded.toString()
        return "That is $shown."
    }

    /** Instant replies for simple chat. */
    fun smallTalk(text: String): String? = when (text) {
        "hello", "hi", "good morning", "good afternoon", "good evening" -> "Hello, sir. How may I help?"
        "how are you" -> "All systems running well, sir."
        "who are you", "what is your name" -> "I am JARVIS, your assistant."
        "thank you", "thanks" -> "You are welcome, sir."
        "who made you" -> "Chibuike built me."
        "tell me a joke" -> "Why did the phone wear glasses? It lost its contacts."
        "what can you do" -> "Offline I can open apps, call, set alarms and timers, control music and the torch, and do sums."
        else -> null
    }
}
