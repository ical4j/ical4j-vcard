# vcard-parsing Specification

## Purpose
How `VCardBuilder` reports malformed vCard content:
- `ParserException` is the only exception for bad input. It carries the line number and the property name, and keeps the original exception as its cause, which is never an NPE or ClassCastException.
- How a line with no colon, an empty parameter name, or a parameter with no value is handled.
- Which lenient input (vCard 2.1 bare parameters, relaxed-mode values, continuation lines) keeps parsing.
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

#### Scenario: Continuation line without a name
- **WHEN** a vCard 2.1 card contains the quoted-printable continuation line `=0D=0ADeutschland`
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

