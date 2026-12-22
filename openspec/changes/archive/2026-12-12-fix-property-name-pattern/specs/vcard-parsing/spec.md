## ADDED Requirements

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

## MODIFIED Requirements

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
