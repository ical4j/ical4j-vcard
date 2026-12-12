## ADDED Requirements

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
