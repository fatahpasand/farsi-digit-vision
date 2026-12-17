package ir.cvh.persiandigit.ui

object PersianFormat {
    private val persianDigits = charArrayOf('۰', '۱', '۲', '۳', '۴', '۵', '۶', '۷', '۸', '۹')

    fun toPersianDigits(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            if (ch in '0'..'9') {
                sb.append(persianDigits[ch - '0'])
            } else {
                sb.append(ch)
            }
        }
        return sb.toString()
    }

    fun digitChar(d: Int): String {
        return if (d in 0..9) persianDigits[d].toString() else d.toString()
    }

    fun percent(prob: Float): String {
        val pct = (prob * 100f).toInt().coerceIn(0, 100)
        return "${toPersianDigits(pct.toString())}٪"
    }
}
