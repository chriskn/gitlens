package com.github.chriskn.gitlens.anonymizer

import com.github.chriskn.gitlens.model.AuthorId
import org.slf4j.LoggerFactory
import java.io.File
import java.nio.file.Path

/**
 * Reads a .mailmap file and builds a canonical (name, email) → (canonical-name, canonical-email) mapping.
 *
 * Supported formats (same as Git):
 *   Canonical Name <canonical@email>
 *   Canonical Name <canonical@email> <other@email>
 *   <canonical@email> <other@email>
 *   Canonical Name <canonical@email> Other Name <other@email>
 */
class MailmapReader {

    private val log = LoggerFactory.getLogger(MailmapReader::class.java)

    data class MailmapEntry(
        val canonicalName: String?,
        val canonicalEmail: String,
        val matchName: String?,
        val matchEmail: String?,
    )

    fun read(repoPath: Path, overridePath: Path? = null): List<MailmapEntry> {
        val sources = buildList {
            overridePath?.toFile()?.takeIf { it.exists() }?.let { add(it) }
            repoPath.resolve(".mailmap").toFile().takeIf { it.exists() }?.let { add(it) }
        }

        if (sources.isEmpty()) return emptyList()

        val entries = mutableListOf<MailmapEntry>()
        for (file in sources) {
            entries += parseFile(file)
            log.debug("Loaded {} mailmap entries from {}", entries.size, file)
        }
        return entries
    }

    private fun parseFile(file: File): List<MailmapEntry> =
        file.readLines().mapNotNull { line ->
            val stripped = line.substringBefore('#').trim()
            if (stripped.isEmpty()) return@mapNotNull null
            parseLine(stripped)
        }

    private fun parseLine(line: String): MailmapEntry? {
        val emails = Regex("<([^>]*)>").findAll(line).map { it.groupValues[1] }.toList()
        if (emails.isEmpty()) return null

        // Extract names: text before first '<' and between angles
        val parts = line.split(Regex("<[^>]*>")).map { it.trim() }.filter { it.isNotEmpty() }

        return when (emails.size) {
            1 -> {
                // "Canonical Name <canonical@>" or "<canonical@>"
                val canonicalName = parts.firstOrNull()
                MailmapEntry(canonicalName, emails[0], null, null)
            }
            2 -> {
                if (parts.size >= 2) {
                    // "Canonical Name <canonical@> Other Name <other@>"
                    MailmapEntry(parts[0].ifEmpty { null }, emails[0], parts[1].ifEmpty { null }, emails[1])
                } else {
                    // "<canonical@> <other@>" or "Name <canonical@> <other@>"
                    val canonicalName = parts.firstOrNull()
                    MailmapEntry(canonicalName, emails[0], null, emails[1])
                }
            }
            else -> null
        }
    }
}

/**
 * Builds canonical AuthorId from (name, email) pairs using mailmap entries.
 */
class AuthorRegistry(mailmapEntries: List<MailmapReader.MailmapEntry>) {

    data class Canonical(val name: String, val email: String, val id: AuthorId)

    private val byEmail = mutableMapOf<String, MailmapReader.MailmapEntry>()
    private val byNameAndEmail = mutableMapOf<Pair<String, String>, MailmapReader.MailmapEntry>()

    init {
        for (entry in mailmapEntries) {
            if (entry.matchEmail != null) {
                val key = Pair(entry.matchName ?: "", entry.matchEmail.lowercase())
                if (entry.matchName != null) byNameAndEmail[key] = entry
                byEmail[entry.matchEmail.lowercase()] = entry
            }
        }
    }

    fun canonicalize(name: String, email: String): Canonical {
        val emailLower = email.lowercase().trim()
        val entry = byNameAndEmail[Pair(name, emailLower)] ?: byEmail[emailLower]
        val canonEmail = entry?.canonicalEmail?.lowercase() ?: emailLower
        val canonName = entry?.canonicalName ?: name
        return Canonical(canonName, canonEmail, AuthorId(canonEmail.ifEmpty { canonName.lowercase() }))
    }
}
