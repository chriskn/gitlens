package com.github.chriskn.gitlens.reader

import com.github.chriskn.gitlens.model.RepositorySnapshot
import java.nio.file.Path

/** Reads Git history and blame data from a local repository. */
interface RepositoryReader {
    fun read(repoPath: Path, config: com.github.chriskn.gitlens.config.GitlensConfig): RepositorySnapshot
}
