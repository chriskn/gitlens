package com.github.chriskn.gitlens.anonymizer

import com.github.chriskn.gitlens.config.AnonymizeMode
import com.github.chriskn.gitlens.config.GitlensConfig
import com.github.chriskn.gitlens.model.Author
import com.github.chriskn.gitlens.model.AuthorId
import com.github.chriskn.gitlens.model.BlameEntry
import com.github.chriskn.gitlens.model.Commit
import com.github.chriskn.gitlens.model.CoAuthor
import com.github.chriskn.gitlens.model.RepositorySnapshot
import org.slf4j.LoggerFactory
import java.io.File
import java.nio.file.Path
import java.security.SecureRandom
import java.util.HexFormat
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

class AuthorAnonymizer(
    private val config: GitlensConfig,
    private val repoPath: Path,
) : Anonymizer {

    private val log = LoggerFactory.getLogger(AuthorAnonymizer::class.java)
    private val mode = config.anonymize.mode
    private val pseudonymCounter = mutableMapOf<AuthorId, Int>()

    private val salt: ByteArray by lazy { loadOrCreateSalt() }
    private var roleCounter = 0
    private val roleMap = mutableMapOf<AuthorId, String>()

    override fun anonymize(snapshot: RepositorySnapshot): RepositorySnapshot {
        if (mode == AnonymizeMode.OFF) return snapshot

        log.info("Anonymizing snapshot in mode={}", mode)

        val authorMapping = snapshot.authors.keys.associateWith { transformId(it) }

        val newAuthors = snapshot.authors.entries.associate { (id, author) ->
            val newId = authorMapping[id] ?: id
            newId to author.copy(
                id = newId,
                name = pseudonymName(id),
                email = if (mode == AnonymizeMode.ROLE_ONLY) "" else "${pseudonymName(id)}@anonymous",
            )
        }

        val newCommits = snapshot.commits.map { commit ->
            val newId = authorMapping[commit.authorId] ?: commit.authorId
            commit.copy(
                authorId = newId,
                authorName = pseudonymName(commit.authorId),
                authorEmail = if (mode == AnonymizeMode.ROLE_ONLY) "" else "${pseudonymName(commit.authorId)}@anonymous",
                committerName = pseudonymName(commit.authorId),
                committerEmail = if (mode == AnonymizeMode.ROLE_ONLY) "" else "${pseudonymName(commit.authorId)}@anonymous",
                coAuthors = commit.coAuthors.map { co ->
                    CoAuthor("anonymous", if (mode == AnonymizeMode.ROLE_ONLY) "" else "anonymous@anonymous")
                },
            )
        }

        val newBlame = snapshot.blameEntries.mapValues { (_, entry) ->
            entry.copy(
                linesByAuthor = entry.linesByAuthor.entries.associate { (id, lines) ->
                    (authorMapping[id] ?: id) to lines
                }
            )
        }

        return snapshot.copy(authors = newAuthors, commits = newCommits, blameEntries = newBlame)
    }

    private fun transformId(id: AuthorId): AuthorId = when (mode) {
        AnonymizeMode.OFF -> id
        AnonymizeMode.PSEUDONYMIZE -> AuthorId("author-${hmacHex(id.canonical).take(8)}")
        AnonymizeMode.ROLE_ONLY -> AuthorId(roleMap.getOrPut(id) { "role-${++roleCounter}" })
    }

    private fun pseudonymName(id: AuthorId): String = when (mode) {
        AnonymizeMode.OFF -> id.canonical
        AnonymizeMode.PSEUDONYMIZE -> "author-${hmacHex(id.canonical).take(8)}"
        AnonymizeMode.ROLE_ONLY -> roleMap.getOrPut(id) { "role-${++roleCounter}" }
    }

    private fun hmacHex(input: String): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(salt, "HmacSHA256"))
        val digest = mac.doFinal(input.toByteArray(Charsets.UTF_8))
        return HexFormat.of().formatHex(digest)
    }

    private fun loadOrCreateSalt(): ByteArray {
        val saltFile = File(repoPath.toFile(), config.anonymize.saltFile)
        if (saltFile.exists()) {
            return HexFormat.of().parseHex(saltFile.readText().trim())
        }
        val newSalt = ByteArray(32).also { SecureRandom().nextBytes(it) }
        saltFile.writeText(HexFormat.of().formatHex(newSalt))
        log.info("Generated new anonymization salt at {}", saltFile)
        return newSalt
    }
}
