---
title: "Formats"
description: "CSV, JSON, Excel and HTML: the rules of each format and what only some of them offer."
---

# Formats

All four formats show the same values. They differ in how they present them.

## CSV

- UTF-8 without a byte order mark, comma as separator, `\n` as line break.
- The first line is the header of labels. A field is put in double quotes, with inner quotes doubled, when it holds a comma, a quote or a line break.
- A dot is the decimal separator, a decimal number has three decimals (`0.250`), a rounding of half up. Integers have none.
- A boolean is `true` or `false`, an enumeration its name (`REFACTOR`), a date `yyyy-mm-dd`, a list of names one field with `;` between the names.
- An undefined value is an empty field.

## JSON

```json
{
  "schemaVersion": 2,
  "table": "classes",
  "columns": [
    { "key": "class", "label": "Class", "type": "text" }
  ],
  "rows": [
    { "class": "shop.model.Item", "linesChurned": 550 }
  ]
}
```

- `table` is the file name without `gitlens_`. `columns` lists the columns in order with the key, the label and the type (`text`, `integer`, `decimal`, `enum` or `boolean`); a reader needs no other description of the file.
- A row is an object with the keys of the columns, in the order of the columns. Numbers keep three decimals, an undefined value is `null`.
- The summary is a single object, see [Summary](summary.md).

## Excel

`-f xlsx` writes `gitlens_report.xlsx`.

- The first sheet is `summary`. Below it the limits that the run applied are listed. After it come one sheet per table, named like the table.
- Integers and decimals are numbers (a decimal is rounded like the CSV text and shown with three decimals), text is text, an undefined value is an empty cell. A cell holds at most 32,767 characters; a longer text, for example the keys of a release commit, is cut and ends with `...`. CSV and JSON keep the whole value.
- The header row is bold, frozen and has a filter. **Every header cell has a comment** with the description of the value, the same text as the legend.

## HTML

`-f html` writes one self-contained page, `html/index.html`, without external resources.

- The overview shows the summary and the limits of the run. Below it every table has a section with a filter box; a click on a header sorts the column.
- A header has the description of the value as a tooltip. In a column of numbers the header shows the short label when there is one (`Churn` for `Lines Churned`, `Days Idle` for `Days Since Last Change`, `LOC` for `Lines of Code`), and the tooltip names the full label.
- The page has a light theme only. Every value is escaped.
