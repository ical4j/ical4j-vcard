# vcard-parsing Specification

## Purpose
How `VCardBuilder` recognises property lines, splits them into parameters and a value, and reports malformed vCard content.

Content lines follow RFC 6350 §3.3:
- A property name is an optional group followed by letters, digits and `-`. Lines that don't match are skipped.
- A vCard 2.1 quoted-printable soft line break (a trailing `=`) joins the next line to the value.
- A quoted parameter value keeps its `:`, `;` and `,`, and an unquoted value keeps its `=`.
- Each parameter is built on its own.
- An empty value (`name=`) is distinct from a missing one (`name`).
- An unclosed quote is rejected under strict parsing.

Malformed content:
- `ParserException` is the only exception for bad input. It carries the line number and the property name, and keeps the original exception as its cause, which is never an NPE or ClassCastException.
- How a line with no colon, an empty parameter name, or a parameter with no value is handled.
- Which lenient input (vCard 2.1 bare parameters, relaxed-mode values, continuation lines) keeps parsing.
- Under relaxed parsing, a URI value whose `:`, `;` or `,` was escaped as text is retried once without the backslashes.

Property values:
- `VALUE` types are matched ignoring case.
- `PHOTO`, `LOGO`, `SOUND` and `KEY` values are read as a URI or as base64 data, and invalid values are rejected.
## Requirements
### Requirement: Malformed input raises ParserException
`VCardBuilder#build()` SHALL complete normally or throw `IOException` or `ParserException` for any input, under both strict and relaxed parsing. An unchecked exception thrown while a property or parameter is created from the input SHALL be rethrown as a `ParserException` whose cause is the original exception. `Error`s SHALL NOT be converted.

#### Scenario: Incomplete address under strict parsing
- **WHEN** a vCard containing `ADR;TYPE=work:;Szczecin` is built with relaxed parsing disabled
- **THEN** `build()` throws `ParserException` whose cause is the `IllegalArgumentException` from `Address`

#### Scenario: Malformed values of several property types
- **WHEN** a vCard containing any of `GEO:abc`, `TZ:-05KIND00`, `BDAY:1983-02-43`, `URL:http://`, `UID:urn:` or `EMAIL;PREF=0:a@b.c` is built
- **THEN** `build()` throws `ParserException`, and no other exception escapes

### Requirement: ParserException identifies the offending line
A `ParserException` raised for a malformed property SHALL report, through `getLineNo()`, the number of the unfolded content line that holds the property, counting from the first line of the input and including blank lines. Its message SHALL name the property.

#### Scenario: Line number of a malformed property
- **WHEN** the input is `BEGIN:VCARD`, `VERSION:4.0`, `FN:x`, `URL:http://`, `END:VCARD`
- **THEN** the `ParserException` has line number 4 and its message contains `URL`

### Requirement: Parse errors do not hide programming errors
The cause of a `ParserException` raised by `VCardBuilder` SHALL NOT be a `NullPointerException` or `ClassCastException`. Parameters that need a value (`TYPE`, `LANGUAGE`, `SORT-AS`, `GEO`, `TZ`, and `PREF` under strict parsing) SHALL reject a missing value with `IllegalArgumentException`.

#### Scenario: TYPE parameter without a value
- **WHEN** a vCard containing `NOTE;TYPE:x` is built
- **THEN** `build()` throws `ParserException` whose cause is an `IllegalArgumentException`

#### Scenario: LANGUAGE parameter without a value
- **WHEN** a vCard containing `NOTE;LANGUAGE:x` is built
- **THEN** `build()` throws `ParserException` whose cause is an `IllegalArgumentException`

#### Scenario: SORT-AS, GEO or TZ parameter without a value
- **WHEN** a vCard containing `NOTE;SORT-AS:x`, `NOTE;GEO:x` or `NOTE;TZ:x` is built
- **THEN** `build()` throws `ParserException` whose cause is an `IllegalArgumentException`

#### Scenario: Bare PREF under strict parsing
- **WHEN** a vCard containing `EMAIL;PREF;INTERNET:a@b.c` is built with relaxed parsing disabled
- **THEN** `build()` throws `ParserException` whose cause is an `IllegalArgumentException`

### Requirement: A property line without a colon is not built
A content line whose property name is followed by parameters but no `:` SHALL NOT produce a property with a null value. Under strict parsing it SHALL raise `ParserException`. Under relaxed parsing the line SHALL be skipped. A line without a recognisable property name SHALL keep being skipped in both modes.

#### Scenario: Missing colon under strict parsing
- **WHEN** a vCard containing `PHOTO;ENCODING=b` is built with relaxed parsing disabled
- **THEN** `build()` throws `ParserException` whose message names `PHOTO`

#### Scenario: Missing colon under relaxed parsing
- **WHEN** a vCard containing `NOTE;X-P=a` is built with relaxed parsing enabled
- **THEN** the entity contains no NOTE property and `build()` returns normally

#### Scenario: Continuation line after a soft line break
- **WHEN** a vCard 2.1 card contains the quoted-printable continuation line `=0D=0ADeutschland` after a quoted-printable property line ending in `=`
- **THEN** the line is joined to that property and `build()` returns normally, under both hint sets

#### Scenario: Stray line without a name
- **WHEN** a vCard contains the line `=0D=0ADeutschland` after a line that is not a quoted-printable soft break
- **THEN** the line is skipped and `build()` returns normally, under both hint sets

### Requirement: A parameter with an empty name is rejected
A parameter with an empty name (for example `NOTE;=:x` or `NOTE;;X-P=a:x`) SHALL raise `ParserException` under both strict and relaxed parsing.

#### Scenario: Empty parameter name
- **WHEN** a vCard containing `NOTE;=:x` is built
- **THEN** `build()` throws `ParserException` and no `ArrayIndexOutOfBoundsException` escapes

### Requirement: Lenient input that parses today keeps parsing
The following input SHALL keep parsing as it does before this change:
- bare unknown parameters, as `XParameter`s with a null value
- bare `PREF` under relaxed parsing, as `Pref.PREF`
- values that a property factory accepts under relaxed parsing

#### Scenario: Bare vCard 2.1 parameters
- **WHEN** a vCard containing `TEL;HOME;VOICE:+1 555` is built, with either hint set
- **THEN** the TEL property has value `+1 555` and the parameters `HOME` and `VOICE`, each with a null value

#### Scenario: Bare PREF under relaxed parsing
- **WHEN** a vCard containing `EMAIL;PREF;INTERNET:a@b.c` is built with relaxed parsing enabled
- **THEN** the EMAIL property has a `PREF` parameter and the value `a@b.c`

#### Scenario: Incomplete address under relaxed parsing
- **WHEN** a vCard containing `ADR;WORK:;Szczecin` is built with relaxed parsing enabled
- **THEN** the entity has an ADR property and `build()` returns normally

### Requirement: Quoted parameter values keep their delimiters
`VCardBuilder` SHALL treat a parameter value item that starts with DQUOTE as running to the next DQUOTE. A `:`, `;` or `,` inside it SHALL NOT end the parameter, the parameter list or the value. The property value SHALL start at the first `:` that is not inside a parameter value. A quoted value SHALL reach the parameter with its DQUOTEs removed.

#### Scenario: Colon inside a quoted value
- **WHEN** a vCard containing `NOTE;X-P="a:b":hello` is built
- **THEN** the NOTE property has the single parameter `X-P` with value `a:b`, and the value `hello`

#### Scenario: Semicolon inside a quoted value
- **WHEN** a vCard containing `NOTE;LABEL="x;y":v` is built
- **THEN** the NOTE property has exactly one parameter, `LABEL`, with value `x;y`, and the value `v`

#### Scenario: Quoted list for TYPE
- **WHEN** a vCard containing `TEL;TYPE="work,voice":1` is built
- **THEN** the TEL property has a `TYPE` parameter whose value is `work,voice`

### Requirement: An unquoted value may contain an equals sign
In a parameter, only the first `=` SHALL separate the name from the value. Later `=` characters SHALL be part of the value.

#### Scenario: Equals sign in an unquoted value
- **WHEN** a vCard containing `NOTE;X-P=a=b:v` is built
- **THEN** the NOTE property has the parameter `X-P` with value `a=b`

### Requirement: Parameters are built independently
Each parameter on a line SHALL be built from its own name and value only. A parameter without `=` SHALL NOT take the value of an earlier parameter.

#### Scenario: Bare parameter after a valued one
- **WHEN** a vCard containing `TEL;TYPE=work;FOO:1` is built
- **THEN** the `FOO` parameter has a null value and the `TYPE` parameter has the value `work`

### Requirement: Empty and missing parameter values are distinct
A parameter written `name=` SHALL have the empty string as its value. A parameter written without `=` SHALL have a null value.

#### Scenario: Empty value
- **WHEN** a vCard containing `NOTE;LABEL=:x` is built
- **THEN** the `LABEL` parameter has the value `""`

#### Scenario: Bare parameter
- **WHEN** a vCard containing `TEL;HOME;VOICE:+1 555` is built
- **THEN** the `HOME` and `VOICE` parameters have null values

### Requirement: Unterminated quoted values
A parameter value item that starts with DQUOTE and has no closing DQUOTE SHALL raise `ParserException` under strict parsing. Under relaxed parsing, that DQUOTE SHALL be read as an ordinary character, and the item SHALL end at the next `,`, `;` or `:`.

#### Scenario: Unterminated quote under strict parsing
- **WHEN** a vCard containing `NOTE;X-P="abc:def` is built with relaxed parsing disabled
- **THEN** `build()` throws `ParserException` whose message names `NOTE`

#### Scenario: Unterminated quote under relaxed parsing
- **WHEN** a vCard containing `NOTE;X-P="abc:def` is built with relaxed parsing enabled
- **THEN** the NOTE property has the value `def` and an `X-P` parameter, and `build()` returns normally

### Requirement: Correctly parsed parameter values are unchanged
For a line whose parameters already parsed correctly, the parsed parameters SHALL be the same as before this requirement: unquoted values, quoted values with no delimiters inside, and RFC 6868 caret-encoded values.

#### Scenario: Quoted language tag
- **WHEN** a vCard containing `NOTE;LANGUAGE="en":x` is built
- **THEN** the `LANGUAGE` parameter has the value `en`

#### Scenario: Caret-encoded newline
- **WHEN** a vCard containing `NOTE;X-P=a^nb:x` is built
- **THEN** the `X-P` parameter's value contains a newline between `a` and `b`

### Requirement: Property names follow RFC 6350 §3.3
`VCardBuilder` SHALL recognise a content line as a property when it starts with an optional group of `1*(ALPHA / DIGIT / "-")` followed by `.`, then a name of `1*(ALPHA / DIGIT / "-")`, then `;` or `:`. A recognised line SHALL NOT be skipped. It SHALL be built by the factory for its name, or as an `XProperty` where there is none.

#### Scenario: Hyphenated IANA name
- **WHEN** a vCard containing `SORT-STRING:abc` is built, with either hint set
- **THEN** the entity has a `SORT-STRING` property with value `abc`

#### Scenario: Hyphenated name with a group
- **WHEN** a vCard containing `item1.SORT-STRING:x` is built
- **THEN** the entity has a `SORT-STRING` property in group `ITEM1`

#### Scenario: Name without a factory
- **WHEN** a vCard containing `CONTACT-URI:mailto:a@b.c` is built, with either hint set
- **THEN** the entity has a `CONTACT-URI` property with value `mailto:a@b.c`

#### Scenario: Extension names with digits
- **WHEN** a vCard containing `X-ABC1:x`, `X-FOO-2:y` and `VND-1234-FOO:z` is built
- **THEN** the entity has the properties `X-ABC1`, `X-FOO-2` and `VND-1234-FOO`, with values `x`, `y` and `z`

#### Scenario: Name outside the grammar
- **WHEN** a vCard containing `X-messaging/gadu-All:452342` is built, with either hint set
- **THEN** the line is skipped and `build()` returns normally

### Requirement: Quoted-printable soft line breaks are joined
For a property line whose parameters, before the first `:`, include `ENCODING=QUOTED-PRINTABLE` or a bare `QUOTED-PRINTABLE` parameter (case-insensitive), a line ending in `=` SHALL be joined with the next line. The trailing `=` SHALL be removed. This SHALL repeat while the joined line ends in `=`. The value SHALL stay quoted-printable encoded. A `ParserException` for the joined property SHALL report the line number of its first line.

#### Scenario: Soft line break in a LABEL
- **WHEN** a vCard 2.1 card contains `LABEL;WORK;ENCODING=QUOTED-PRINTABLE:3.10=0D=0AKaiserslautern 67663=` followed by the line `=0D=0ADeutschland`
- **THEN** the LABEL property's value is `3.10=0D=0AKaiserslautern 67663=0D=0ADeutschland`, under both hint sets

#### Scenario: Bare QUOTED-PRINTABLE parameter
- **WHEN** a vCard 2.1 card contains `NOTE;QUOTED-PRINTABLE:a=` followed by the line `b`
- **THEN** the NOTE property's value is `ab`

#### Scenario: Line ending in '=' without quoted-printable
- **WHEN** a vCard contains `NOTE:a=` followed by `FN:y`
- **THEN** the NOTE property's value is `a=` and the FN line is parsed as its own property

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

### Requirement: VALUE parameter types are case-insensitive
`VALUE` types are matched ignoring case. A `VALUE` parameter whose value matches a known type (for example `uri`, `Uri` or `URI`) SHALL be the same `Value` constant as the upper-case form, so every property that checks `VALUE` treats the forms alike. An unknown `VALUE` type SHALL keep its value as written.

#### Scenario: Lowercase VALUE=uri
- **WHEN** a parameter `VALUE=uri` is built by the `VALUE` parameter factory
- **THEN** the result is `Value.URI`

#### Scenario: Lowercase VALUE=text on BDAY
- **WHEN** a vCard containing `BDAY;VALUE=text:circa 1800` is built, with either hint set
- **THEN** the BDAY property's value is `circa 1800`

#### Scenario: Unknown VALUE type
- **WHEN** a parameter `VALUE=x-custom` is built
- **THEN** its value is `x-custom`

### Requirement: PHOTO, LOGO, SOUND and KEY values are a URI or inline binary data
In both parsing modes, `PHOTO`, `LOGO`, `SOUND` and `KEY` SHALL read their value as follows, taking the first rule that applies:
1. If `VALUE` is `URI` or `URL` (in any case), the value is a URI.
2. If `ENCODING` is `b` or `BASE64` (in any case), the value is base64 data.
3. If the value contains `:`, it is a URI.
4. Otherwise, the value is base64 data.

A value read as a URI that is not a valid URI SHALL raise `ParserException`. So SHALL a value read as base64 data that contains characters other than the base64 alphabet and whitespace. In both cases the value SHALL NOT be decoded into partial data.

`getValue()` SHALL return the URI when one is set, otherwise the base64 encoding of the data, regardless of the `VALUE` parameter.

#### Scenario: vCard 4.0 URI with no VALUE parameter
- **WHEN** a vCard 4.0 containing `PHOTO:http://x.org/p.jpg` is built
- **THEN** the PHOTO property's URI and value are `http://x.org/p.jpg`, and the card is written back with `PHOTO:http://x.org/p.jpg`

#### Scenario: data URI
- **WHEN** a vCard 4.0 containing `PHOTO:data:image/png;base64,iVBORw0KGgo=` is built
- **THEN** the PHOTO property's value is `data:image/png;base64,iVBORw0KGgo=`

#### Scenario: Lowercase VALUE=uri on each property
- **WHEN** a vCard containing `PHOTO`, `LOGO`, `SOUND` and `KEY` lines, each with `VALUE=uri` and value `http://x.org/a`, is built under strict parsing
- **THEN** each property's URI is `http://x.org/a`

#### Scenario: VALUE=URL under strict parsing
- **WHEN** a vCard 3.0 containing `PHOTO;VALUE=URL:http://x.org/p.jpg` is built with relaxed parsing disabled
- **THEN** the PHOTO property's URI is `http://x.org/p.jpg`

#### Scenario: VALUE=URL on LOGO and SOUND is written back
- **WHEN** a vCard 3.0 containing `LOGO;VALUE=URL:http://x.org/l.png` and `SOUND;VALUE=URL:http://x.org/s` is built and written
- **THEN** the output contains `LOGO;VALUE=URL:http://x.org/l.png` and `SOUND;VALUE=URL:http://x.org/s`

#### Scenario: Inline base64 data is still decoded
- **WHEN** a vCard contains `PHOTO` with value `AAECAw==` and any one of these: `ENCODING=b`, `ENCODING=B`, vCard 2.1 `ENCODING=BASE64`, a bare `BASE64` parameter, or no `ENCODING` parameter
- **THEN** the PHOTO property's binary is the bytes `00 01 02 03`, and its value is `AAECAw==`

#### Scenario: Invalid base64 is rejected
- **WHEN** a vCard containing `PHOTO;ENCODING=b:not base64!` is built, with either hint set
- **THEN** `build()` throws `ParserException` whose message names `PHOTO`

#### Scenario: Invalid URI is rejected
- **WHEN** a vCard 4.0 containing `LOGO:http://x.org/a b` is built, with either hint set
- **THEN** `build()` throws `ParserException` whose message names `LOGO`

