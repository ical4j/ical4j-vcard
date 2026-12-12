## 1. Baseline and tests first

- [x] 1.1 Record the parse results of every `.vcf` under `src/test/resources` with both hint sets, before any code change, as entities, properties, parameters and values, for comparison in 4.2
- [x] 1.2 Add a JUnit 5 `VCardBuilderPropertyNameTest` covering the `vcard-parsing` scenarios in this change:
  - `SORT-STRING`, `item1.SORT-STRING`, `CONTACT-URI`, `X-ABC1`, `X-FOO-2`, `VND-1234-FOO` kept, with either hint set
  - `X-messaging/gadu-All` skipped
  - quoted-printable soft break joined with `ENCODING=QUOTED-PRINTABLE` and with the bare `QUOTED-PRINTABLE` parameter, including two soft breaks in a row
  - `NOTE:a=` without quoted-printable not joined
  - stray `=0D=0A…` line skipped
  - a joined property rejected by its factory reports the first line's number
  - `SORT-STRING;X-P=a` without `:` gives `ParserException` under strict parsing
- [x] 1.3 Run the new tests and confirm the name and join cases fail for the current reasons while the "skipped" and "not joined" cases pass

## 2. Parser

- [x] 2.1 In `VCardBuilder`, change `PROPERTY_NAME_PATTERN` to `^([A-Za-z0-9-]+\.)?[A-Za-z0-9-]+(?=[;:])` and update its Javadoc
- [x] 2.2 In `build(boolean)`, before `parseProperty`, join quoted-printable soft line breaks:
  - only where the text before the first `:` declares quoted-printable;
  - remove the trailing `=`, and count the joined lines;
  - pass the first line's number to `parseProperty`;
  - stop at EOF or a blank line
- [x] 2.3 Check that existing tests referencing `PROPERTY_NAME_PATTERN` still hold, and update any that assert the old skipping of hyphenated names

## 3. Fuzzing

- [x] 3.1 Add `SORT-STRING`, `CONTACT-URI` and `X-FOO-2` to `src/fuzz/dictionaries/vcf.dict` (the first two were already there; added `X-FOO-2` and a `=\x0d\x0a` soft-break token)
- [x] 3.2 Add `SORT-STRING` and `X-FOO-2` to `VCardParameterParsingFuzzer`'s property pool, after confirming that both return the raw text from `getValue()`

## 4. Verification

- [x] 4.1 Run `./gradlew cleanTest check`: all existing tests and the new tests pass
  - Result: 1179 tests, 0 failures, 13 skipped. Two existing tests asserted the old behaviour and were updated: `PropertyNamePatternTest` (digits and hyphens in IANA names were "wrong") and `Outlook2003Test` (it pinned the `LABEL` truncated at `67663=`).
- [x] 4.2 Repeat the sample parse from 1.1 and diff it. The only expected differences are the Outlook 2003 `LABEL` values gaining their last line; any other difference is investigated and listed in the PR
  - Result: as expected, the only differences are the two Outlook 2003 `LABEL` values gaining `=0D=0ADeutschland` under relaxed hints. Strict hints reject both samples earlier, at a bare `PREF`. Totals are unchanged: 28 OK, 8 failures.
- [x] 4.3 Run `fuzzPackage`, then `VCardParameterParsingFuzzer` and `VCardBuilderParseFuzzer` for about 5 minutes each with `--keep_going`. Confirm there are no new finding signatures beyond the known #44 `REV` ones, and record the result
  - Result: `VCardParameterParsingFuzzer` ran about 5.8M execs in 5 minutes with no findings, including the new `SORT-STRING` and `X-FOO-2` names. `VCardBuilderParseFuzzer` ran about 607k execs (cov 1391, up from 1360). Its only two findings are the known `REV` signatures from #44 (an NPE for an empty value, and `UnsupportedTemporalTypeException` for a date-only value), so there are no new signatures.
- [x] 4.4 Add a CHANGELOG entry: RFC 6350 property names (#46) and joined quoted-printable soft line breaks
