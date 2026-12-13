package com.example.floatingteleprompter

import android.graphics.Typeface

object FontHelper {
    val fontNames = listOf(
        "기본 산세리프",
        "굵은 고딕 (Bold)",
        "명조체 (Serif)",
        "고정폭 (Monospace)",
        "이탤릭 (Italic)"
    )

    fun applyFont(index: Int): Pair<Typeface, Int> {
        return when (index) {
            1 -> Pair(Typeface.DEFAULT_BOLD, Typeface.BOLD)
            2 -> Pair(Typeface.SERIF, Typeface.NORMAL)
            3 -> Pair(Typeface.MONOSPACE, Typeface.NORMAL)
            4 -> Pair(Typeface.SANS_SERIF, Typeface.ITALIC)
            else -> Pair(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
    }
}
