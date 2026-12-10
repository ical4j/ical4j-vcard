## 1. Tests first

- [x] 1.1 Add a JUnit 5 `VCardBuilderErrorTest` with a parameterized test over the #38 reproducers, run under strict hints, and the relaxed-only ones under relaxed hints:
  - `ADR;TYPE=work:;Szczecin` (strict), `GEO:abc`, `TZ:-05KIND00`, `BDAY:1983-02-43`, `URL:http://`, `UID:urn:`, `EMAIL;PREF=0:a@b.c`
  - `NOTE;TYPE:x`, `NOTE;LANGUAGE:x`, `EMAIL;PREF;INTERNET:a@b.c` (strict)
  - `NOTE;=:x`, `NOTE;;X-P=a:x`, `PHOTO;ENCODING=b` (strict)

  Each one asserts `ParserException`, the expected line number, that the message names the property where there is one, and a cause that is not `NullPointerException` or `ClassCastException`. The test resets the hints in `@AfterEach`.
- [x] 1.2 Add tests that must keep passing: `TEL;HOME;VOICE:+1 555` (both modes, `XParameter`s with null values), `EMAIL;PREF;INTERNET:a@b.c` (relaxed), `ADR;WORK:;Szczecin` (relaxed), `NOTE;X-P=a` (relaxed, skipped), and a QP continuation line `=0D=0ADeutschland` (both modes, skipped)
- [x] 1.3 Run the new tests and confirm the error cases fail for the current reasons (unchecked exceptions) and the lenient cases pass

## 2. Parameter constructors

- [x] 2.1 `Type(String)`: throw `IllegalArgumentException` for a null value (message names `TYPE`)
- [x] 2.2 `Language(String)`: throw `IllegalArgumentException` for a null value
- [x] 2.3 `Pref(String)`: throw `IllegalArgumentException` for a null value, leaving `Pref.Factory`'s relaxed bare-`PREF` path unchanged
- [x] 2.4 `SortAs(String)`, `Geo(String)` and `Tz(String)`: throw `IllegalArgumentException` for a null value. The fuzz run in 4.3 found these, and a probe of every known parameter name without a value confirmed no others NPE

## 3. VCardBuilder

- [x] 3.1 Pass the line number into `parseProperty`/`parseParameters` and declare `throws ParserException`
- [x] 3.2 `parseProperty`: when the name matches but there is no `:` value, throw `ParserException("Missing ':' in property [NAME]", lineNo)` under strict parsing, and return `null` (skip the line) under relaxed parsing
- [x] 3.3 `parseParameters`: throw `ParserException` for a parameter with an empty name, without otherwise changing the split logic (#39)
- [x] 3.4 `build(boolean)`: alongside `URISyntaxException`, catch `RuntimeException` around `parseProperty` and rethrow `ParserException("Invalid property [NAME]: <message>", totalLineNo, e)`. Leave `Error`s alone
- [x] 3.5 Update the `VCardBuilder#build()` Javadoc: it throws `ParserException` for malformed content, and the original exception is the cause

## 4. Verification

- [x] 4.1 Run `./gradlew check`: all existing tests and the new ones pass
- [x] 4.2 Parse every `.vcf` under `src/test/resources/samples` with both hint sets, before and after the change, and confirm no sample that parsed before now fails (any differences go in the PR description)
- [x] 4.3 Run `./gradlew fuzzPackage` and run `VCardBuilderParseFuzzer` for about 5 minutes with `--keep_going`. Confirm none of the #38 signatures remain, and no `WrappedRuntimeDefect` either. Record any new findings as follow-up issues instead of fixing them here
  - Result: about 607k execs in 5 minutes on the final code. None of the #38 signatures and no `WrappedRuntimeDefect` remain. Two findings are left, both outside `build()`: `VCard.toString()` throws on an accepted `REV` whose value has no date (NPE in `DateProperty.getValue`), and on one that is date-only (`REV:20071109`, `UnsupportedTemporalTypeException: HourOfDay`). They are left for a follow-up issue.
- [x] 4.4 Add a CHANGELOG entry noting the behaviour change: unchecked exceptions from `build()` are now `ParserException`, and a strict-mode property line without a colon is rejected
