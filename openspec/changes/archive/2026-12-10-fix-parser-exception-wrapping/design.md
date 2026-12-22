## Context

`VCardBuilder.build(boolean)` reads unfolded lines and, for each line that isn't BEGIN or END, calls `parseProperty(line)`. That method:

```
PROPERTY_NAME_PATTERN  ^(group.)?NAME(?=[;:])        no match → return null (line skipped)
PROPERTY_VALUE_PATTERN (?<=[:]).*$                    no match → value and parameters never set
parseParameters        split(";") → split("=") → one shared ParameterBuilder
PropertyBuilder.build() → <Property>.Factory → setValue / parseValue   ← throws unchecked
```

Today only `URISyntaxException` (checked) is wrapped as `ParserException("Error parsing line", totalLineNo, e)`. Everything else escapes `build()`.

A probe of the current behaviour, which shapes the design:

| Line | Strict | Relaxed |
|---|---|---|
| `TEL;HOME;VOICE:+1 555` | parses (`XParameter`s, null values) | parses |
| `EMAIL;PREF;INTERNET:a@b.c` | NPE (`Pref(null)`) | parses (`Pref.PREF`) |
| `NOTE;TYPE:x` / `NOTE;LANGUAGE:x` | NPE | NPE |
| `ADR;WORK:;Szczecin` | `IllegalArgumentException` | parses |
| `URL:http://` | `IllegalArgumentException` | `IllegalArgumentException` |
| `NOTE;=:x` | `ArrayIndexOutOfBoundsException` | same |
| `PHOTO;ENCODING=b` (no `:`) | NPE (`setValue(null)`) | same |
| `NOTE;X-P=a` (no `:`) | `Note` with a null value | same |
| `NOTE` / `=0D=0ADeutschland` | skipped (no name match) | skipped |

## Goals / Non-Goals

**Goals:**
- `build()` throws only `IOException` or `ParserException` for any input.
- A `ParserException` points at the offending line and keeps the original exception as its cause.
- A `ParserException`'s cause is never a `NullPointerException` or `ClassCastException`. Those mean a programming error, not bad input.
- Everything that parses today still parses, in both modes.

**Non-Goals:**
- RFC 6350 §3.3 parameter quoting, `ParameterBuilder` reuse, and vCard 2.1 bare `TYPE` values such as `TEL;HOME` meaning `TYPE=HOME` (all #39).
- Round-trip stability (#40).
- A relaxed-mode fallback that keeps a malformed property as an `XProperty`.
- Better messages or validation in individual value parsers (`Geo`, `Gender`, `Tz`, date properties). Their exceptions are wrapped, not rewritten.

## Decisions

### Wrap at the property boundary in `parseProperty`
`parseProperty` catches any `RuntimeException` thrown while the property and its parameters are built, and throws:

```java
new ParserException("Invalid property [" + name + "]: " + e.getMessage(), lineNo, e)
```

`name` is the matched property name. The catch sits in `parseProperty` rather than around its call in `build(boolean)`, because that is where the name is known. `parseParameters` wraps the same way, adding the parameter name. `build(boolean)` keeps wrapping `URISyntaxException`. Every factory, both builders and the value parsers are covered, including the URI-based properties that wrap `URISyntaxException` in `IllegalArgumentException` themselves.

*Alternative:* catch inside every `Property.Factory`/`setValue`. Rejected: it touches dozens of classes and still misses `PropertyBuilder` and `ParameterBuilder`. One boundary catch is the established pattern (`CalendarParserImpl` does the same in ical4j).

*Not caught:* `Error`s such as `StackOverflowError` and `OutOfMemoryError`. Those aren't input errors and shouldn't be converted.

### Remove the null sources, so causes are meaningful
Catching everything would make `build()` contract-clean, but a `ParserException` caused by a `NullPointerException` hides a real defect. The fuzz harness deliberately reports these (`WrappedRuntimeDefect`). So the nulls are fixed where they start:

1. **Parameter constructors reject null with `IllegalArgumentException`.** This affects `Type(String)`, `Language(String)`, `SortAs(String)`, `Geo(String)`, `Tz(String)` and `Pref(String)`. A probe of every known parameter name without a value found no other NPEs (`PID` and `FMTTYPE` already throw `NumberFormatException` or `RuntimeException`, and the rest accept a bare name). `Language.Factory` called `new Locale(value)` directly, so it now goes through `Language(String)`. `Pref.Factory` keeps its relaxed bare-`PREF` path, which returns `Pref.PREF` before reaching the constructor. Unknown parameters stay `XParameter(name, null)`, as today: that is how bare vCard 2.1 parameters survive, and #39 will revisit it.
2. **Missing colon.** If `PROPERTY_NAME_PATTERN` matches but `PROPERTY_VALUE_PATTERN` doesn't, the line has a name and parameters but no value. Under strict parsing, throw `ParserException("Missing ':' in property [NAME]", line)`. Under relaxed parsing, return `null` so the line is skipped. That is how a line without a recognisable name is already treated, which keeps lenient handling of vCard 2.1 continuation lines such as `Street;City`.
3. **Empty parameter name.** In `parseParameters`, a parameter whose name is empty (`;=x`, `;;`) throws `ParserException` in both modes. An empty name can't be represented or written back, so skipping it would lose data silently. This check is the only new logic in `parseParameters`, which otherwise stays as it is for #39.

`parseParameters` and `parseProperty` declare `throws ParserException` and take the line number. The `URISyntaxException` path is kept.

### Line numbers
Use `totalLineNo`, the count of unfolded lines including blank ones, which is what the existing `URISyntaxException` path uses. Numbering in folded physical lines would need `UnfoldingReader`'s line count and is out of scope.

## Risks / Trade-offs

- [A strict-mode caller relying on a property with a null value from a colon-less line (`NOTE;X-P=a`)] → That property was unusable (null value, parameters dropped). Strict mode is meant to reject invalid input, and relaxed mode keeps skipping such lines. This is called out in the proposal.
- [Catching `RuntimeException` hides future programming errors in factories] → The cause is kept. The fuzz harness still reports NPE and ClassCastException causes, so a new null bug surfaces as `WrappedRuntimeDefect`, not silently.
- [Behaviour changes for callers who caught `IllegalArgumentException`] → These exceptions were undeclared. This is documented as a minor breaking change, and the release notes should mention it.
- [Some samples may contain a line with a name and no colon] → The task list runs the full test suite and all samples under both hint sets before the change is complete.

## Open Questions

- Should relaxed parsing eventually keep a malformed property as an `XProperty` with its raw value, rather than rejecting the whole vCard? This change rejects in both modes, which is no worse than today's crash. The question is left for a follow-up after #39.
