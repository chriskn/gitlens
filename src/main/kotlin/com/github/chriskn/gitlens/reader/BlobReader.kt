package com.github.chriskn.gitlens.reader

import org.eclipse.jgit.errors.LargeObjectException
import org.eclipse.jgit.lib.FileMode
import org.eclipse.jgit.lib.ObjectId
import org.eclipse.jgit.lib.Repository
import org.eclipse.jgit.revwalk.RevTree
import org.eclipse.jgit.revwalk.RevWalk
import org.eclipse.jgit.storage.file.FileRepositoryBuilder
import org.eclipse.jgit.treewalk.TreeWalk
import java.io.IOException
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets
import java.nio.file.Path

/** The files that were read and the ones that could not be. */
class BlobScan<T>(val items: List<T>, val skipped: List<String>)

/**
 * Reads files from the Git objects of a commit, without a checkout (JGit is only used for
 * blobs and blame). Submodules (gitlinks, whose object is not in this repository) and symbolic links are skipped. A
 * text that is not valid UTF-8 is decoded with replacement characters.
 */
object BlobReader {

    private const val MAX_BYTES = 16 * 1024 * 1024

    /** For every file of the tree of [sha] that [accept] takes, [scan] gets the path and the decoded text. */
    fun <T> readFiles(repo: Path, sha: String, accept: (String) -> Boolean, scan: (String, String) -> T): BlobScan<T> {
        val items = ArrayList<T>()
        val skipped = ArrayList<String>()
        walkTree(repo, sha) { r, tw ->
            val path = pathOf(tw)
            if (accept(path)) {
                try {
                    val bytes = r.open(tw.getObjectId(0)).getCachedBytes(MAX_BYTES)
                    items += scan(path, decode(bytes))
                } catch (ignored: LargeObjectException) {
                    skipped += path
                } catch (ignored: IOException) {
                    skipped += path
                }
            }
        }
        return BlobScan(items, skipped)
    }

    /**
     * The paths of the tree of [sha] that [accept] takes, without reading any blob. Submodules and symbolic links are
     * skipped.
     */
    fun listPaths(repo: Path, sha: String, accept: (String) -> Boolean): List<String> {
        val paths = ArrayList<String>()
        walkTree(repo, sha) { _, tw -> pathOf(tw).let { if (accept(it)) paths.add(it) } }
        return paths
    }

    /** The path as the reader of the history has it: a path that is not UTF-8 holds replacement characters in both. */
    private fun pathOf(tw: TreeWalk): String = decode(tw.rawPath)

    /** Calls [visit] for every entry of the tree of [sha] except submodules and symbolic links. */
    private fun walkTree(repo: Path, sha: String, visit: (Repository, TreeWalk) -> Unit) {
        open(repo).use { r ->
            RevWalk(r).use { walk -> visitEntries(r, walk.parseCommit(ObjectId.fromString(sha)).tree, visit) }
        }
    }

    private fun visitEntries(r: Repository, tree: RevTree, visit: (Repository, TreeWalk) -> Unit) {
        TreeWalk(r).use { tw ->
            tw.addTree(tree)
            tw.isRecursive = true
            while (tw.next()) {
                val mode = tw.getFileMode(0)
                if (mode != FileMode.GITLINK && mode != FileMode.SYMLINK) visit(r, tw)
            }
        }
    }

    private fun open(repo: Path): Repository =
        FileRepositoryBuilder().findGitDir(repo.toFile()).readEnvironment().build()

    private fun decode(bytes: ByteArray): String =
        StandardCharsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPLACE)
            .onUnmappableCharacter(CodingErrorAction.REPLACE)
            .decode(java.nio.ByteBuffer.wrap(bytes)).toString()
}
