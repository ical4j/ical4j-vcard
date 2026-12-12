## 1. Baseline

- [x] 1.1 Record current behaviour for the #51 cases and the bundled samples, under both hints. That means each property's value and its written line. Use the scratch probe and the sample dump.

## 2. VALUE parameter

- [x] 2.1 Make `Value.Factory.createParameter` match known types with `equalsIgnoreCase` and return the constant; unknown values stay `new Value(value)`.
- [x] 2.2 Add `ValueFactoryTest`. Cover `uri`, `Uri` and `URI` → `Value.URI`; `text` → `Value.TEXT`; and that `x-custom` keeps its value.

## 3. URI-or-binary helper

- [x] 3.1 Add the package-private `property/UriOrBinary` with `isUri`, `parseUri`, `decodeBase64` (rejecting values where `Base64.isBase64` is false) and `valueOf`, following design decision 3.
- [x] 3.2 Switch `Photo`, `Logo`, `Sound` and `Key` `setValue`/`getValue` to the helper. Remove the now-unused imports and comments about VALUE=URL. Add `Key.getUri()`, matching the other three.

## 4. Tests

- [x] 4.1 Add `BinaryPropertyValueTest`, parameterised over PHOTO, LOGO, SOUND and KEY and both hints. Cover each spec scenario:
  - 4.0 URI with no `VALUE`;
  - `data:` URI;
  - `VALUE=uri`, `VALUE=URI` and `VALUE=URL`;
  - each inline base64 form, with `getBinary()` and the round-tripped value checked;
  - invalid base64 and invalid URI rejected with `ParserException`;
  - written output re-parses to the same value.
- [x] 4.2 Add a test for `BDAY;VALUE=text:circa 1800` under both hints.
- [x] 4.3 Make sure `ValueEqualsURLTest` and the other existing tests still pass. Update only tests that asserted the old corrupted output, if any, and say why in the commit.

## 5. Verification

- [x] 5.1 Run `./gradlew cleanTest check`.
- [x] 5.2 Re-run the probe and the sample dump, and diff them against the baseline. Expect only the #51 lines, lowercase `VALUE` normalisation, and `BDAY`/`VALUE=text`-style improvements to change. Explain any other change.
- [x] 5.3 Run the round-trip and parse fuzzers for a short session and confirm that no new finding signatures appear.
- [x] 5.4 Add a CHANGELOG entry covering the #51 fix, case-insensitive `VALUE`, the `PHOTO;VALUE=URL` strict-mode change, and the new rejection of invalid values.
