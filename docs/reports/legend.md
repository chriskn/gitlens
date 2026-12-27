---
title: "Legend"
description: "gitlens_metrics_legend: one line for every column and every summary field of the run, with its type, unit and description."
---

# Legend

The legend is written with every run, in every format: `csv/gitlens_metrics_legend.csv`, `json/gitlens_metrics_legend.json`, a sheet `metrics_legend` in the workbook and the page Legend in the HTML report. It says what each value of **this run** is, so a report explains itself without this site.

| Column | JSON key | Content |
|---|---|---|
| `File` | `file` | the table the value belongs to (the file name without `gitlens_` and the extension), or `summary` for a field of the summary |
| `Column` | `column` | the header of the column; for the summary the label of the field |
| `Type` | `type` | `text`, `integer`, `decimal`, `enum` or `boolean` |
| `Unit` | `unit` | what the value is counted in: `count`, `lines`, `days`, `ratio`, `score` or `none` |
| `Description` | `description` | what the value measures, its formula or definition, its unit and its source |

- Only the tables of the run are listed. A table that did not run, because its insight was not enabled, has no lines.
- The same label can mean something else in another table: `Commits` of a class, of a ticket and of an author are three values. The legend gives each its own description under its own `File`.
- The description is the text of the registry entry of the value. The workbook shows it as a comment on the header cell, the HTML report as a tooltip.
- A description names no file, option or fixed limit. The limits of the run are in the summary sheet of the workbook and on the Legend of the HTML report; they come from the configuration of the run, which is `Config` in the [summary](summary.md).
