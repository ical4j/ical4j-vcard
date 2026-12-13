## Why

`PHOTO`, `LOGO`, `SOUND` and `KEY` decode most URI values as base64 (#51). Commons-codec's `Base64` skips characters outside its alphabet, so `http://x.org/p.jpg` silently becomes `http//xorg/pjpg=`. `VCardOutputter` writes the garbage back, and no error is raised under either hint.

This hits:
- every vCard 4.0 card, where these properties are URIs by default and inline data is a `data:` URI (RFC 6350 §6.2.4, §6.6.1, §6.7.3, §6.8.1);
- a lowercase `VALUE=uri`, which RFC 6350 uses in its own examples, including the project's "valid" sample `Simon_Perreault_03.vcf`.

`LOGO;VALUE=URL` and `SOUND;VALUE=URL` have a separate problem. They parse, but `getValue()` returns null, so the URI is dropped on output.

The underlying `VALUE` problem is wider than these four properties. `Value.Factory` matches parameter values case-sensitively, but RFC 6350 §3.3 says they are case-insensitive. So a lowercase `VALUE=text` is also ignored, and `BDAY;VALUE=text:circa 1800` fails to parse as a date.

## What Changes

**`Value.Factory`**
- Match known `VALUE` types ignoring case, and return the shared constant (`Value.URI`, `Value.TEXT`, …).
- Unknown values are kept as written.
- A parsed `VALUE=uri` is now written back as `VALUE=URI`.

**`PHOTO`, `LOGO`, `SOUND` and `KEY`** choose how to read a value with one shared rule, in both parsing modes:
1. `VALUE=URI` or `VALUE=URL`, in any case: the value is a URI.
2. Otherwise `ENCODING=b` or `ENCODING=BASE64`, in any case: the value is base64.
3. Otherwise a value containing `:` is a URI. Base64 never contains `:`, so this covers vCard 4.0 URIs, including `data:` URIs.
4. Otherwise the value is base64. This keeps vCard 2.1/3.0 inline data written without an `ENCODING` parameter working.

**Invalid values**
- A value read as a URI that is not a valid URI raises `IllegalArgumentException`, which surfaces as `ParserException`.
- A value read as base64 that contains characters outside the base64 alphabet raises the same, instead of being decoded to garbage.

**Output**
- `getValue()` returns the URI whenever one was parsed or given, whatever the `VALUE` parameter says, and the base64 text otherwise. This fixes the `LOGO`/`SOUND` `VALUE=URL` output.

**Behaviour changes**
- **BREAKING (behaviour):** `PHOTO;VALUE=URL` is now a URI under strict parsing too. Before, only relaxed parsing read it as a URI; strict parsing decoded it to garbage.
- **BREAKING (behaviour):** a `PHOTO`, `LOGO`, `SOUND` or `KEY` value that is neither a valid URI nor valid base64 now raises `ParserException`. Before, it was accepted as garbage bytes.

## Capabilities

### New Capabilities
<!-- none -->

### Modified Capabilities
- `vcard-parsing`: adds requirements that the `VALUE` parameter is matched case-insensitively, and that `PHOTO`, `LOGO`, `SOUND` and `KEY` values are read as a URI or as base64 data by the rule above, with invalid values rejected.

## Impact

**Code**
- `parameter/Value.java` (`Factory`).
- `property/Photo.java`, `Logo.java`, `Sound.java` and `Key.java` (`setValue`, `getValue`).
- A new package-private helper shared by those four properties.

**Public API**
- `Key` gains `getUri()`, matching `Photo`, `Logo` and `Sound`. No other signature changes.
- `getUri()` and `getBinary()` return the right field in more cases.

**Behaviour**
- A `VALUE` written in lowercase is now honoured by every property that checks it: `BDAY`, `ANNIVERSARY`, `DEATHDATE`, `TZ`, `RELATED`, `UID`, `AGENT`, `SOCIAL-PROFILE` and `TEL`.
- On output, a lowercase `VALUE` comes back in upper case.

**Tests and fuzzing**
- A new test class covers the four properties.
- `ValueEqualsURLTest` keeps passing.
- The round-trip fuzzer should stop producing base64 garbage for these properties.

**Out of scope**
- `KEY;VALUE=text` (vCard 4.0 text keys) has no text field in `Key`, and is still decoded as base64 when it fits the alphabet.
