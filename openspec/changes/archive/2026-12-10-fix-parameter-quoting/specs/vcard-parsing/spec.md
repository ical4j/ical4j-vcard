## ADDED Requirements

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
