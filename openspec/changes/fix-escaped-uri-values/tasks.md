## 1. Baseline and tests first

- [x] 1.1 Record the parse results of every `.vcf` under `src/test/resources` with both hint sets, before any code change, for comparison in 4.2
- [x] 1.2 Add a JUnit 5 `VCardBuilderEscapedUriTest` covering the scenarios in this change:
  - `item3.URL:https\://…` with relaxed hints (the unescaped value and group `ITEM3`) and with strict hints (`ParserException`)
  - escaped comma and semicolon in a URL query
  - `MEMBER`, `IMPP`, `UID`, `CALADRURI` with escaped colons
  - `NOTE:a\:b` unchanged, compared with the same line parsed today
  - `URL:http\\://` still rejected, with the original exception as cause and the retry's failure as suppressed
- [x] 1.3 Run the new tests and confirm the relaxed retry cases fail for the current reason while the strict, text and double-backslash cases pass

## 2. Parser

- [x] 2.1 In `VCardBuilder.parseProperty`, factor the `PropertyBuilder` construction into a helper that takes the value, and on a `RuntimeException` under relaxed parsing with a `URISyntaxException` cause and an escaped `:`, `;` or `,`, retry once with `\\([:;,])` → `$1`
- [x] 2.2 If the retry fails, throw the original `ParserException` (message and cause from the first attempt) with the retry's exception added as suppressed
- [x] 2.3 Update the `parseProperty` Javadoc

## 3. Fuzzing

- [x] 3.1 Add `"\\:"` to `src/fuzz/dictionaries/vcf.dict`

## 4. Verification

- [x] 4.1 Run `./gradlew cleanTest check --rerun`: all tests pass
  - Result: 1190 tests, 0 failures, 13 skipped.
- [x] 4.2 Repeat the sample parse from 1.1 and diff it. No differences are expected, since no sample has an escaped URI; any difference is investigated
  - Result: identical (28 OK, 8 failures), as expected.
- [x] 4.3 Run `fuzzPackage`, then `VCardBuilderParseFuzzer` and `VCardOutputRoundTripFuzzer` for about 5 minutes each with `--keep_going`. Confirm there are no new finding signatures beyond the known #40 and #44 ones, and record the result
  - Result: `VCardBuilderParseFuzzer` ran about 504k execs (cov 1417). Its only findings are the two known `REV` signatures (#44).
  - `VCardOutputRoundTripFuzzer` ran about 468k execs (cov 1304), with 6 signatures, none involving an escaped URI:
    - four are known #40 parts: the 75-octet line, a null re-parse message (`END:VCARD` with a trailing space), an illegal parameter name, and lost caret quotes;
    - `item1.EMAIL;type=INTER^nNET` is an older bug: `^n` decodes to a newline, which `TYPE` writes back raw, splitting the line. It belongs with #40 part 2;
    - `LANO;PREF=;…` under strict hints is a regression from #47: `PREF=` now reaches `Pref.Factory` as `""` instead of null, is accepted as a bare `PREF`, and is written back as one, which strict parsing rejects. It's to be fixed separately. A probe of every known parameter name with an empty value shows `PREF` is the only one whose round trip breaks.
- [x] 4.4 Add a CHANGELOG entry: relaxed parsing accepts text-escaped delimiters in URI values (#19)
