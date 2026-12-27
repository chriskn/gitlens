package com.github.chriskn.gitlens.analyzer

/**
 * The package that the report leaves out in front of the names: the longest one that holds at least [SHARE] of the
 * classes, itself or below it, or an empty text.
 */
object RootPackage {

    fun of(packages: List<String>): String {
        val classes = HashMap<String, Int>()
        for (name in packages) {
            var end = name.indexOf('.')
            while (end >= 0) {
                classes.merge(name.substring(0, end), 1, Int::plus)
                end = name.indexOf('.', end + 1)
            }
            classes.merge(name, 1, Int::plus)
        }
        return classes.filter { it.value >= SHARE * packages.size }.keys
            .filter { it != DEFAULT_PACKAGE }.maxWithOrNull(compareBy({ it.length }, { it })).orEmpty()
    }

    private const val SHARE = 0.8
    private const val DEFAULT_PACKAGE = "(default)"
}
