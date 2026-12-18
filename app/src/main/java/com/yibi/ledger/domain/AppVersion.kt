package com.yibi.ledger.domain

/** Compares release tags such as "v1.4.0" against the installed version name. */
object AppVersion {
    fun normalize(tag: String): String =
        tag.trim().removePrefix("v").removePrefix("V").trim().takeWhile { it.isDigit() || it == '.' }

    fun isNewer(remote: String, current: String): Boolean {
        val r = parts(remote)
        val c = parts(current)
        val count = maxOf(r.size, c.size)
        for (i in 0 until count) {
            val a = r.getOrElse(i) { 0 }
            val b = c.getOrElse(i) { 0 }
            if (a != b) return a > b
        }
        return false
    }

    private fun parts(version: String): List<Int> =
        normalize(version).split('.').mapNotNull { it.toIntOrNull() }
}
