package com.github.chriskn.gitlens.anonymizer

import com.github.chriskn.gitlens.config.ConfigException
import com.github.chriskn.gitlens.model.HistoryCommit
import com.github.chriskn.gitlens.model.Identity
import com.github.chriskn.gitlens.model.MappingRow
import java.io.IOException
import java.nio.charset.CharacterCodingException
import java.nio.charset.StandardCharsets
import java.nio.file.FileAlreadyExistsException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.HexFormat
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/** The commits after pseudonymization, and who is who. */
class Anonymized(val commits: List<HistoryCommit>, val mapping: List<MappingRow>)

/** The user's directory for the salt and the cache; `gitlens.home` (system property) or `GITLENS_HOME` redirect it. */
object GitlensHome {
    fun dir(): Path {
        val configured = System.getProperty("gitlens.home") ?: System.getenv("GITLENS_HOME")
        return if (configured != null) Path.of(configured) else Path.of(System.getProperty("user.home"), ".gitlens")
    }

    /** `~/.gitlens/x` resolves below [dir], any other `~/x` below the user's home. */
    fun expand(path: String): Path = when {
        path == "~/.gitlens" -> dir()
        path.startsWith("~/.gitlens/") -> dir().resolve(path.removePrefix("~/.gitlens/"))
        path.startsWith("~/") -> Path.of(System.getProperty("user.home")).resolve(path.removePrefix("~/"))
        else -> Path.of(path)
    }
}

/**
 * The salt of the pseudonyms. Without a file one is created once, **outside** the analysed
 * repository and the output directory, so runs on the same machine give the same pseudonyms and the salt is never
 * published with a report.
 */
object SaltStore {

    fun load(saltPath: String, repo: Path, output: Path): ByteArray {
        val file = GitlensHome.expand(saltPath).toAbsolutePath().normalize()
        for ((label, dir) in listOf("repository" to repo, "output directory" to output)) {
            if (file.startsWith(dir.toAbsolutePath().normalize())) {
                refuse("$file must not be inside the $label ($dir); the salt must not be published with a report")
            }
        }
        return try {
            (if (Files.exists(file)) null else create(file)) ?: read(file)
        } catch (e: CharacterCodingException) {
            refuse("$file is not a text file in UTF-8", e)
        } catch (e: IOException) {
            refuse("$file cannot be used (${e.javaClass.simpleName}: ${e.message})", e)
        }
    }

    private fun refuse(problem: String, cause: Exception? = null): Nothing =
        throw ConfigException(listOf("anonymize.saltFile: the salt file $problem."), cause)

    /** A new salt in [file], or null when another run created the file in the meantime. */
    private fun create(file: Path): ByteArray? {
        val hex = HexFormat.of().formatHex(ByteArray(SALT_BYTES).also { SecureRandom().nextBytes(it) })
        Files.createDirectories(file.parent)
        return try {
            Files.writeString(file, hex, StandardCharsets.UTF_8, StandardOpenOption.CREATE_NEW)
            hex.toByteArray(StandardCharsets.UTF_8)
        } catch (ignored: FileAlreadyExistsException) {
            null
        }
    }

    /** The salt in [file]. An empty file can be one that another run is just creating, so it gets a moment. */
    private fun read(file: Path): ByteArray {
        repeat(READ_TRIES) { attempt ->
            val text = Files.readString(file, StandardCharsets.UTF_8).trim()
            if (text.isNotEmpty()) return text.toByteArray(StandardCharsets.UTF_8)
            if (attempt < READ_TRIES - 1) Thread.sleep(READ_PAUSE_MILLIS)
        }
        refuse("$file is empty")
    }

    /** The first 8 hex characters of SHA-256 of the salt. Reports with the same id name people alike. */
    fun id(
        salt: ByteArray
    ): String = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(salt)).take(SALT_ID_LENGTH)
}

/**
 * Replaces every name and e-mail address by a pseudonym and removes the raw message text. It runs once, after
 * `.mailmap` and before the filters, so analyzers and writers only ever see pseudonyms.
 *
 * - `pseudonymize`: `author-` plus the first 8 hex characters of HMAC-SHA256(salt, canonical identity). The same salt
 *   gives the same pseudonym in every run, file and insight.
 * - `role-only`: `author-1`, `author-2` … in the order of the first appearance in time. Not stable across runs.
 * - `off`: nothing changes.
 */
class Pseudonymizer(private val mode: String, private val salt: ByteArray) {

    fun apply(commits: List<HistoryCommit>): Anonymized {
        if (mode == "off") return Anonymized(commits, emptyList())
        val names = HashMap<String, String>()
        val mapping = LinkedHashMap<String, MappingRow>()
        val roles = HashMap<String, String>()
        val owners = HashMap<String, String>()

        fun alias(id: Identity): Identity {
            val key = id.key()
            val pseudonym = names.getOrPut(key) {
                if (mode == "pseudonymize") {
                    // 8 hex characters; if two people ever collide, the one seen later gets a longer pseudonym.
                    val hash = hmac(key)
                    var length = PSEUDONYM_HEX_LENGTH
                    while (owners[hash.take(length)].let { it != null && it != key }) length += 2
                    owners[hash.take(length)] = key
                    "author-" + hash.take(length)
                } else {
                    roles.getOrPut(key) { "author-${roles.size + 1}" }
                }
            }
            mapping.putIfAbsent(pseudonym, MappingRow(pseudonym, id.name, id.email.orEmpty()))
            return Identity(pseudonym, null)
        }

        // role-only numbers by first appearance in time, so the walk goes from the oldest commit to the newest.
        val order = if (mode == "role-only") {
            commits.sortedWith(
                compareBy({ it.committed.instant }, { it.sha })
            )
        } else {
            commits
        }
        val byCommit = HashMap<String, HistoryCommit>(commits.size * 2)
        for (c in order) {
            val author = alias(c.author)
            val coAuthors = c.features.coAuthors.map { alias(it) }
            byCommit[c.sha] = c.copy(author = author, message = null, features = c.features.copy(coAuthors = coAuthors))
        }
        return Anonymized(commits.map { byCommit.getValue(it.sha) }, mapping.values.sortedBy { it.pseudonym })
    }

    /**
     * The pseudonym `pseudonymize` gives an identity (8 hex characters; a collision lengthening is not reproduced), for
     * `gitlens offboard`.
     */
    fun pseudonymFor(id: Identity): String = "author-" + hmac(id.key()).take(PSEUDONYM_HEX_LENGTH)

    private fun hmac(input: String): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(salt, "HmacSHA256"))
        return HexFormat.of().formatHex(mac.doFinal(input.toByteArray(StandardCharsets.UTF_8)))
    }
}

private const val SALT_BYTES = 32
private const val READ_TRIES = 20
private const val READ_PAUSE_MILLIS = 50L
private const val SALT_ID_LENGTH = 8
private const val PSEUDONYM_HEX_LENGTH = 8
