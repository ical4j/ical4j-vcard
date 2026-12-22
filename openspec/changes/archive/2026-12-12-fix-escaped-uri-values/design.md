## Context

Every URI-valued vCard property calls `new URI(value)` in its own constructor or `setValue` and wraps a failure as `IllegalArgumentException(URISyntaxException)`. There are 16 such property classes. In `VCardBuilder.parseProperty`, the `RuntimeException` is caught and rethrown as `ParserException("Invalid property [..]", lineNo, e)`.

Probe on `develop`, relaxed hints, with `\:` in the value:

| Line | Today | With the backslashes removed |
|---|---|---|
| `URL:http\://x.org/a` | `ParserException` ← `IllegalArgumentException` ← `URISyntaxException` | `http://x.org/a` |
| `SOURCE`, `RELATED`, `CALURI`, `FBURL`, `AGENT` (http) | same failure | parses |
| `MEMBER:urn\:uuid\:1`, `UID:urn\:uuid\:1` | same failure | `urn:uuid:1` |
| `IMPP:xmpp\:a@b.c`, `CALADRURI:mailto\:a@b.c` | same failure | parses |
| `URL:http\://x.org/a?b=1\,2\;c` | same failure | `http://x.org/a?b=1,2;c` |
| `URL:http\\://x.org/a` | same failure | still fails (`http\://…`) |
| `TEL;VALUE=uri:tel\:+1-555` | `Telephone` with the text `tel\:+1-555` | n/a, no failure |
| `NOTE:a\:b` | `a\:b` | n/a, no failure |

## Goals / Non-Goals

**Goals:**
- Under relaxed parsing, a URI value with text-escaped `:`, `;` or `,` is read as the unescaped URI.
- No change for strict parsing, or for any value that builds today.

**Non-Goals:**
- Per-property URI leniency (16 classes).
- Double-escaped backslashes.
- `TEL`'s text fallback.
- The `PHOTO`/`LOGO`/`SOUND`/`KEY` binary-versus-URI handling (#51).

## Decisions

### Retry in `VCardBuilder`, keyed on the failure's cause
```
try    build(name, value, params)
catch (RuntimeException e)
    if relaxedParsing
       and e has a URISyntaxException in its cause chain
       and value contains \: \; or \,
        try    return build(name, unescape(value), params)
        catch (RuntimeException retry)  e.addSuppressed(retry)
    throw ParserException("Invalid property [name]: " + e.getMessage(), lineNo, e)
```
`unescape` replaces `\\([:;,])` with `$1`.

Keying on a `URISyntaxException` cause limits the retry to values that were rejected *as URIs*, and the retry happens only after a failure. So:
- a value that parses today can never change;
- a text property is never unescaped by this code (text unescaping stays where it is);
- no list of URI-valued properties is needed, so a new URI property is covered automatically.

The original exception stays the reported cause. The message describes the value as written, and the retry's failure is attached as suppressed for diagnosis.

*Alternative:* unescape in each of the 16 property classes (or a shared helper). Rejected: it means more code, and every new property has to remember it. It would also run on values that are valid as written.

*Alternative:* accept the escapes in both modes, since a backslash is never valid in a URI. Rejected (the user decided): strict mode rejects non-conforming input, and vendor quirks belong to the relaxed hints.

### Parameters are reused for the retry
The `Parameter` objects built for the first attempt are reused. Parameters don't depend on the property value, and `PropertyBuilder` is created fresh for the retry.

## Risks / Trade-offs

- [A property whose value is wrong for another reason also contains `\:`] → The retry fails too, and the original error is reported unchanged.
- [A valid URI value that contains `\:` would be changed] → None exists: a backslash is never valid in a URI, so such a value always fails first.
- [Relaxed users relying on the failure] → That would be unusual. The CHANGELOG notes it.

## Open Questions

None. The strict-mode question was decided: relaxed only.
