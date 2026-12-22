## Why

`VCardBuilder` only treats a line as a property when its name matches `PROPERTY_NAME_PATTERN`. That pattern allows `[a-zA-Z]+` for IANA names and `X-[a-zA-Z-]+` for extensions. Any other line is skipped silently, with no exception and no `XProperty` (issue #46). So the following are lost in both strict and relaxed mode:

- standard names with a hyphen, such as `SORT-STRING`, which has a `SortString` factory that can never be reached
- `CONTACT-URI` (RFC 8605)
- `X-` names containing a digit, such as `X-ABC1` and `X-FOO-2`
- vendor names such as `VND-1234-FOO`

RFC 6350 §3.3 defines `name = iana-token / x-name`, where `iana-token = 1*(ALPHA / DIGIT / "-")`.

The pattern has a second job. It is the only thing that skips vCard 2.1 quoted-printable continuation lines: after a soft line break (a trailing `=`), the rest of the value is on the next physical line. That skip loses data too. In `vcard-antoni-outlook2003.vcf`, the `LABEL` value ends at `…67663=`, and its last line, `=0D=0ADeutschland`, is dropped. A wider name pattern would also start reading some continuation lines (`12;Berlin:…`) as properties.

## What Changes

- **Property names follow RFC 6350 §3.3.** `PROPERTY_NAME_PATTERN` becomes `[group "."] 1*(ALPHA / DIGIT / "-")`, followed by `;` or `:`. Names it newly accepts are built by their factory where there is one (`SORT-STRING` → `SortString`). Otherwise they become an `XProperty`, which ical4j already does for any unknown name in both modes, so no new failures appear.
- **Quoted-printable soft line breaks are joined.** In a property encoded as quoted-printable (`ENCODING=QUOTED-PRINTABLE`, or the bare vCard 2.1 `QUOTED-PRINTABLE` parameter), a line that ends with `=` is joined with the next line. The `=` is removed, as quoted-printable requires, and further soft breaks are joined the same way. The value stays quoted-printable encoded, as it is today.
  - Continuation lines therefore no longer depend on the name pattern to be skipped, and the text after a soft break is kept.
  - A `ParserException` for a joined property reports the line where the property starts.
- **Lines that still don't match are still skipped.** This includes names with characters outside the grammar, such as KDE Kontact's `X-messaging/gadu-All`, and a stray `=0D=0A…` line with no soft break before it. Both are still skipped silently, as today.
- **Fuzzing:**
  - `vcf.dict` gains `SORT-STRING`, `CONTACT-URI` and `X-FOO-2`;
  - `VCardParameterParsingFuzzer`'s property pool gains a hyphenated name and a name with a digit, so the strict reference check covers names.

Out of scope:
- **Decoding quoted-printable values:** values stay encoded, as today.
- **Accepting names outside the grammar under relaxed parsing,** such as `_` or `/`. That's left as an open question.
- **`UnfoldingReader`'s pushback-buffer limit,** which is an ical4j behaviour.

## Capabilities

### New Capabilities
<!-- None. -->

### Modified Capabilities
- `vcard-parsing`:
  - adds a requirement for property names following RFC 6350 §3.3, and one for joining quoted-printable soft line breaks;
  - modifies the "line without a colon" requirement, whose continuation-line scenario changes from "skipped" to "joined to its property".

## Impact

- **Code:**
  - `VCardBuilder`: `PROPERTY_NAME_PATTERN` is changed, and `build(boolean)` gains the soft-break join before `parseProperty`;
  - `src/fuzz`: dictionary and harness pool entries.
- **Behaviour:**
  - lines with hyphenated or digit-containing names now produce properties instead of being dropped;
  - quoted-printable values that span soft line breaks are now complete;
  - every sample is checked before and after, under both hint sets; the expected differences are the `LABEL` values in the two Outlook 2003 samples, which gain their last line.
- **API:** no signature changes. `PROPERTY_NAME_PATTERN` is package-private.
