## MODIFIED Requirements

### Requirement: Content-line parameters follow RFC 6350 §3.3
`VCardParameterParsingFuzzer` SHALL generate one entity containing a single grammar-conformant property line. The line has:
- a pooled property name, with an optional group prefix
- zero to four parameters, each valued either as a SAFE-CHAR token or as a DQUOTE-wrapped QSAFE-CHAR string that can contain `:`, `;`, `,` and `=`
- a value without CR or LF

Under strict hints, the parsed property SHALL have the generated name and group, the generated parameters in order with DQUOTEs removed, and the generated value with leading and trailing whitespace removed. ical4j's `PropertyBuilder` trims property values, and the harness does not report that as a mismatch.

#### Scenario: Quoted parameter value containing a colon
- **WHEN** the generated line is `NOTE;X-P="a:b":hello`
- **THEN** the parsed property has parameter `X-P` with value `a:b` and value `hello`, or else the harness reports a mismatch

#### Scenario: Quoted parameter value containing a semicolon and equals sign
- **WHEN** the generated line is `NOTE;LABEL="x;y=z":v`
- **THEN** the parsed property has exactly one parameter, `LABEL`, with value `x;y=z`, or else the harness reports a mismatch

#### Scenario: Value with surrounding whitespace
- **WHEN** the generated line is `EMAIL: a@b.c`
- **THEN** a parsed value of `a@b.c` is not reported as a mismatch
