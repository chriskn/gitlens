package com.github.chriskn.gitlens

import com.github.chriskn.gitlens.fixtures.TestRepo
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.AfterEach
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
 * worked out by hand: a rename with a package change, a Kotlin file, the default package and a test file that the
 * default path filter leaves out.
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

    private val item = "    String name;\n    int price;\n    int stock;\n    String sku;\n    String unit;\n    " +
        "String note;\n}\n"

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
            author = "Ann",
            email = ann,
            date = "2026-01-10T10:00:00Z",
        )
        repo.commit(
            "fix: cart total",
            mapOf(
                "src/main/java/shop/Cart.java" to "package shop;\n\npublic class Cart {\n    int total;\n    int " +
                    "count;\n}\n"
            ),
            author = "Bob",
            email = bob,
            date = "2026-02-01T10:00:00Z",
        )
        repo.git(
            "mv",
            "src/main/java/shop/Item.java",
            "src/main/java/shop/model/Item.java".also {
                Files.createDirectories(repo.dir.resolve("src/main/java/shop/model"))
            }
        )
        repo.write("src/main/java/shop/model/Item.java", "package shop.model;\n\npublic class Item {\n$item")
        repo.commitAll("refactor: move item", author = "Ann", email = ann, date = "2026-02-15T10:00:00Z")
        repo.commit(
            "chore: touch cart and price",
            mapOf(
                "src/main/java/shop/Cart.java" to "package shop;\n\npublic class Cart {\n    int total;\n    int " +
                    "count;\n    int tax;\n}\n",
                "src/main/kotlin/shop/Price.kt" to "package shop.pricing\n\nobject Price {\n    val base = 2\n}\n",
            ),
            author = "Bob",
            email = bob,
            date = "2026-03-10T10:00:00Z",
        )
        repo.commit(
            "test: add cart test",
            mapOf("src/test/java/shop/CartTest.java" to "package shop;\nclass CartTest {}\n"),
            author = "Ann",
            email = ann,
            date = "2026-03-15T10:00:00Z"
        )
        return repo
    }

    private fun golden(name: String) = ClassTableTest::class.java.getResource(
        "/golden/$name"
    )!!.readText().replace("\r\n", "\n")
    private fun text(path: Path) = Files.readString(path).replace("\r\n", "\n")

    // ------------------------------------------------------------------ golden files

    @Test
    fun `the class table of the shop matches the values worked out by hand`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = shop(dir)
        assertThat(run("-i", repo.dir.toString(), "-o", out.toString(), "--anonymize", "off", "-f", "csv")).isEqualTo(0)
        assertThat(text(out.resolve("csv/gitlens_classes.csv"))).isEqualTo(golden("shop_classes.csv"))
    }

    @Test
    fun `the package table of the shop matches the values worked out by hand`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = shop(dir)
        assertThat(run("-i", repo.dir.toString(), "-o", out.toString(), "--anonymize", "off", "-f", "csv")).isEqualTo(0)
        assertThat(text(out.resolve("csv/gitlens_packages.csv"))).isEqualTo(golden("shop_packages.csv"))
    }

    @Test
    fun `json carries the same rows as csv`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = shop(dir)
        assertThat(run("-i", repo.dir.toString(), "-o", out.toString(), "--anonymize", "off")).isEqualTo(0)
        val json = text(out.resolve("json/gitlens_classes.json"))
        assertThat(json).contains("\"class\": \"shop.model.Item\"")
        assertThat(json).contains("\"fractalValue\": 0.444")
        assertThat(Regex("\"class\": \"").findAll(json).count()).isEqualTo(4)
    }

    // ------------------------------------------------------------------ change coupling

    private val couplingHeader = "Source,Target,Shared Commits,Commits Of Source,Commits Of Target,Coupling Degree," +
        "Jaccard Index,Coupling Type\n"

    @Test
    fun `the coupling tables of the shop match the values worked out by hand`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = shop(dir)
        Files.writeString(
            repo.dir.resolve("gitlens.yml"),
            "changeCoupling:\n  minSharedCommits: 2\n  minCouplingDegree: 0.3\n"
        )
        assertThat(run("-i", repo.dir.toString(), "-o", out.toString(), "--anonymize", "off", "-f", "csv")).isEqualTo(0)
        // Cart (3 commits) and Price (2) change together in the first and the fourth commit.
        assertThat(
            text(out.resolve("csv/gitlens_change_coupling_classes.csv"))
        ).isEqualTo(couplingHeader + "shop.Cart,shop.pricing.Price,2,3,2,0.800,0.667,CROSS_PACKAGE\n")
        assertThat(
            text(out.resolve("csv/gitlens_change_coupling_packages.csv"))
        ).isEqualTo(couplingHeader + "shop,shop.pricing,2,3,2,0.800,0.667,CROSS_PACKAGE\n")
        val packages = text(out.resolve("csv/gitlens_packages.csv")).lines()
        assertThat(packages.first { it.startsWith("shop,") }).isEqualTo("shop,1,3,7,1,2,1,1,7,5,0.333")
        assertThat(packages.first { it.startsWith("shop.pricing,") }).isEqualTo("shop.pricing,1,2,7,0,2,2,1,5,5,0.000")
        assertThat(packages.first { it.startsWith("shop.model,") }).isEqualTo("shop.model,1,2,12,0,1,1,0,10,28,0.000")
    }

    @Test
    fun `with the default thresholds the shop has no coupling and no commit is excluded`(
        @TempDir dir: Path,
        @TempDir out: Path
    ) {
        val repo = shop(dir)
        assertThat(run("-i", repo.dir.toString(), "-o", out.toString(), "--anonymize", "off", "-f", "csv")).isEqualTo(0)
        assertThat(text(out.resolve("csv/gitlens_change_coupling_classes.csv"))).isEqualTo(couplingHeader)
        assertThat(
            Regex("\"couplingCommitsExcluded\":\\s*0").containsMatchIn(text(out.resolve("json/gitlens_summary.json")))
        ).isTrue()
    }

    @Test
    fun `a big commit is excluded from the coupling and counted in the summary`(
        @TempDir dir: Path,
        @TempDir out: Path
    ) {
        val repo = shop(dir)
        Files.writeString(
            repo.dir.resolve("gitlens.yml"),
            "filters:\n  maxFilesPerCommit: 3\nchangeCoupling:\n  minSharedCommits: 1\n  minCouplingDegree: 0.1\n"
        )
        assertThat(run("-i", repo.dir.toString(), "-o", out.toString(), "--anonymize", "off", "-f", "csv")).isEqualTo(0)
        // The first commit has four files and is left out; Cart and Price still share the fourth commit.
        assertThat(
            text(out.resolve("csv/gitlens_change_coupling_classes.csv")).lines()[1]
        ).isEqualTo("shop.Cart,shop.pricing.Price,1,2,1,0.667,0.500,CROSS_PACKAGE")
        assertThat(
            Regex("\"couplingCommitsExcluded\":\\s*1").containsMatchIn(text(out.resolve("json/gitlens_summary.json")))
        ).isTrue()
    }

    // ------------------------------------------------------------------ pseudonyms

    @Test
    fun `with pseudonyms the table has no names and the same numbers`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = shop(dir)
        assertThat(run("-i", repo.dir.toString(), "-o", out.toString(), "-f", "csv")).isEqualTo(0)
        val csv = text(out.resolve("csv/gitlens_classes.csv"))
        assertThat(csv.contains("Ann") || csv.contains("Bob") || csv.contains("example.test")).isFalse()
        val cart = csv.lines().first { it.startsWith("shop.Cart,") }.split(",")
        assertThat(Regex("author-[0-9a-f]{8}").matches(cart[12])).describedAs("%s", cart[12]).isTrue()
        assertThat(cart[13]).isEqualTo("0.667")
    }

    @Test
    fun `no format of a pseudonymized run contains a name, with off the names are there`(
        @TempDir dir: Path,
        @TempDir out: Path
    ) {
        val repo = shop(dir)
        fun everything(dirOut: Path): String = Files.walk(dirOut).use { files ->
            files.filter { Files.isRegularFile(it) && !isBundled(dirOut, it) }.map { f ->
                if (f.fileName.toString().endsWith(".xlsx")) {
                    java.util.zip.ZipFile(
                        f.toFile()
                    ).use { zip ->
                        zip.entries().asSequence().joinToString(
                            "\n"
                        ) { e -> zip.getInputStream(e).readBytes().toString(Charsets.UTF_8) }
                    }
                } else {
                    Files.readString(f)
                }
            }.toList().joinToString("\n")
        }
        assertThat(
            run("-i", repo.dir.toString(), "-o", out.resolve("p").toString(), "-f", "csv,json,xlsx,html")
        ).isEqualTo(0)
        assertThat(out.resolve("p/gitlens_report.xlsx")).isRegularFile()
        assertThat(out.resolve("p/html/index.html")).isRegularFile()
        assertThat(everything(out.resolve("p"))).doesNotContain("Ann", "Bob", "example.test").contains("author-")
        assertThat(
            run("-i", repo.dir.toString(), "-o", out.resolve("o").toString(), "--anonymize", "off", "-f", "xlsx,html")
        ).isEqualTo(0)
        assertThat(everything(out.resolve("o"))).contains("Bob")
    }

    @Test
    fun `a pseudonym is the same in the class table of every run`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = shop(dir)
        run("-i", repo.dir.toString(), "-o", out.resolve("a").toString(), "-f", "csv")
        run("-i", repo.dir.toString(), "-o", out.resolve("b").toString(), "-f", "csv")
        assertThat(
            text(out.resolve("b/csv/gitlens_classes.csv"))
        ).isEqualTo(text(out.resolve("a/csv/gitlens_classes.csv")))
    }

    // ------------------------------------------------------------------ the period

    @Test
    fun `since cuts the history, a file that was not touched keeps its row without values`(
        @TempDir dir: Path,
        @TempDir out: Path
    ) {
        val repo = shop(dir)
        assertThat(
            run("-i", repo.dir.toString(), "-o", out.toString(), "--anonymize", "off", "-f", "csv", "-s", "2026-03-01")
        ).isEqualTo(0)
        val rows = text(out.resolve("csv/gitlens_classes.csv")).lines().drop(1).filter {
            it.isNotEmpty()
        }.associate { it.substringBefore(",") to it.split(",") }
        assertThat(rows.keys).isEqualTo(setOf("Main", "shop.Cart", "shop.model.Item", "shop.pricing.Price"))
        assertThat(rows.getValue("shop.Cart")[3]).isEqualTo("1")
        assertThat(rows.getValue("shop.pricing.Price")[3]).isEqualTo("1")
        // Item and Main were not touched since 2026-03-01: the row is there, the values are empty or zero.
        assertThat(rows.getValue("shop.model.Item")[3]).isEqualTo("0")
        assertThat(rows.getValue("shop.model.Item")[12]).isEqualTo("")
        assertThat(rows.getValue("Main")[9]).isEqualTo("")
    }

    @Test
    fun `until reads the files of the last commit in the period`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = shop(dir)
        assertThat(
            run(
                "-i",
                repo.dir.toString(),
                "-o",
                out.toString(),
                "--anonymize",
                "off",
                "-f",
                "csv",
                "--until",
                "2026-02-20"
            )
        ).isEqualTo(0)
        val rows = text(out.resolve("csv/gitlens_classes.csv")).lines().drop(1).filter {
            it.isNotEmpty()
        }.associate { it.substringBefore(",") to it.split(",") }
        val cart = rows.getValue("shop.Cart")
        assertThat(cart[3]).isEqualTo("2")
        assertThat(cart[9]).isEqualTo("41")
        assertThat(cart[10]).isEqualTo("19")
        assertThat(rows.getValue("shop.pricing.Price")[3]).isEqualTo("1")
    }

    @Test
    fun `an include path narrows the table to a directory`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = shop(dir)
        Files.writeString(repo.dir.resolve("gitlens.yml"), "analysis:\n  includePaths: [src/main/java/shop]\n")
        assertThat(run("-i", repo.dir.toString(), "-o", out.toString(), "--anonymize", "off", "-f", "csv")).isEqualTo(0)
        val classes = text(out.resolve("csv/gitlens_classes.csv")).lines().drop(1).filter {
            it.isNotEmpty()
        }.map { it.substringBefore(",") }
        assertThat(classes).isEqualTo(listOf("shop.Cart", "shop.model.Item"))
    }

    @Test
    fun `no exclude paths bring the test class back`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = shop(dir)
        Files.writeString(repo.dir.resolve("gitlens.yml"), "analysis:\n  excludePaths: []\n")
        assertThat(run("-i", repo.dir.toString(), "-o", out.toString(), "--anonymize", "off", "-f", "csv")).isEqualTo(0)
        assertThat(
            text(out.resolve("csv/gitlens_classes.csv"))
        ).contains("shop.CartTest,shop,src/test/java/shop/CartTest.java")
    }

    @Test
    fun `a repository without source files gives empty tables`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = TestRepo(dir)
        repo.commit("docs", mapOf("README.md" to "hi\n"), date = "2026-01-01T10:00:00Z")
        assertThat(run("-i", repo.dir.toString(), "-o", out.toString(), "-f", "csv")).isEqualTo(0)
        assertThat(text(out.resolve("csv/gitlens_classes.csv")).lines().filter { it.isNotEmpty() }.size).isEqualTo(1)
        assertThat(text(out.resolve("csv/gitlens_packages.csv")).lines().filter { it.isNotEmpty() }.size).isEqualTo(1)
    }
}
