## Why

Some vCard 3.0 exporters escape the delimiters in URI values as if they were text, for example `item3.URL:https\://en.wikipedia.org/wiki/Abraham_Lincoln` (issue #19, open since 2021).

A backslash is never valid in a URI (RFC 3986), and RFC 6350 doesn't allow text escaping in URI values. So `new URI(value)` rejects the value, and since #43 the whole card fails with `ParserException`. That happens in both modes, so a single such URL makes an entire exported address book unreadable.

The intended URI is unambiguous: removing the backslash gives exactly what the exporter meant. The library's relaxed hints are the existing place for accepting this kind of vendor quirk.

## What Changes

- **Relaxed parsing retries a rejected URI value without the escapes.** When building a property fails because of a `URISyntaxException`, and its value contains `\:`, `\;` or `\,`, the property is built once more with those backslashes removed (`https\://x` → `https://x`).
  - If the retry succeeds, that property is used.
  - If it fails, the original error is reported, as today.
- **Strict parsing is unchanged:** an escaped URI value is still rejected with `ParserException`.
- **Values that already parse are never changed,** in either mode. Text values such as `NOTE:a\:b` keep their backslashes, and properties that fall back to text without failing are unaffected (`TEL;VALUE=uri:tel\:…`, `X-SOCIALPROFILE`).
- **Fuzzing:** `vcf.dict` gains `\:`.

Out of scope:
- **A double backslash (`https\\://`),** which is an escaped literal backslash and still invalid after unescaping. The issue text shows `\\:`, but GitHub renders `\\` as `\`, so the reporter's data is a single backslash.
- **`TEL` values kept as escaped text.**
- **`PHOTO`, `LOGO`, `SOUND` and `KEY` URI values being decoded as binary** (#51), a separate bug found while preparing this change. A bare vCard 4.0 `PHOTO:http://…`, a lowercase `VALUE=uri`, and `SOUND;VALUE=URI` all lose their URI.

## Capabilities

### New Capabilities
<!-- None. -->

### Modified Capabilities
- `vcard-parsing`: adds a requirement for escaped delimiters in URI values under relaxed parsing.

## Impact

- **Code:** in `VCardBuilder.parseProperty`, the property-build `catch` gains a single relaxed retry. No property classes change.
- **Behaviour:** under relaxed hints, cards with `\:`, `\;` or `\,` in URI values (`URL`, `SOURCE`, `MEMBER`, `RELATED`, `IMPP`, `CALURI`, `FBURL`, `CALADRURI`, `UID`, `AGENT`) now parse instead of failing. Strict parsing and every value that parsed before are unchanged. Every sample is checked before and after.
- **API:** none.
