## Why

`VCardBuilder#build()` declares `IOException` and `ParserException`. But when a property or parameter value is malformed, an unchecked exception escapes instead: `IllegalArgumentException`, `DateTimeException`, `NumberFormatException`, `ArrayIndexOutOfBoundsException` or `NullPointerException`. Callers that catch `ParserException` to reject bad input therefore crash on untrusted vCards. Issue #38 has the reproducers. `VCardBuilderParseFuzzer` stops on these within seconds, so it can't reach deeper code until they are fixed.

## What Changes

- **Wrap value errors.** A `RuntimeException` thrown while building a property or its parameters is rethrown as `ParserException`. It carries the line number and the property name, and keeps the original exception as its cause. This is how `URISyntaxException` is already handled.
- **Fix the NPE sources at the root.** Wrapping alone would still produce `ParserException`s caused by `NullPointerException`, which hide programming errors (and the fuzz harness reports them as `WrappedRuntimeDefect`). So:
  - `Type(String)`, `Language(String)`, `SortAs(String)`, `Geo(String)` and `Tz(String)` reject a null value with `IllegalArgumentException`, and so does `Pref(String)` outside the existing relaxed bare-`PREF` path.
  - **Missing colon:** a content line with a property name and parameters but no `:` (for example `PHOTO;ENCODING=b`) no longer builds a property with a null value. It raises `ParserException` under strict parsing and is skipped under relaxed parsing.
  - **Empty parameter name:** a parameter with an empty name (`NOTE;=:x`) raises `ParserException`, not `ArrayIndexOutOfBoundsException`.
- **No other behaviour changes.** Everything that parses today still parses:
  - bare unknown parameters (`TEL;HOME;VOICE:`) stay `XParameter`s with a null value
  - bare `PREF` keeps working under relaxed parsing
  - lines without `;` or `:` (vCard 2.1 quoted-printable continuation lines) are still skipped
  - values the relaxed factories accept (for example an incomplete `ADR`) are still accepted
- **BREAKING (minor):** code that caught the unchecked exceptions from `build()` (for example `IllegalArgumentException`) must catch `ParserException` instead. Those exceptions were never part of the declared contract.

Out of scope: RFC 6350 §3.3 parameter quoting and the `ParameterBuilder` state carried between parameters (#39); round-trip stability (#40); a relaxed-mode fallback that keeps malformed properties as `XProperty` instead of rejecting them; and tightening individual value parsers such as `Geo` and `Gender`. Their unchecked exceptions are wrapped by this change, but their messages are not improved.

## Capabilities

### New Capabilities
- `vcard-parsing`: how `VCardBuilder` reports malformed input. This covers the checked-exception contract, line numbers, which exceptions may be causes, and the handling of missing colons, empty parameter names and bare parameters.

### Modified Capabilities
<!-- None. fuzz-testing's requirements are unchanged; this change makes VCardBuilderParseFuzzer's existing contract hold. -->

## Impact

- **Code:** `VCardBuilder` (`build`, `parseProperty`, `parseParameters`), and the `parameter/Type`, `Language` and `Pref` constructors.
- **API:** `build()`'s declared exceptions are unchanged. Behaviour changes only for inputs that used to throw unchecked exceptions, plus the strict-mode missing-colon case, which used to produce a property with a null value.
- **Tests:** new JUnit 5 tests that cover the #38 reproducers and pin the lenient cases that must keep parsing.
- **Fuzzing:** `VCardBuilderParseFuzzer` should run without the #38 findings. Anything left is recorded for follow-up.
