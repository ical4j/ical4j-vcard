# fuzz-testing Specification

## Purpose
Coverage-guided fuzzing of the vCard parsing surface with Jazzer. The spec covers:
- keeping the fuzz source set out of the published artifact
- the `fuzzPackage` output, which follows ical4j's format so both repos can share the `ical4j` OSS-Fuzz project
- the input conventions the harnesses share (selector byte, reproduce mode)
- the checks each harness makes: parsing, parse/write/re-parse stability, and RFC 6350 §3.3 parameter grammar
## Requirements
### Requirement: Fuzz harnesses are built in an isolated source set
The build SHALL compile the fuzz harnesses from `src/fuzz/java` in a dedicated `fuzz` source set, which compiles against the `main` output. The Jazzer API SHALL be a compile-only dependency of that source set. Neither the harness classes nor Jazzer SHALL appear in the published artifact or its declared dependencies.

#### Scenario: Published jar excludes harnesses
- **WHEN** `./gradlew jar` is run
- **THEN** the main jar contains no classes in the `net.fortuna.ical4j.vcard.fuzz` package

#### Scenario: Published POM excludes Jazzer
- **WHEN** the publication POM is generated
- **THEN** it declares no `com.code-intelligence` dependency

### Requirement: Check compiles the harnesses
`./gradlew check` SHALL compile the `fuzz` source set, so that an API change that breaks a harness fails the build.

#### Scenario: Broken harness fails check
- **WHEN** a public API used by a harness is changed incompatibly and `./gradlew check` is run
- **THEN** the build fails at `compileFuzzJava`

### Requirement: Fuzz packaging produces the OSS-Fuzz layout
A `fuzzPackage` task SHALL write `build/fuzz/` containing:
- a `lib/` directory with the runtime classpath jars, the main jar and the harness jar
- for each harness, `<Harness>.dict`, `<Harness>.options` (with a `[libfuzzer]` section and `max_len`) and a non-empty `<Harness>_seed_corpus.zip`
- a `fuzzers.tsv` with one line per harness, holding the fully qualified harness class and its JVM options, separated by a tab

#### Scenario: Package contains every Tier 1 harness
- **WHEN** `./gradlew fuzzPackage` is run
- **THEN** `build/fuzz/fuzzers.tsv` lists `VCardBuilderParseFuzzer`, `VCardOutputRoundTripFuzzer` and `VCardParameterParsingFuzzer`, and each has a `.dict`, a `.options` and a `_seed_corpus.zip` file

#### Scenario: Sample files seed the byte-input harnesses
- **WHEN** `./gradlew fuzzPackage` is run
- **THEN** the seed corpus zips of `VCardBuilderParseFuzzer` and `VCardOutputRoundTripFuzzer` contain each `src/test/resources/samples/valid/*.vcf` and `samples/invalid/*.vcf` file once with selector byte `00` and once with `01`, plus the files under `src/fuzz/corpus/<Harness>/` unchanged

#### Scenario: Structured-input harness has a non-empty corpus
- **WHEN** a harness has no seed globs and no corpus directory
- **THEN** its seed corpus zip contains a single empty entry

### Requirement: Harnesses can join the shared ical4j OSS-Fuzz project
The fuzz package SHALL be installable into the existing `ical4j` OSS-Fuzz project alongside ical4j's own package. To make that possible:
- every harness class SHALL be in the `net.fortuna.ical4j.vcard.fuzz` package, and its simple name SHALL start with `VCard`
- `fuzzers.tsv` SHALL use the same two tab-separated columns as ical4j's: the fully qualified class, then the JVM options
- `lib/` SHALL be self-contained, including the ical4j version that vcard declares, so it can be installed into its own directory under `$OUT`

#### Scenario: No target name collides with ical4j
- **WHEN** the harness names in vcard's `fuzzers.tsv` are compared with those in ical4j's `fuzzers.tsv`
- **THEN** no simple class name appears in both, and every vcard name starts with `VCard`

#### Scenario: Package is installable with ical4j's format
- **WHEN** a script that reads ical4j's `fuzzers.tsv` reads vcard's
- **THEN** every line splits into exactly two tab-separated fields, a class name under `net.fortuna.ical4j.vcard.fuzz.` and a JVM options string

#### Scenario: Library directory runs a harness on its own
- **WHEN** a harness is launched with a classpath of only `build/fuzz/lib/*.jar` plus the Jazzer jars
- **THEN** it starts without a `ClassNotFoundException` or `NoClassDefFoundError`

### Requirement: Byte-input harnesses read a selector byte
A harness taking raw bytes SHALL use the first byte as a selector and the rest as the vCard input. Bit 0 of the selector SHALL choose relaxed compatibility hints when set and strict hints when clear. A new `VCardBuilder` SHALL be constructed after the hints are applied. An empty input SHALL be ignored.

#### Scenario: Relaxed selector enables relaxed parsing
- **WHEN** the input is `0x01` followed by `BEGIN:VCARD \r\nFN:x\r\nEND:VCARD\r\n` (trailing whitespace after BEGIN)
- **THEN** the harness parses it with `KEY_RELAXED_PARSING` enabled and does not report a defect

#### Scenario: Empty input
- **WHEN** the input is zero bytes long
- **THEN** the harness returns without parsing

### Requirement: Parsing raw input raises only checked parse errors
`VCardBuilderParseFuzzer` SHALL pass the input to `VCardBuilder#build()`. The outcome SHALL be a returned `VCard` or a thrown `ParserException` or `IOException`; any other throwable SHALL be reported as a defect. A `ParserException` whose cause is a `NullPointerException` or `ClassCastException` SHALL be reported under a distinct `WrappedRuntimeDefect` signature. `toString()` on a returned `VCard` SHALL NOT throw.

#### Scenario: Malformed input is rejected cleanly
- **WHEN** the input after the selector is `NOT A VCARD`
- **THEN** `build()` throws `ParserException` and the harness returns normally

#### Scenario: Unchecked exception escapes the builder
- **WHEN** `build()` throws an `IllegalArgumentException` for some input
- **THEN** the harness lets it propagate, so Jazzer reports a finding

### Requirement: Written vCards re-parse to the same model
`VCardOutputRoundTripFuzzer` SHALL parse the input, write it with a non-validating `VCardOutputter` and parse the output again, with the same hints throughout. For an input that parses and writes without error:
- every property name, parameter name and group prefix in the first model SHALL match `[A-Za-z0-9-]+`
- the output SHALL re-parse
- the second model SHALL equal the first: entity count, and for each entity, property order, names, groups, values and parameters
- a second write SHALL be byte-identical to the first

#### Scenario: Round trip drift is reported
- **WHEN** the re-parsed model differs from the first model
- **THEN** the harness throws an AssertionError that names the entity index and the property path where they first differ

#### Scenario: Output does not re-parse
- **WHEN** the written output throws `ParserException` on re-parse
- **THEN** the harness throws an AssertionError that includes the parser message and an abbreviated copy of the output

#### Scenario: First-parse failure is out of scope
- **WHEN** the input does not parse, or writing the first model throws
- **THEN** the round-trip harness returns without reporting, because `VCardBuilderParseFuzzer` covers it

### Requirement: Written content lines are well formed
Every output written by `VCardOutputRoundTripFuzzer` SHALL be checked as follows:
- the output SHALL end with CRLF
- no physical line SHALL contain a bare CR or LF
- no physical line SHALL exceed 75 characters

A physical line within 75 characters but over 75 UTF-8 octets SHALL be reported under the distinct `LineOverSeventyFiveOctets` signature.

#### Scenario: Line longer than 75 characters
- **WHEN** a physical line of the output is 76 characters long
- **THEN** the harness throws an AssertionError that names the line number

#### Scenario: Multi-byte characters exceed the octet limit
- **WHEN** a physical line is 75 characters but 80 UTF-8 octets
- **THEN** the harness throws `LineOverSeventyFiveOctets`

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

### Requirement: Harness cases can be reproduced
Each harness SHALL print the case it decoded (the selector, the hints and the intermediate outputs) to standard error when the environment variable `FUZZ_MODE` is `reproduce`, and SHALL print nothing otherwise.

#### Scenario: Replaying a crash input
- **WHEN** a crash file is replayed with `FUZZ_MODE=reproduce`
- **THEN** stderr contains `[case]` lines describing the decoded input

### Requirement: Fuzzing is documented
`src/fuzz/README.md` SHALL list each harness and its target, describe the directory layout, give the `fuzzPackage` build command, give a local Jazzer run command and a single-input replay, describe the OSS-Fuzz integration with the shared `ical4j` project (the Dockerfile clone, the per-package `lib` directory and the `build.sh` install loop), and credit the ical4j / twake-fuzz harness structure.

#### Scenario: Running a harness locally from the README
- **WHEN** a developer follows the README's local run instructions with the Jazzer jars available
- **THEN** the chosen harness starts fuzzing from its unpacked seed corpus

