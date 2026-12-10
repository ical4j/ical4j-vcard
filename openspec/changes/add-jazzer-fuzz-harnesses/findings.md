# Findings from the first local runs

Each Tier 1 harness ran for 60 s locally (Jazzer 0.30.0, `--keep_going=100`, macOS aarch64), starting from the
packaged seed corpus. Nothing here is fixed by this change. Each group below is a candidate follow-up change.
Reproduce a finding with the harness, the seed or a line shown below, and `FUZZ_MODE=reproduce`.

| Harness | Execs | Findings (deduplicated stacks) |
|---|---|---|
| `VCardBuilderParseFuzzer` | ~84k | 100, the `--keep_going` limit |
| `VCardOutputRoundTripFuzzer` | ~52k | 5 |
| `VCardParameterParsingFuzzer` | ~535k | 6 |

## 1. Unchecked exceptions escape `VCardBuilder#build()` (one root cause, most of the 100)

Tracked in ical4j/ical4j-vcard#38.

Property and parameter factories throw unchecked exceptions on bad values. `VCardBuilder.parseProperty` /
`parseParameters` do not convert these into `ParserException`, so callers that catch `ParserException` crash on
untrusted input. The first seed in the corpus already does this:
`samples/invalid/vcard-incompletenproperty.vcf` contains `ADR;WORK:;Szczecin`.

| Exception | From |
|---|---|
| `IllegalArgumentException` (wrapping `URISyntaxException`) | `Url`, `Uid`, `Member`, `Impp`, `CalAdrUri`, `Source`, `Key` `setValue` |
| `IllegalArgumentException` | `Address.parseValue` (too few components), `Pref` (not a positive integer) |
| `DateTimeParseException` | BDAY/ANNIVERSARY/REV (`--0203`, `1983-02-43`, `1983-00-03`, …) |
| `DateTimeException` | `Tz` via `ZoneOffset.of` (`-05KIND00`, `- 500`, out-of-range offsets) |
| `NumberFormatException` | `BigDecimal` (GEO), `Integer.parseInt` (PREF, PID) |
| `ArrayIndexOutOfBoundsException` | `Geo.setValue` (no `,`), `Gender.setValue` (empty value) |
| `RuntimeException` (wrapping `ParseException`) | `Fmttype$Factory` (not `type/subtype`) |
| `NullPointerException` | null parameter value (`TYPE`, `PREF`, `LANGUAGE` → `Locale`) when the parameter has no `=` |
| `NullPointerException` | `Photo` / `Key` `setValue(null)`, `URI(null)` |

The NPE for `TYPE` with no `=` is reported with Jazzer's `RegexInjection.hookInternal` as its top frame, because
`Type.<init>` calls `split` on the null value. It is a real defect, not a sanitizer artefact.

Likely fix: convert factory `RuntimeException`s into `ParserException` with the line number in `VCardBuilder`. In
relaxed mode, perhaps fall back to an `XProperty` or `XParameter`. After that, the harness will reach deeper code.

## 2. Content-line parameter parsing ignores RFC 6350 §3.3 quoting

Tracked in ical4j/ical4j-vcard#39. The `Strings.unquote` crash is already fixed on ical4j `develop` (6e82254b8), but is unreleased, so no ical4j issue was opened. The issue also notes that `parseParameters` reuses one `ParameterBuilder`, so a fragment without `=` inherits the previous parameter's value.

From `VCardParameterParsingFuzzer`, and predicted in the design:

- A quoted value holding `:` / `;` / `,` is split: `X-FOO;X-Q=",:";…` gives the single parameter `X-Q=[",]`, and
  `NOTE;X-P="a:b":hello` gives parameter `"a` and value `b":hello`.
- An empty value (`label=`) parses as `null` instead of `""`.
- Several empty parameters in a row (`;label=;label=:`) throw `ArrayIndexOutOfBoundsException` in
  `VCardBuilder.parseParameters` (`split("=")` on `=`).
- A lone `"` as a parameter value throws `StringIndexOutOfBoundsException` in **ical4j's** `Strings.unquote`, via
  `XParameter`. It is fixed on ical4j `develop`, but not in 4.2.4.
- A leading space in an EMAIL value is trimmed (`email: aaaaaaaa` gives `aaaaaaaa`). This is minor and may be
  intended normalisation by `Email`. Decide whether to accept it and document it in the harness, or fix it.

## 3. Write / re-parse drift

Tracked in ical4j/ical4j-vcard#40.

From `VCardOutputRoundTripFuzzer`:

- RFC 6868 caret encoding does not round-trip. `X-Q="^'quoted^'"` first parses to `"quoted"`, and re-parses to
  `quoted` once written.
- Illegal parameter names are accepted on the first parse, for example `[WORNICAL DIRK]` from the
  `vcard-dirk-whitespaceafterbegin.vcf` sample.
- The output does not re-parse. Under strict hints, `END:VCARD ` (trailing whitespace) fails the strict END pattern
  but matches `PROPERTY_NAME_PATTERN`. It is added as a property named `END` with value `VCARD `, and the entity,
  which is now unterminated, is still accepted at EOF. The written document has two `END:VCARD` lines, and
  `VCardBuilder` rejects it with a `ParserException` that has a null message. Seed: the Antoni Mylka sample, whose
  last line is `END:VCARD `.
- An unchecked exception on re-parse: the written `TYPE` parameter re-parses with no value (see group 1, `Type` NPE).
- `LineOverSeventyFiveOctets`: ical4j's `FoldingWriter` folds at 75 chars, not 75 octets, so a 74-char line can be
  76 UTF-8 octets. The ical4j fuzz harnesses report the same known minor finding.
