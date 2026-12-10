## Why

`VCardBuilder` finds a line's value at the first `:` in the line, and splits parameters with `split(";")` and then `split("=")`. Neither step knows about quoting. RFC 6350 §3.3 lets a quoted parameter value (`DQUOTE *QSAFE-CHAR DQUOTE`) contain `:`, `;` and `,`, and an unquoted one contain `=`. Real cards use these: `LABEL="123 Main St.;Suite 4"`, `TYPE="work,voice"`, URLs in `X-` parameters. Today they are silently corrupted (issue #39). For example, `NOTE;X-P="a:b":hello` gives the parameter `"a` and the value `b":hello`.

A second defect compounds this. One `ParameterBuilder` is reused for every parameter on a line and never reset, so a parameter without `=` inherits the previous parameter's value. For example, `TEL;TYPE=work;FOO:1` gives `FOO=work`.

## What Changes

- **Quote-aware content-line parsing.** After the property name (matched as today), `VCardBuilder` scans the rest of the line:
  - Parameters are separated by `;`, and each is `name[=value]`.
  - A value is a comma-separated list of items, where each item is either DQUOTE-quoted or unquoted.
  - A `;`, `:` or `,` inside quotes doesn't end the value, and a `=` inside the value doesn't split it.
  - The property value starts at the first `:` outside any parameter value.
- **Raw values go to ical4j.** Each parameter value is passed to `ParameterBuilder` exactly as written, DQUOTEs included. ical4j's `ParameterCodec` already strips the quotes and decodes RFC 6868 carets, so what arrives in a parameter doesn't change for input that already parsed correctly, for example `TYPE="work,voice"` or `LANGUAGE="en"`.
- **A new `ParameterBuilder` per parameter,** so nothing carries over between parameters.
- **Empty values:** an empty parameter value (`LABEL=`) is `""`, not `null`. A parameter without `=` (vCard 2.1 bare `HOME`) still has a `null` value, as today.
- **Unterminated quotes:** a DQUOTE with no closing DQUOTE raises `ParserException` under strict parsing. Under relaxed parsing it is treated as an ordinary character, which matches today's result.
- **Fuzz harness:** `VCardParameterParsingFuzzer` compares the property value after trimming. ical4j's `PropertyBuilder.value()` trims values, and that behaviour belongs to ical4j, not to this parser.

Out of scope:
- **Caret round trip** (#40): `ParameterCodec` decodes carets before stripping the quotes. That bug is in ical4j.
- **Parameter-name validation** (#40).
- **Bare vCard 2.1 parameters as `TYPE` values:** making `TEL;HOME` mean `TYPE=HOME` would change the model.
- **Multi-item quoted lists:** a list like `X-P="a,b",c` is passed through as raw text.
- **Hyphenated property names:** `PROPERTY_NAME_PATTERN` rejects names like `SORT-STRING` and `CONTACT-URI`, so those lines are silently dropped. That was found while preparing this change and is tracked in #46.

## Capabilities

### New Capabilities
<!-- None. -->

### Modified Capabilities
- `vcard-parsing`: adds requirements for quote-aware parameter and value boundaries, per-parameter isolation, empty values and unterminated quotes.
- `fuzz-testing`: `VCardParameterParsingFuzzer` compares the property value after trimming.

## Impact

- **Code:** `VCardBuilder.parseProperty`/`parseParameters` are replaced by a small content-line scanner. `PROPERTY_VALUE_PATTERN` and `PARAMETERS_PATTERN` are removed, and `PROPERTY_NAME_PATTERN` is kept. `VCardParameterParsingFuzzer` changes its value comparison.
- **Behaviour:**
  - Lines with quoted `:`, `;` or `,`, or with `=` inside a value, now parse correctly instead of being corrupted.
  - `LABEL=` gives `""` instead of `null`.
  - A parameter without `=` no longer inherits the previous parameter's value.
  - Strict parsing rejects unterminated quotes.
  - Every sample is checked before and after, under both hint sets.
- **API:** no signature changes.
