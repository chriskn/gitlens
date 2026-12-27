package com.github.chriskn.gitlens.model

/**
 * What the HTML report shows besides the tables and the summary: the name of the repository, which is that of its
 * folder and never a path, the package that holds most classes, and the rules of `check` with their default limits.
 */
class ReportContext(val repository: String, val rootPackage: String, val checks: List<CheckOutcome>)
