package vn.banqlda.trolyhop.data

/** Bỏ từ tục, chửi thề, lời lẽ phản cảm khỏi lời thoại và văn bản. */
object LocTu {
    private val TU = listOf("địt con mẹ", "địt mẹ nó", "đụ má nó", "đù má nó", "mẹ cha nó", "địt mẹ", "đụ má", "đụ mẹ", "đù má", "đéo mẹ", "con mẹ mày", "con mẹ nó", "mẹ kiếp", "mả mẹ", "mả cha", "thằng chó", "đồ chó", "chó chết", "chó má", "óc chó", "khốn nạn", "đồ khốn", "mất dạy", "vãi cả lồn", "vãi lồn", "vãi đái", "vãi chưởng", "vãi cứt", "ngu như bò", "ngu như chó", "đồ ngu", "thằng ngu", "chết mẹ", "mẹ nó", "cái đéo", "địt", "đụ", "đéo", "đếch", "lồn", "buồi", "cặc", "cứt", "đĩ", "đm", "đmm", "đcm", "vcl", "vkl", "clgt", "cmn")
    private val RE = Regex("(?<![\\p{L}\\p{N}])(" + TU.sortedByDescending { it.length }.joinToString("|") { Regex.escape(it).replace(" ", "\\s+") } + ")(?![\\p{L}\\p{N}])", setOf(RegexOption.IGNORE_CASE))

    fun sach(t: String): String {
        if (t.isBlank()) return t
        val x = RE.replace(t, "")
        if (x == t) return t
        return x.replace(Regex("[ \\t]{2,}"), " ").replace(Regex("\\s+([,.;:!?])"), "$1").replace(Regex("([,;:])\\s*([,.;:!?])"), "$2")
            .replace(Regex("^[\\s,;:.!?]+"), "").trim()
            .let { r -> if (t.firstOrNull()?.isUpperCase() == true) r.replaceFirstChar { it.uppercase() } else r }
    }
}
