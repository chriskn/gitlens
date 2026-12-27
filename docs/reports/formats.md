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
- A boolean is `true` or `false`, an enumeration its name (`PULL_REQUEST`), a date `yyyy-mm-dd`, a list of names one field with `;` between the names.
- An undefined value is an empty field.

## JSON

```json
{
  "schemaVersion": 3,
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
- A row is an object with the keys of the columns, in the order of the columns. Numbers keep three decimals, an undefined value is `null`, an empty list of names is an empty text.
- The summary is a single object, see [Summary](summary.md).

## Excel

`-f xlsx` writes `gitlens_report.xlsx`.

- The first sheet is `summary`. Below it the limits that the run applied are listed. After it come one sheet per table, named like the table.
- Integers and decimals are numbers (a decimal is rounded like the CSV text and shown with three decimals), text is text, an undefined value and an empty list of names are an empty cell. A cell holds at most 32,767 characters; a longer text, for example the keys of a release commit, is cut and ends with `...`. CSV and JSON keep the whole value.
- The header row is bold, frozen and has a filter. **Every header cell has a comment** with the description of the value, the same text as the legend.

## HTML

`-f html` writes the folder `html/` with nine pages; `html/index.html` is the start. [HTML report](html.md) describes them.

- `html/assets/` holds the scripts and styles of the pages and the licences of the bundled packages (`NOTICE`), `html/data/` one script per table with the values of the JSON files, the summary, the checks and the trace from ticket to commit to class.
- A page loads nothing from outside its folder. Every value is shown as text, also a name that holds markup.
- A header has the description of the value as a tooltip. The limits of the run are on the Legend.
