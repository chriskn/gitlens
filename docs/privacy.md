---
title: "Privacy"
description: "What GitLens does with names and e-mail addresses: pseudonyms by default, the salt, the mapping and the places where real names are shown on purpose."
---

# Privacy

A Git history names the people who wrote the code. GitLens treats that as personal data: **by default every name and e-mail address becomes a pseudonym**, in every table of every format, in the console, in the cache.

## Modes

`--anonymize` or `anonymize.mode` chooses what happens:

| Mode | What a report shows |
|---|---|
| `pseudonymize` (default) | `author-1a2b3c4d`: a keyed hash of the lower-case e-mail address. The same person has the same pseudonym in every run, table and insight as long as the salt is the same |
| `role-only` | `author-1`, `author-2` and so on, numbered by the first appearance in time. Not stable between runs |
| `off` | the real names |

## The salt

The pseudonym is an HMAC with a salt. The salt is created once in `~/.gitlens/salt` (`anonymize.saltFile`, or `--anon-salt <file>`), never in the repository and never in the output. Whoever has the salt can compute the pseudonym of an e-mail address, so keep it like a secret. A new salt gives new pseudonyms. The summary holds `Salt ID`, the first digits of a hash of the salt, so that you can tell whether two reports use the same pseudonyms.

## What is dropped

- **Commit messages.** A message is read for patterns (bugfix, issue key, Conventional Commits type) and dropped. No report holds the text of a message.
- **Bots.** `Automated Author` says that an author is a bot, read from the name and the address before the pseudonym replaces them. The report says so and holds neither.
- **The file of issue types.** Only the key and the type of a ticket are read. Titles, names and every other column of the export are in no report and no cache. The path of the file is part of `Config` in the summary.
- **Names in the caches.** In a run with pseudonyms the caches hold no names.
- A test searches every output format, the console output, the salt and the cache for real names and message text.

## Where real names appear on purpose

- **`gitlens scan` and `gitlens suggest-mailmap`** show the authors as they appear in the repository. They help you to clean the `.mailmap`; their output is for you and not for a report.
- **`--write-mapping`** writes `gitlens_anon_mapping.csv` (pseudonym, name, e-mail address) into the output folder itself, not into `csv/`, `json/` or `html/`, so that a format folder that you pass on never holds a real name.
- **`links` in the configuration** is written into the summary as you set it. An address can name your tracker or your repository, and with it your organisation.
- **`--anonymize off`** writes real names everywhere.

## Offboarding

`gitlens offboard` takes a pseudonym from the report. To find the pseudonym of a person you know by e-mail address, give the e-mail address and the salt file of the run (`--anon-salt`). The salt must belong to the report (`Salt ID`).

## Responsible use

GitLens describes how code changed and who changed it. It does not measure the work of a person. The output can be read as a ranking of people; do not use it for that. If you analyse the history of a team, the processing of its data needs a legal basis in your organisation, for example under the GDPR, and you are responsible for it.
