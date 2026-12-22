## Context

After #43, `VCardBuilder.parseProperty` does three things:
1. It matches the name with `PROPERTY_NAME_PATTERN`. If that fails, the line is skipped; this is how vCard 2.1 quoted-printable continuation lines are skipped.
2. It takes the value with `(?<=[:]).*$`, which starts at the first `:` in the whole line.
3. It takes the parameters with `(?<=[;])[^:]*(?=[:])`, then `split(";")` and `split("=")`, using a single shared `ParameterBuilder`.

Downstream, in ical4j 4.2.4:
- `ParameterBuilder.build()` runs `ParameterCodec.decode`. That decodes the RFC 6868 carets (`^'`, `^n`, `^^`) and then removes one pair of surrounding DQUOTEs if the whole value is quoted.
- `PropertyBuilder.value()` trims the value.

Current behaviour (probe on `develop`):

| Line | Today | Correct |
|---|---|---|
| `NOTE;X-P="a:b":hello` | `X-P=["a]`, value `b":hello` | `X-P=[a:b]`, `hello` |
| `NOTE;LABEL="x;y":v` | `LABEL=["x]`, `Y"=["x]` | `LABEL=[x;y]` |
| `NOTE;X-P=a=b:v` | `X-P=[a]` | `X-P=[a=b]` |
| `NOTE;LABEL=:x` | `LABEL=[null]` | `LABEL=[]` |
| `TEL;TYPE=work;FOO:1` | `FOO=[work]` | `FOO=[null]` |
| `TEL;TYPE="work,voice":1` | `TYPE=[work,voice]` ✓ | unchanged |
| `NOTE;LANGUAGE="en":x` | `LANGUAGE=[en]` ✓ | unchanged |
| `NOTE;X-P=a^nb:x` | `X-P=[a\nb]` ✓ | unchanged |
| `NOTE;X-P="abc:def` (unterminated) | `X-P=["abc]`, `def` | strict: reject; relaxed: unchanged |

## Goals / Non-Goals

**Goals:**
- Parameter and value boundaries follow RFC 6350 §3.3, with DQUOTE-quoted items in parameter values.
- Each parameter is built on its own, so nothing carries over between parameters.
- Input that already parses correctly produces the same model, under both hint sets.

**Non-Goals:**
- Fixing `ParameterCodec`'s caret-then-unquote order (#40, an ical4j defect).
- Parameter-name validation (#40).
- Reinterpreting bare vCard 2.1 parameters as `TYPE` values.
- Splitting multi-item parameter values into lists.
- Property-name grammar. `PROPERTY_NAME_PATTERN` is kept as it is, including its existing rejection of hyphenated IANA names such as `SORT-STRING` (#46).

## Decisions

### Scan with a cursor after the name, instead of using regexes
`PROPERTY_NAME_PATTERN` still decides whether a line holds a property, and where the name ends, so lines that are skipped today stay skipped. From `matcher.end()` a cursor reads:

```
while next == ';'
    name  := chars up to '=' | ';' | ':' | EOL
    if next == '='
        start := position after '='
        loop
            if next == '"'   → find closing '"'
                               none: strict → ParserException("Unterminated quoted value …")
                                     relaxed → treat this '"' as an ordinary char (unquoted scan)
            else             → scan up to ',' | ';' | ':' | EOL
            if next == ','   → consume and continue with the next item
            else break
        raw   := line[start, pos)         (DQUOTEs kept; "" when empty)
    else raw := null                      (bare parameter, as today)
if next == ':'  → value := line[pos+1 ..]
else            → missing ':' (strict: ParserException, relaxed: skip; unchanged from #43)
```

A DQUOTE counts as a quote only at the start of an item, meaning right after `=` or `,`. Elsewhere (`a"b`) it is a literal character, as it is today. That keeps the scanner simple and lenient, and stays inside what RFC 6350 allows.

*Alternative:* one larger regex with quoted alternatives. Rejected: it is hard to read, behaves badly on unterminated quotes, and still can't do the per-mode fallback.

### Pass raw values to `ParameterBuilder`
The scanner finds boundaries but doesn't decode. `ParameterBuilder.value(raw)` gets the text exactly as written, and `ParameterCodec` strips the quotes and decodes the carets, just as it does today for values that already come out right (`TYPE="work,voice"`, `LANGUAGE="en"`, `^n`). Unquoting in the scanner as well would strip twice: a caret-decoded value that legitimately starts and ends with `"` would lose its quotes. Keeping one decoder avoids making #40 worse.

### A new `ParameterBuilder` for every parameter
This removes the carried-over values. The cost is one small object per parameter.

### Empty value is `""`, bare parameter is `null`
After `=`, the raw value is the empty string, which RFC 6350 allows (`*SAFE-CHAR`). A parameter without `=` still gets no value, so `ParameterCodec` keeps passing `null` to the factory. That is what keeps bare `TEL;HOME;VOICE` (`XParameter`) and relaxed bare `PREF` working (see the `vcard-parsing` spec).

### Harness compares the trimmed value
`PropertyBuilder.value()` trims, so `EMAIL: a` gives `a`. That is ical4j's documented builder behaviour, not a boundary defect, so `VCardParameterParsingFuzzer` compares `value.trim()`. The `fuzz-testing` delta updates its requirement to match.

## Risks / Trade-offs

- [Strict parsing now rejects an unterminated quote that used to produce corrupted output] → Strict mode is meant to reject invalid input. Relaxed mode keeps today's output. The CHANGELOG records it.
- [`LABEL=` changes from `null` to `""`] → This is RFC-correct. The factories accept `""`, or reject it with an exception that #43 already wraps.
- [A sample relies on the broken splitting] → The sample check from #43 (every `.vcf`, both hint sets, before and after) is repeated, and any difference is reviewed.
- [Lines with many parameters get slower] → The scan is linear. The regex version also took linear time, with backtracking.

## Open Questions

- Should relaxed parsing eventually read bare vCard 2.1 parameters (`TEL;HOME;VOICE`) as `TYPE` values? It would be a model change, so it's left for a separate change.
