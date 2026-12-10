## 1. Baseline and tests first

- [x] 1.1 Record the parse results of every `.vcf` under `src/test/resources` with both hint sets, before any code change, as entity and property counts plus each property's parameters, for comparison in 4.2
- [x] 1.2 Add a JUnit 5 `VCardBuilderParameterTest` covering the `vcard-parsing` scenarios in this change:
  - quoted `:`, quoted `;`, `TYPE="work,voice"`, `X-P=a=b`
  - `TEL;TYPE=work;FOO:1` (no carry-over), `LABEL=` (empty string), `TEL;HOME;VOICE` (null values)
  - an unterminated quote under strict hints (`ParserException`) and under relaxed hints (today's result)
  - `LANGUAGE="en"` and `X-P=a^nb` unchanged
- [x] 1.3 Run the new tests and confirm the boundary cases fail for the current reasons while the "unchanged" cases pass

## 2. Content-line scanner

- [x] 2.1 In `VCardBuilder`, replace the `PROPERTY_VALUE_PATTERN`/`PARAMETERS_PATTERN` extraction with a cursor scan that starts at the end of `PROPERTY_NAME_PATTERN`'s match. Parameter items are quoted or unquoted and separated by commas, parameters are separated by `;`, and the value starts at the first `:` outside a parameter value
- [x] 2.2 Pass each parameter's raw value (DQUOTEs kept) to a new `ParameterBuilder`. Use `""` after `=` and `null` when there is no `=`
- [x] 2.3 Unterminated quote: `ParserException` naming the property under strict parsing. Under relaxed parsing, re-scan the item treating the DQUOTE as an ordinary character
- [x] 2.4 Keep the #43 behaviour: empty parameter name gives `ParserException`; missing `:` gives `ParserException` under strict parsing and a skipped line under relaxed parsing; factory exceptions are wrapped
- [x] 2.5 Remove the now-unused `PROPERTY_VALUE_PATTERN` and `PARAMETERS_PATTERN`

## 3. Fuzz harness

- [x] 3.1 `VCardParameterParsingFuzzer`: compare the parsed value with the generated value trimmed, and document in the Javadoc that ical4j's `PropertyBuilder` trims values

## 4. Verification

- [x] 4.1 Run `./gradlew cleanTest check`: all existing tests, `VCardBuilderErrorTest` and the new tests pass
- [x] 4.2 Repeat the sample parse from 1.1 and diff it. Any difference must be a quoting or carry-over correction, and each one is listed in the PR description
- [x] 4.3 Run `fuzzPackage`, then `VCardParameterParsingFuzzer` and `VCardBuilderParseFuzzer` for about 5 minutes each with `--keep_going`. Confirm that `VCardParameterParsingFuzzer` reports no quoting mismatch, and record any other findings for follow-up
  - Result: `VCardParameterParsingFuzzer` ran about 5.6M execs in 5 minutes with no findings, so no quoting or carry-over mismatch remains. `VCardBuilderParseFuzzer` ran about 549k execs (cov 1360) with two findings, both the known `REV` `toString()` failures (#44): an NPE for an empty value and `UnsupportedTemporalTypeException` for a relaxed date-only value. Neither escapes `build()`.
- [x] 4.4 Add a CHANGELOG entry: quote-aware parameter parsing (#39), `LABEL=` gives `""`, strict rejection of unterminated quotes
