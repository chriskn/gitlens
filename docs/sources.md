---
title: "Sources and related work"
description: "The papers and tools that the definitions of GitLens follow, and the tools that do related work."
---

# Sources and related work

GitLens takes names and definitions from the literature where there is one, and says where it does not. [Design decisions](metrics/design-decisions.md) lists what is an own choice.

## Papers

| Paper | Used for |
|---|---|
| Avelino, Passos, Hora, Valente (2016): [A Novel Approach for Estimating Truck Factors](https://arxiv.org/abs/1604.06766), ICPC | degree of authorship, authors of a file, Truck Factor |
| Fritz et al. (2010): [A Degree-of-Knowledge Model to Capture Source Code Familiarity](https://www.cs.ubc.ca/~fritz/papers/icse10_dok_web.pdf) | the weights of the degree of authorship |
| Ferreira, Mombach, Valente (2017): [A Comparison of Three Algorithms for Computing Truck Factors](https://doi.org/10.1109/ICPC.2017.35), ICPC | the other Truck Factor algorithms, and why `Majority Author Count` is not one |
| Bird et al. (2011): [Don't Touch My Code!](https://www.microsoft.com/en-us/research/wp-content/uploads/2016/02/bird2011dtm.pdf), FSE | ownership by commits, minor contributors |
| D'Ambros, Lanza, Gall (2005): [Fractal Figures](https://www.inf.usi.ch/lanza/PUBS/P/DAmb2005b.pdf), VISSOFT | `Fractal Value` |
| Nagappan, Ball (2005): [Use of Relative Code Churn Measures to Predict System Defect Density](https://www.microsoft.com/en-us/research/wp-content/uploads/2016/02/icse05churn.pdf) | churn and relative churn |
| Gall et al. (1998): [Detection of Logical Coupling Based on Product Release History](https://plg.uwaterloo.ca/~migod/846/papers/gall-coupling.pdf) | logical coupling |
| D'Ambros, Lanza, Robbes (2009): On the Relationship Between Change Coupling and Software Defects, WCRE | the name Change Coupling |
| Zimmermann et al. (2005): [Mining Version Histories to Guide Software Changes](https://doi.org/10.1109/TSE.2005.72), TSE | leaving out large change sets |
| Śliwerski, Zimmermann, Zeller (2005): [When Do Changes Induce Fixes?](https://doi.org/10.1145/1083142.1083147), MSR | linking fixes to changes, the pattern approach as its simplification |
| Eyolfson et al. (2011): [Do Time of Day and Developer Experience Affect Commit Bugginess?](https://patricklam.ca/papers/11.msr.time-of-day.pdf), MSR | the late-night window |
| Kamei et al. (2013): [A Large-Scale Empirical Study of Just-in-Time Quality Assurance](https://doi.org/10.1109/TSE.2012.70), TSE | size and spread of a commit as risk factors |
| Hindle, German, Holt (2008): [What Do Large Commits Tell Us?](https://doi.org/10.1145/1370750.1370773) | large commits are mostly restructurings |
| Mockus, Weiss (2000): [Predicting Risk of Software Changes](https://mockus.org/papers/bltj13.pdf) | experience of the author as a risk factor |
| Cataldo, Herbsleb, Carley (2008): [Socio-Technical Congruence](https://herbsleb.org/web-pubs/pdfs/cataldo-socio-2008.pdf) | the idea behind `Coordination Gap Ratio` |

## Books and specifications

- Adam Tornhill: [Your Code as a Crime Scene](https://pragprog.com/titles/atcrime2/your-code-as-a-crime-scene-second-edition/), 2nd edition: hotspots, change frequency, temporal coupling.
- [Conventional Commits 1.0.0](https://www.conventionalcommits.org/): the types of `Conventional Type`.

## Related tools

| Tool | What it does | How GitLens differs |
|---|---|---|
| [jarlens](https://github.com/chriskn/jarlens) | static analysis of the bytecode of a JAR: coupling, cycles, complexity | the sister tool for the code itself; the [join](jarlens.md) gives hotspots |
| [Code Maat](https://github.com/adamtornhill/code-maat) | analyses of a VCS log: coupling, age, authors, communication | GitLens reads the repository itself and adds ownership by blame, class and package keys and several formats. Its `Coupling Degree` and the limit for large commits follow Code Maat |
| [CodeScene](https://codescene.com/product/behavioral-code-analysis) | behavioural code analysis as a product | commercial, with code health and hotspots from the source; GitLens measures only the history and says so |
| [PyDriller](https://github.com/ishepard/pydriller) | a Python framework to mine repositories | a library for your own analysis; GitLens is a ready tool with fixed outputs |
| [git-of-theseus](https://github.com/erikbern/git-of-theseus) | how code ages, as plots | plots of survival, where GitLens writes tables |
| [Git-Truck](https://github.com/git-truck/git-truck) | a treemap of a repository | an interactive view; GitLens writes tables to join and to filter |

A tool that is named here does related work. GitLens does not claim to give the same numbers as any of them.
