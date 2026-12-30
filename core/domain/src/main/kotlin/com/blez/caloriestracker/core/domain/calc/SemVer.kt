package com.blez.caloriestracker.core.domain.calc

/** Compares "v1.2.0" style tags. Non-numeric parts are ignored. */
object SemVer {
    fun isNewer(remoteTag: String, current: String): Boolean = compare(remoteTag, current) > 0

    fun compare(a: String, b: String): Int {
        val pa = parts(a)
        val pb = parts(b)
        for (i in 0 until maxOf(pa.size, pb.size)) {
            val d = (pa.getOrElse(i) { 0 }).compareTo(pb.getOrElse(i) { 0 })
            if (d != 0) return d
        }
        return 0
    }

    private fun parts(v: String) = v.trim().removePrefix("v").removePrefix("V")
        .substringBefore('-').split('.').map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
}
