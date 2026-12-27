---
title: "HTML report"
description: "The nine pages of the HTML report: which question each answers, how to follow a ticket to its classes, and what an incomplete run shows."
---

# HTML report

`-f html` writes a folder of nine pages. Open `html/index.html` with a double-click: the report needs no server and no network, and it sends nothing.

![The summary of a report](../assets/report/summary.png)

## The pages

| Page | Question |
|---|---|
| Summary | What was analysed, how does the repository work, what stands out? |
| Risks | Where is a look worth the time first? |
| Metrics | What are the values of a package or a class? |
| Coupling | What changes together? |
| Ownership | Who knows the code, and what is lost when somebody leaves? |
| Authors | Who works on what, and with whom? |
| Commits | When was the work done, which commits look risky, how good are the messages? |
| Work Items | What belongs to a pull request or a ticket, and which ones touched a class? |
| Legend | What does a column mean, and which limits did the run apply? |

Every page has the button "How to read this page". A header of a table explains its column. Tables can be sorted, filtered and searched, and a treemap shows the rows that the table shows.

## Following the work

- **From a class:** choose it on Metrics. From there go to its commits, its work items and the classes that change with it.
- **From a ticket:** choose it on Work Items. Below the table you see its commits and its classes; a class leads back to every ticket that changed it.
- **To the tracker and the host:** with [`links`](../configuration.md#links) in the configuration a commit and a work item have an address.

![A ticket with its commits and classes](../assets/report/work-items.png)

## Fixes

The pages say Fixes, Fix Ratio and Fix Storms where the files say `Bugfix Commits`, `Bugfix Commit Ratio` and `Bugfix Storms`; the Legend names both. With a file of [issue types](../configuration.md#types-of-tickets) the ticket decides what a fix is, and Work Items shows the types of the work over time.

## What if somebody leaves

Ownership counts the files that keep no author when the chosen people leave, and computes the Truck Factor again. It gives the numbers of [`gitlens offboard`](tools.md). Nothing is written into the report.

![The simulation on Ownership](../assets/report/ownership.png)

## When something is missing

- Without `--blame` the page Ownership and the history risk say what they need. The other pages are complete.
- Without issue keys Work Items is empty and names the reason.
- The checks on the Summary use the limits of the run ([`check` in the configuration](../configuration.md#check)). A rule without a limit is left out.

## Passing it on

The report is the whole folder `html/`, about 15 MB plus the data. Pass on the folder, not a single file. People are pseudonyms unless you ran with `--anonymize off`; see [Privacy](../privacy.md). The Summary shows the name of the folder of the repository, never its path.
