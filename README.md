# <img src="docs/assets/logo.svg" alt="" height="48" align="absmiddle"> GitLens

GitLens reads the history of a local Git repository and reports how often, by whom and together with what every file, class and package changed. The tables are written as CSV, JSON, Excel and HTML, and they join with the output of [jarlens](https://github.com/chriskn/jarlens), its sister tool for the code itself.

The analysis runs as a pipeline. It reads the history with `git log`, applies the `.mailmap`, filters merges and ignored messages, maps the files to classes and packages, computes the metrics and writes the tables. Names and e-mail addresses become pseudonyms unless you ask for the real ones. The repository is only read.

## What it does

- **Change** per file, class and package: commits, lines churned, age and idle time, bugfix commits.
- **Ownership:** main author by commits, degree of authorship from the commits, minor contributors from `git blame` (optional), Truck Factor of the project and of every package, files whose main author has left.
- **Change Coupling** between classes and between packages: which files change together.
- **Insights:** bugfix storms, late-night and weekend work, features per issue key, risk of a commit and of the history of a class, always named as heuristics.
- **Tools on a report:** `check` against limits, `diff` of two reports, `offboard` for the files of a person who leaves.

## Requirements

- Java 25 or newer to run it, and `git` 2.31 or newer on the `PATH`.
- A local Git repository to analyse.
- JDK 25 to build it from source.

## Usage

Download `gitlens-<version>.jar` from the [releases](https://github.com/chriskn/gitlens/releases) or build it with `./gradlew shadowJar` (the JAR is in `build/libs`). Then run:

```bash
java -jar gitlens-<version>.jar -i path/to/repo -o out
```

The default formats are `csv` and `json`. `xlsx` and `html` are available with `-f csv,json,xlsx,html`. `csv`, `json` and `html` write into a folder of the same name, `xlsx` writes `gitlens_report.xlsx` into the output directory. The read period, the branch, the insights, blame and the privacy mode are options of the same command, see the [CLI reference](docs/cli.md).

## Reports

| Format | Files |
|---|---|
| CSV | `csv/gitlens_<table>.csv` for the class, package and change coupling tables, the insights and the metrics legend |
| JSON | the same tables, one file each, and `json/gitlens_summary.json` |
| XLSX | `gitlens_report.xlsx` with one sheet per table |
| HTML | the folder `html/`: nine pages that open without a server, start with `html/index.html` |

## Documentation

The documentation is published at <https://chriskn.github.io/gitlens/> and lives in [`docs/`](docs/index.md):

- [Getting started](docs/getting-started.md), the [CLI reference](docs/cli.md) and the [configuration](docs/configuration.md)
- [Scope](docs/scope.md): what is read and what is not
- [Reports](docs/reports/index.md): every file and its columns
- [Metrics](docs/metrics/index.md), the [join with jarlens](docs/jarlens.md) and [privacy](docs/privacy.md)
- [Architecture](docs/architecture/index.md) and [contributing](docs/development/contributing.md)

The changes of each release are in the [CHANGELOG](CHANGELOG.md).

## Related work

The definitions follow the literature where there is one, for example Avelino et al. (Truck Factor), Fritz et al. (degree of authorship), Nagappan and Ball (relative churn), Gall et al. and Zimmermann et al. (logical coupling) and Tornhill (hotspots, temporal coupling). The full references are on the [sources page](docs/sources.md), together with related tools such as [Code Maat](https://github.com/adamtornhill/code-maat), [CodeScene](https://codescene.com/product/behavioral-code-analysis), [PyDriller](https://github.com/ishepard/pydriller) and [Git-Truck](https://github.com/git-truck/git-truck).

## Responsible use

A Git history names people. GitLens replaces names and e-mail addresses by pseudonyms by default; whoever turns that off is responsible for the lawful use of the result, including data protection law. See [privacy](docs/privacy.md).

## Disclaimer

> GitLens is 100 % LLM generated and was reviewed and tested from a product owner perspective. It was checked for correctness and performance on multiple repositories. There is no guarantee of any kind.

## License

GitLens is released under the [MIT License](LICENSE). The libraries it bundles are listed in [NOTICE](NOTICE).
