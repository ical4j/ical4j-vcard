## Context

`Photo`, `Logo`, `Sound` and `Key` each store a value as either a `URI` or a `byte[]`. Each has its own copy of `setValue`/`getValue`, and the four copies disagree:

| Class | Read as a URI when | `getValue()` writes the URI when |
|---|---|---|
| `Photo` | `VALUE` equals `Value.URI`; or, under relaxed parsing only, `Value.URL` | `uri != null` |
| `Logo`, `Sound` | `VALUE` is `URL`, in any case | `VALUE` equals `Value.URI` |
| `Key` | `VALUE` is `URL`, in any case | `VALUE` is `URL` |

Any other value goes to `new Base64().decode(...)`, which silently drops characters outside the alphabet.

`Value.Factory.createParameter` compares with `equals`, so `VALUE=uri` produces `new Value("uri")`. That never equals `Value.URI`, and every `Optional.of(Value.X).equals(getParameter(VALUE))` check in the code base misses it.

Inline data is marked in two ways:
- `Encoding.Factory` already maps `b` to `Encoding.B` ignoring case. vCard 2.1's `ENCODING=BASE64` becomes `new Encoding("BASE64")`.
- vCard 2.1's bare `BASE64` parameter does not become an `ENCODING` parameter.

Task 1.1 records the current behaviour as a baseline.

## Goals / Non-Goals

**Goals:**
- vCard 4.0 `PHOTO`, `LOGO`, `SOUND` and `KEY` URIs, including `data:` URIs, are read as URIs with or without `VALUE`, and are written back unchanged.
- `VALUE=uri`, `VALUE=URI` and `VALUE=URL` (any case) behave alike on all four properties, in both parsing modes.
- Inline base64 still works for every form it works for today:
  - `ENCODING=b` and `ENCODING=B`;
  - vCard 2.1 `ENCODING=BASE64`;
  - bare `BASE64`;
  - no `ENCODING` at all.
- Values that fit neither form raise `ParserException` instead of becoming garbage.
- `VALUE` types are matched case-insensitively everywhere.

**Non-Goals:**
- `KEY;VALUE=text` support. It needs a text field in `Key`.
- Using `VERSION` to choose the default. The property is built before the builder knows how it will be used, and the content rule below gives the same answer for real cards.
- Validating that a `data:` URI's payload is well-formed.
- Changing `MEDIATYPE`/`TYPE` handling.

## Decisions

### 1. Fix `Value.Factory`, not each caller
`createParameter` compares each known constant with `equalsIgnoreCase` and returns the constant. An unknown value still becomes `new Value(value)`, as written.

This fixes every `Optional.of(Value.X).equals(...)` call site at once, including `PropertyValidatorSupport`, so validators agree with parsing.

The cost is that a parsed `VALUE=uri` is written back as `VALUE=URI`. That is equivalent under RFC 6350 §3.3, and the same normalisation already happens for `ENCODING=B` → `ENCODING=b`.

*Alternative considered:* case-insensitive checks inside the four properties only. That was rejected because it leaves `BDAY;VALUE=text` and the others broken, and duplicates the comparison.

### 2. One package-private helper for the four properties
Add `net.fortuna.ical4j.vcard.property.UriOrBinary`, a final class with static methods:
- `boolean isUri(Property p, String value)` applies the rule below;
- `URI parseUri(String value)` wraps `URISyntaxException` in `IllegalArgumentException`;
- `byte[] decodeBase64(String value)` throws `IllegalArgumentException` unless `Base64.isBase64(value)`;
- `String valueOf(URI uri, byte[] binary)` returns the URI string if `uri != null`, else the base64 of `binary`, else null.

Each property's `setValue` then becomes:

```java
if (UriOrBinary.isUri(this, value)) { this.uri = UriOrBinary.parseUri(value); }
else { this.binary = UriOrBinary.decodeBase64(value); }
```

`getValue()` becomes `return UriOrBinary.valueOf(uri, binary);`.

A helper class keeps the four classes' public hierarchy unchanged. A shared abstract superclass would be a larger API change.

### 3. The URI-or-binary rule
In order:
1. **`VALUE` is `URI` or `URL`** (matched ignoring case): URI.
2. **`ENCODING` is `b` or `BASE64`** (matched ignoring case): binary.
3. **The value contains `:`**: URI. The base64 alphabet (`A–Z a–z 0–9 + / =`, plus whitespace) has no `:`, while every absolute URI has one. So this cannot misread valid inline data, and it covers vCard 4.0's default, `data:` URIs included.
4. **Otherwise**: binary. This keeps vCard 2.1 bare `BASE64`, and 3.0 cards that omit `ENCODING`, working.

The rule is the same in both modes. Before, `Photo` accepted `VALUE=URL` only under relaxed parsing, but decoding it as base64 under strict parsing never produced a usable result.

Any other `VALUE` (for example `VALUE=binary` or `VALUE=text`) falls through to steps 2–4. A real URI still wins because it contains `:`.

### 4. Reject instead of garbage
Neither `parseUri` nor `decodeBase64` returns partial data:
- `parseUri` throws if `new URI(value)` fails;
- `decodeBase64` throws if `Base64.isBase64` fails, which rejects anything outside the alphabet or whitespace.

`VCardBuilder` already wraps the `IllegalArgumentException` in `ParserException`, with the line number and property name (spec: "Malformed input raises ParserException").

Under relaxed parsing the escaped-URI retry (#19) still applies. A `\:` value fails `new URI(...)` with a `URISyntaxException` cause, and is retried without the backslashes.

### 5. Constructors are unchanged
`Photo(URI)` and the other `(URI)` constructors still add `Value.URI`. The `(byte[], Type)` constructors still add `Encoding.B`. `getValue()` no longer depends on these parameters, so programmatically built properties render as before.

## Risks / Trade-offs

- **A previously accepted junk value now fails the whole card.** This affects strict and relaxed parsing alike. Mitigation: only values that were already silently corrupted are affected. Sample-file diffs (tasks) confirm that no bundled sample changes from success to failure.
- **Lowercase `VALUE` is normalised to upper case on output.** It is a semantically equal round trip, and it is noted in the CHANGELOG.
- **`VALUE=text` on `BDAY` and the others now takes effect.** Values that used to fail date parsing now parse as text. That is the RFC behaviour, and it is noted in the CHANGELOG.
- **Rule 3 treats any `:` as a URI.** A broken base64 value containing `:` (for example a mis-split line) is now a URI attempt that fails, or an odd URI, instead of garbage bytes. That is an acceptable outcome for corrupt input.
