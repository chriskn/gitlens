package com.github.chriskn.gitlens.fixtures

import java.nio.file.Files
import java.nio.file.Path

/**
 * A small shop with ten commits of three people, made so that every table of a run has rows and every value can be
 * worked out by hand. The last commit is of 2026-03-31.
 *
 * | # | Date (UTC) | Author | Files |
 * |---|---|---|---|
 * | 1 | 2024-01-08 | Cem | adds Order, Cart and Bank |
 * | 2 | 2025-11-03 | Ann | adds Payment, changes Order |
 * | 3 | 2025-11-08, a Saturday | Bob | fix in Payment and Order |
 * | 4 | 2026-01-12 at 01:30 | Ann | fix in Payment and Bank |
 * | 5 | 2026-01-14 | Ann | fix in Payment (one line replaced) and Bank |
 * | 6 | 2026-01-20 | Bob, co-author Ann | fix in Payment and Bank |
 * | 7 | 2026-02-02 | Bob | renames Cart to Basket |
 * | 8 | 2026-03-29, for Bob Monday the 30th at 02:00 | Bob | Basket, Order and Payment |
 * | 9 | 2026-03-30 | Ann | adds a manual of 1100 lines |
 * | 10 | 2026-03-31 | Bob | one line in the manual |
 */
object ShopRepo {

    private const val ORDER = "src/main/java/shop/order/Order.java"
    private const val CART = "src/main/java/shop/order/Cart.java"
    private const val BASKET = "src/main/java/shop/order/Basket.java"
    private const val PAYMENT = "src/main/java/shop/pay/Payment.java"
    private const val BANK = "src/main/java/shop/pay/Bank.java"
    private const val MANUAL = "manual.md"
    private const val MANUAL_LINES = 1100

    /** Builds the repository in [dir]; the shas of the commits, the oldest first. */
    fun build(dir: Path): List<String> {
        val repo = TestRepo(dir)
        val shas = ArrayList<String>()
        fun commit(message: String, author: String, date: String) {
            shas += repo.commitAll(message, author, "${author.lowercase()}@example.test", date)
        }
        fun add(path: String, text: String) = repo.write(path, text)
        fun append(path: String, line: String) = repo.write(path, Files.readString(dir.resolve(path)) + "// $line\n")

        listOf(ORDER to "order", CART to "order", BANK to "pay").forEach { (path, name) -> add(path, source(name)) }
        commit("feat: add the shop", "Cem", "2024-01-08T10:00:00Z")
        add(PAYMENT, source("pay"))
        append(ORDER, "two")
        commit("SHOP-1 add the payment", "Ann", "2025-11-03T10:00:00Z")
        listOf(PAYMENT, ORDER).forEach { append(it, "three") }
        commit("SHOP-1 fix the rounding", "Bob", "2025-11-08T11:00:00Z")
        listOf(PAYMENT, BANK).forEach { append(it, "four") }
        commit("SHOP-2 fix the currency", "Ann", "2026-01-12T01:30:00Z")
        add(PAYMENT, Files.readString(dir.resolve(PAYMENT)).replace("// four", "// five"))
        append(BANK, "five")
        commit("SHOP-2 bug in the currency", "Ann", "2026-01-14T10:00:00Z")
        listOf(PAYMENT, BANK).forEach { append(it, "six") }
        commit(
            "SHOP-3 hotfix of the payment\n\nCo-Authored-By: Ann <ann@example.test>",
            "Bob",
            "2026-01-20T10:00:00Z"
        )
        Files.move(dir.resolve(CART), dir.resolve(BASKET))
        commit("Rename the cart", "Bob", "2026-02-02T10:00:00Z")
        listOf(BASKET, ORDER, PAYMENT).forEach { append(it, "eight") }
        commit("tidy", "Bob", "2026-03-30T02:00:00+05:00")
        add(MANUAL, (1..MANUAL_LINES).joinToString("") { "Line $it\n" })
        commit("docs: import the manual", "Ann", "2026-03-30T10:00:00Z")
        append(MANUAL, "ten")
        commit("docs: correct the manual", "Bob", "2026-03-31T10:00:00Z")
        return shas
    }

    /** Four lines. */
    private fun source(packageName: String) = "package shop.$packageName;\n\nclass Something {\n}\n"
}
