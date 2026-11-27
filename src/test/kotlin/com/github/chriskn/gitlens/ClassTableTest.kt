package com.github.chriskn.gitlens

import com.github.chriskn.gitlens.fixtures.TestRepo
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.ByteArrayOutputStream
import java.io.PrintStream
import java.nio.file.Files
import java.nio.file.Path
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

/**
 * `gitlens_classes` and `gitlens_packages` from the command line, on a small shop repository whose expected values were
 * worked out by hand: a rename with a package change, a Kotlin file, the default package and a test file that the default
 * path filter leaves out.
 */
class ClassTableTest {

    private val clock = Clock.fixed(Instant.parse("2026-11-26T12:00:00Z"), ZoneOffset.UTC)
    private lateinit var home: Path
    private var oldHome: String? = null

    @BeforeEach
    fun isolateHome(@TempDir tmp: Path) {
        oldHome = System.getProperty("gitlens.home")
        home = tmp.resolve("home")
        System.setProperty("gitlens.home", home.toString())
    }

    @AfterEach
    fun restoreHome() {
        if (oldHome != null) System.setProperty("gitlens.home", oldHome!!) else System.clearProperty("gitlens.home")
    }

    private fun run(vararg args: String): Int {
        val oldOut = System.out
        val oldErr = System.err
        System.setOut(PrintStream(ByteArrayOutputStream(), true, Charsets.UTF_8))
        System.setErr(PrintStream(ByteArrayOutputStream(), true, Charsets.UTF_8))
        try {
            return runCli(GitlensCommand(clock), args.toList())
        } finally {
            System.setOut(oldOut)
            System.setErr(oldErr)
        }
    }

    private val item = "    String name;\n    int price;\n    int stock;\n    String sku;\n    String unit;\n    String note;\n}\n"

    private fun shop(dir: Path): TestRepo {
        val repo = TestRepo(dir)
        val ann = "ann@example.test"
        val bob = "bob@example.test"
        repo.commit(
            "feat: add shop",
            mapOf(
                "src/main/java/Main.java" to "public class Main {}\n",
                "src/main/java/shop/Cart.java" to "package shop;\n\npublic class Cart {\n    int total;\n}\n",
                "src/main/java/shop/Item.java" to "package shop;\n\npublic class Item {\n$item",
                "src/main/kotlin/shop/Price.kt" to "package shop.pricing\n\nobject Price {\n    val base = 1\n}\n",
            ),
            author = "Ann", email = ann, date = "2026-01-10T10:00:00Z",
        )
        repo.commit(
            "fix: cart total",
            mapOf("src/main/java/shop/Cart.java" to "package shop;\n\npublic class Cart {\n    int total;\n    int count;\n}\n"),
            author = "Bob", email = bob, date = "2026-02-01T10:00:00Z",
        )
        repo.git("mv", "src/main/java/shop/Item.java", "src/main/java/shop/model/Item.java".also { Files.createDirectories(repo.dir.resolve("src/main/java/shop/model")) })
        repo.write("src/main/java/shop/model/Item.java", "package shop.model;\n\npublic class Item {\n$item")
        repo.commitAll("refactor: move item", author = "Ann", email = ann, date = "2026-02-15T10:00:00Z")
        repo.commit(
            "chore: touch cart and price",
            mapOf(
                "src/main/java/shop/Cart.java" to "package shop;\n\npublic class Cart {\n    int total;\n    int count;\n    int tax;\n}\n",
                "src/main/kotlin/shop/Price.kt" to "package shop.pricing\n\nobject Price {\n    val base = 2\n}\n",
            ),
            author = "Bob", email = bob, date = "2026-03-10T10:00:00Z",
        )
        repo.commit("test: add cart test", mapOf("src/test/java/shop/CartTest.java" to "package shop;\nclass CartTest {}\n"), author = "Ann", email = ann, date = "2026-03-15T10:00:00Z")
        return repo
    }

    private fun golden(name: String) = ClassTableTest::class.java.getResource("/golden/$name")!!.readText().replace("\r\n", "\n")
    private fun text(path: Path) = Files.readString(path).replace("\r\n", "\n")

    // ------------------------------------------------------------------ golden files

    @Test
    fun `the class table of the shop matches the values worked out by hand`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = shop(dir)
        assertEquals(0, run("-i", repo.dir.toString(), "-o", out.toString(), "--anonymize", "off", "-f", "csv"))
        assertEquals(golden("shop_classes.csv"), text(out.resolve("gitlens_classes.csv")))
    }

    @Test
    fun `the package table of the shop matches the values worked out by hand`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = shop(dir)
        assertEquals(0, run("-i", repo.dir.toString(), "-o", out.toString(), "--anonymize", "off", "-f", "csv"))
        assertEquals(golden("shop_packages.csv"), text(out.resolve("gitlens_packages.csv")))
    }

    @Test
    fun `json carries the same rows as csv`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = shop(dir)
        assertEquals(0, run("-i", repo.dir.toString(), "-o", out.toString(), "--anonymize", "off"))
        val json = text(out.resolve("gitlens_classes.json"))
        assertTrue(json.contains("\"class_fqn\": \"shop.model.Item\""))
        assertTrue(json.contains("\"fractal_value\": 0.444"))
        assertEquals(4, Regex("\"class_fqn\": \"").findAll(json).count())
    }

    // ------------------------------------------------------------------ change coupling

    private val couplingHeader = "source_id,target_id,shared_commits,source_commits,target_commits,coupling_degree,jaccard_index,coupling_type\n"

    @Test
    fun `the coupling tables of the shop match the values worked out by hand`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = shop(dir)
        Files.writeString(repo.dir.resolve("gitlens.yml"), "changeCoupling:\n  minSharedCommits: 2\n  minCouplingDegree: 0.3\n")
        assertEquals(0, run("-i", repo.dir.toString(), "-o", out.toString(), "--anonymize", "off", "-f", "csv"))
        // Cart (3 commits) and Price (2) change together in the first and the fourth commit.
        assertEquals(couplingHeader + "shop.Cart,shop.pricing.Price,2,3,2,0.800,0.667,CROSS_PACKAGE\n", text(out.resolve("gitlens_change_coupling_classes.csv")))
        assertEquals(couplingHeader + "shop,shop.pricing,2,3,2,0.800,0.667,CROSS_PACKAGE\n", text(out.resolve("gitlens_change_coupling_packages.csv")))
        val packages = text(out.resolve("gitlens_packages.csv")).lines()
        assertEquals("shop,1,3,7,1,2,1,1", packages.first { it.startsWith("shop,") })
        assertEquals("shop.pricing,1,2,7,0,2,2,1", packages.first { it.startsWith("shop.pricing,") })
        assertEquals("shop.model,1,2,12,0,1,1,0", packages.first { it.startsWith("shop.model,") })
    }

    @Test
    fun `with the default thresholds the shop has no coupling and no commit is excluded`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = shop(dir)
        assertEquals(0, run("-i", repo.dir.toString(), "-o", out.toString(), "--anonymize", "off", "-f", "csv"))
        assertEquals(couplingHeader, text(out.resolve("gitlens_change_coupling_classes.csv")))
        assertTrue(Regex("\"coupling_commits_excluded\":\\s*0").containsMatchIn(text(out.resolve("gitlens_summary.json"))))
    }

    @Test
    fun `a big commit is excluded from the coupling and counted in the summary`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = shop(dir)
        Files.writeString(repo.dir.resolve("gitlens.yml"), "filters:\n  maxFilesPerCommit: 3\nchangeCoupling:\n  minSharedCommits: 1\n  minCouplingDegree: 0.1\n")
        assertEquals(0, run("-i", repo.dir.toString(), "-o", out.toString(), "--anonymize", "off", "-f", "csv"))
        // The first commit has four files and is left out; Cart and Price still share the fourth commit.
        assertEquals("shop.Cart,shop.pricing.Price,1,2,1,0.667,0.500,CROSS_PACKAGE", text(out.resolve("gitlens_change_coupling_classes.csv")).lines()[1])
        assertTrue(Regex("\"coupling_commits_excluded\":\\s*1").containsMatchIn(text(out.resolve("gitlens_summary.json"))))
    }

    // ------------------------------------------------------------------ pseudonyms

    @Test
    fun `with pseudonyms the table has no names and the same numbers`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = shop(dir)
        assertEquals(0, run("-i", repo.dir.toString(), "-o", out.toString(), "-f", "csv"))
        val csv = text(out.resolve("gitlens_classes.csv"))
        assertFalse(csv.contains("Ann") || csv.contains("Bob") || csv.contains("example.test"))
        val cart = csv.lines().first { it.startsWith("shop.Cart,") }.split(",")
        assertTrue(Regex("author-[0-9a-f]{8}").matches(cart[14]), cart[14])
        assertEquals("0.667", cart[15])
    }

    @Test
    fun `no format of a pseudonymized run contains a name, with off the names are there`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = shop(dir)
        fun everything(dirOut: Path): String = Files.list(dirOut).use { files ->
            files.map { f ->
                if (f.fileName.toString().endsWith(".xlsx")) {
                    java.util.zip.ZipFile(f.toFile()).use { zip -> zip.entries().asSequence().joinToString("\n") { e -> zip.getInputStream(e).readBytes().toString(Charsets.UTF_8) } }
                } else Files.readString(f)
            }.toList().joinToString("\n")
        }
        assertThat(run("-i", repo.dir.toString(), "-o", out.resolve("p").toString(), "-f", "csv,json,excel,html")).isEqualTo(0)
        assertThat(out.resolve("p/gitlens_report.xlsx")).isRegularFile()
        assertThat(out.resolve("p/gitlens_report.html")).isRegularFile()
        assertThat(everything(out.resolve("p"))).doesNotContain("Ann", "Bob", "example.test").contains("author-")
        assertThat(run("-i", repo.dir.toString(), "-o", out.resolve("o").toString(), "--anonymize", "off", "-f", "excel,html")).isEqualTo(0)
        assertThat(everything(out.resolve("o"))).contains("Bob")
    }

    @Test
    fun `a pseudonym is the same in the class table of every run`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = shop(dir)
        run("-i", repo.dir.toString(), "-o", out.resolve("a").toString(), "-f", "csv")
        run("-i", repo.dir.toString(), "-o", out.resolve("b").toString(), "-f", "csv")
        assertEquals(text(out.resolve("a/gitlens_classes.csv")), text(out.resolve("b/gitlens_classes.csv")))
    }

    // ------------------------------------------------------------------ the period

    @Test
    fun `since cuts the history, a file that was not touched keeps its row without values`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = shop(dir)
        assertEquals(0, run("-i", repo.dir.toString(), "-o", out.toString(), "--anonymize", "off", "-f", "csv", "-s", "2026-03-01"))
        val rows = text(out.resolve("gitlens_classes.csv")).lines().drop(1).filter { it.isNotEmpty() }.associate { it.substringBefore(",") to it.split(",") }
        assertEquals(setOf("Main", "shop.Cart", "shop.model.Item", "shop.pricing.Price"), rows.keys)
        assertEquals("1", rows.getValue("shop.Cart")[3])
        assertEquals("1", rows.getValue("shop.pricing.Price")[3])
        // Item and Main were not touched since 2026-03-01: the row is there, the values are empty or zero.
        assertEquals("0", rows.getValue("shop.model.Item")[3])
        assertEquals("", rows.getValue("shop.model.Item")[14])
        assertEquals("", rows.getValue("Main")[9])
    }

    @Test
    fun `until reads the files of the last commit in the period`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = shop(dir)
        assertEquals(0, run("-i", repo.dir.toString(), "-o", out.toString(), "--anonymize", "off", "-f", "csv", "--until", "2026-02-20"))
        val rows = text(out.resolve("gitlens_classes.csv")).lines().drop(1).filter { it.isNotEmpty() }.associate { it.substringBefore(",") to it.split(",") }
        val cart = rows.getValue("shop.Cart")
        assertEquals("2", cart[3])
        assertEquals("41", cart[10])
        assertEquals("19", cart[11])
        assertEquals("1", rows.getValue("shop.pricing.Price")[3])
    }

    @Test
    fun `an include path narrows the table to a directory`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = shop(dir)
        Files.writeString(repo.dir.resolve("gitlens.yml"), "analysis:\n  includePaths: [src/main/java/shop]\n")
        assertEquals(0, run("-i", repo.dir.toString(), "-o", out.toString(), "--anonymize", "off", "-f", "csv"))
        val classes = text(out.resolve("gitlens_classes.csv")).lines().drop(1).filter { it.isNotEmpty() }.map { it.substringBefore(",") }
        assertEquals(listOf("shop.Cart", "shop.model.Item"), classes)
    }

    @Test
    fun `no exclude paths bring the test class back`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = shop(dir)
        Files.writeString(repo.dir.resolve("gitlens.yml"), "analysis:\n  excludePaths: []\n")
        assertEquals(0, run("-i", repo.dir.toString(), "-o", out.toString(), "--anonymize", "off", "-f", "csv"))
        assertTrue(text(out.resolve("gitlens_classes.csv")).contains("shop.CartTest,shop,src/test/java/shop/CartTest.java"))
    }

    @Test
    fun `a repository without source files gives empty tables`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = TestRepo(dir)
        repo.commit("docs", mapOf("README.md" to "hi\n"), date = "2026-01-01T10:00:00Z")
        assertEquals(0, run("-i", repo.dir.toString(), "-o", out.toString(), "-f", "csv"))
        assertEquals(1, text(out.resolve("gitlens_classes.csv")).lines().filter { it.isNotEmpty() }.size)
        assertEquals(1, text(out.resolve("gitlens_packages.csv")).lines().filter { it.isNotEmpty() }.size)
    }
}
