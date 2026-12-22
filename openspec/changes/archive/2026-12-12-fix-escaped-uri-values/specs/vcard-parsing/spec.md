## ADDED Requirements

### Requirement: Text-escaped delimiters in URI values under relaxed parsing
Under relaxed parsing, `VCardBuilder` SHALL retry a property once when both of these hold:
- building it fails with a `URISyntaxException` in the cause chain;
- its value contains `\:`, `\;` or `\,`.

The retry SHALL use the value with the backslash removed before each of those characters. If the retry succeeds, that property SHALL be used. Otherwise `build()` SHALL throw the `ParserException` it would have thrown without the retry.

Under strict parsing such a value SHALL raise `ParserException` as before. A value that builds without the retry SHALL NOT be changed, in either mode.

#### Scenario: Escaped colon in a URL under relaxed parsing
- **WHEN** a vCard containing `item3.URL:https\://en.wikipedia.org/wiki/Abraham_Lincoln` is built with relaxed parsing enabled
- **THEN** the URL property's value is `https://en.wikipedia.org/wiki/Abraham_Lincoln`, in group `ITEM3`

#### Scenario: Escaped colon under strict parsing
- **WHEN** the same vCard is built with relaxed parsing disabled
- **THEN** `build()` throws `ParserException` whose message names `URL`

#### Scenario: Escaped comma and semicolon in a URI
- **WHEN** a vCard containing `URL:http\://x.org/a?b=1\,2\;c` is built with relaxed parsing enabled
- **THEN** the URL property's value is `http://x.org/a?b=1,2;c`

#### Scenario: Other URI properties
- **WHEN** a vCard containing `MEMBER:urn\:uuid\:1` and `IMPP:xmpp\:a@b.c` is built with relaxed parsing enabled
- **THEN** the MEMBER value is `urn:uuid:1` and the IMPP value is `xmpp:a@b.c`

#### Scenario: Text values are not unescaped
- **WHEN** a vCard containing `NOTE:a\:b` is built, with either hint set
- **THEN** the NOTE value is the same as before this requirement

#### Scenario: Retry that still fails
- **WHEN** a vCard containing `URL:http\\://x.org/a` is built with relaxed parsing enabled
- **THEN** `build()` throws `ParserException` whose message names `URL` and whose cause is the original exception
