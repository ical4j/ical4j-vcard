## Context

`VCardBuilder.build(boolean)` reads unfolded lines one at a time. Each line that isn't `BEGIN`/`END` goes to `parseProperty`, which returns `null` (skip) when `PROPERTY_NAME_PATTERN` doesn't match:

```
^(([a-zA-Z-\d]+\.)?[a-zA-Z]+(?=[;:]))|(([a-zA-Z-\d]+\.)?[Xx]-[a-zA-Z-]+(?=[;:]))
```

Measurements on `develop`:
- **Samples:** across all 529 unfolded lines of every sample, the RFC pattern below picks out the same property name on every line as the current one. Five lines are skipped by both:
  - the two quoted-printable continuations `=0D=0ADeutschland`, from the Outlook 2003 samples;
  - three KDE Kontact lines named `X-messaging/<service>-All`, whose `/` is outside the grammar.
- **Unknown names:** `PropertyBuilder` with the vCard factories builds any unknown name (`FOO`, `CONTACT-URI`, `X-ABC1`, `VND-1234-FOO`) as an `XProperty` under both hint sets, and `SORT-STRING` as `SortString`. Recognising a name therefore never raises a new exception by itself.
- **Quoted-printable continuations:** the text after a soft break is lost today. The Outlook 2003 `LABEL` ends `…67663=`.

## Goals / Non-Goals

**Goals:**
- Property names follow RFC 6350 §3.3 (`iana-token / x-name`, with an optional group).
- vCard 2.1 quoted-printable values that span soft line breaks are read in full, without relying on the name pattern to skip their continuation lines.
- Every other sample parses exactly as before.

**Non-Goals:**
- Decoding quoted-printable values (they stay encoded, as today).
- Relaxed acceptance of names outside the grammar (`_`, `/`).
- vCard 2.1 base64 bodies, which are folded and so already joined by `UnfoldingReader`.

## Decisions

### Pattern: `^([A-Za-z0-9-]+\.)?[A-Za-z0-9-]+(?=[;:])`
This is a direct transcription of the grammar: `group = 1*(ALPHA / DIGIT / "-")`, `iana-token = 1*(ALPHA / DIGIT / "-")`. `x-name` is a subset of `iana-token`, so a separate `X-` alternative isn't needed. The pattern is still anchored, and it still needs a following `;` or `:`. So base64 data lines (no `;` or `:`), stray quoted-printable fragments (which start with `=`) and names containing `/` or a space keep being skipped.

*Alternative:* also accept `_` in names under relaxed parsing. Deferred; see Open Questions.

### Join soft line breaks in `build(boolean)`, before `parseProperty`
A soft line break exists only inside a quoted-printable value, so the join is limited to lines whose parameters declare quoted-printable:

```
QP_PROPERTY = (?i)^[^:]*;(ENCODING=)?QUOTED-PRINTABLE(?=[;:])
while QP_PROPERTY matches line and line ends with '=' and another line can be read:
    line := line without its trailing '=' + next line;  totalLineNo++
```

- The check looks only at text before the first `:`. vCard 2.1 parameters, which are the only place this encoding appears, are never quoted, so that text is exactly the parameter section.
- The `=` is removed because in quoted-printable a trailing `=` is always a soft break; a literal `=` is written `=3D`.
- The joined line is then handled exactly like any other line.
- The line number used for errors is the number of the property's first line.
- A blank line or EOF after the `=` ends the join, leaving the value as it is today.

*Alternative:* keep skipping the continuation and only widen the name pattern. Rejected for two reasons: the continuation text stays lost, and a continuation such as `12;Berlin:…` would start to parse as a property named `12`.

### Keep the fuzz reference simple
The parameter harness's property pool gains `SORT-STRING` (free text, whose `getValue()` returns the raw text) and `X-FOO-2`. Both are checked for name, group, parameters and value like the existing pool. The parse harness dictionary gains the new names so mutation can reach them.

## Risks / Trade-offs

- [A non-quoted-printable line that happens to end with `=` is joined] → The join requires a quoted-printable declaration before the first `:`. Without one, nothing changes.
- [Joined quoted-printable values change the model] → This is intended: they gain the text that was lost. The before/after sample check lists the differences, and only the two Outlook 2003 `LABEL`s are expected to change.
- [Newly recognised names make strict parsing stricter] → A line that was dropped may now reach its factory and be rejected. `SORT-STRING` accepts any text. All other new names become `XProperty`s, which accept any value. A line with parameters but no `:` now raises `ParserException` under strict parsing, as the existing requirement says, instead of being dropped. This is covered by a test.

## Open Questions

- Should relaxed parsing keep lines whose names fall outside the grammar (`X-messaging/gadu-All`, names with `_`) as `XProperty`s instead of dropping them? That would be a separate change, since it makes relaxed mode accept names the RFC forbids.
