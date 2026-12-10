## Why

`VCardBuilder` parses each unfolded content line with regular expressions (`PROPERTY_NAME_PATTERN`, `PROPERTY_VALUE_PATTERN`, `PARAMETERS_PATTERN`). It then splits parameters with `split(";")` and `split("=")`, which ignores quoting. This is the library's main untrusted-input surface: vCards arrive from address books, email attachments and CardDAV servers. The only test coverage is a handful of sample files. ical4j now has Jazzer harnesses (contributed from Benoit Tellier's twake-fuzz audit) and an OSS-Fuzz-ready packaging task. Adopting the same structure here gives vcard the same coverage-guided testing at low cost and keeps both projects consistent.

## What Changes

- Add a `fuzz` Gradle source set (via `gradle/fuzz.gradle`, applied from `build.gradle`), modelled on ical4j:
  - The source set compiles against `main` and uses Jazzer `jazzer-api` as `compileOnly`, so it is never part of the published artifact.
  - `check` depends on `fuzzClasses`, so an API change that breaks a harness fails the build.
  - A `fuzzJar` task builds the harness jar.
  - A `fuzzPackage` task writes `build/fuzz/` in the OSS-Fuzz layout: `lib/`, plus `<Harness>.dict`, `<Harness>.options` and `<Harness>_seed_corpus.zip` for each harness, plus `fuzzers.tsv`.
- Add `jazzer` (0.30.0) and `jazzer-api` to `gradle/libs.versions.toml`.
- Add three Tier 1 harnesses in `net.fortuna.ical4j.vcard.fuzz`:
  - `VCardBuilderParseFuzzer`: raw bytes go into `VCardBuilder#build()`. The only exceptions allowed are `ParserException` and `IOException`. An accepted card's `toString()` must not throw.
  - `VCardOutputRoundTripFuzzer`: parse, then write with a non-validating `VCardOutputter`, then parse again. The re-parsed model must deeply equal the first, a second write must be byte-identical, and every output line must be CRLF-terminated, contain no bare CR or LF, and be at most 75 chars long. Lines over 75 UTF-8 octets are reported under a separate minor signature.
  - `VCardParameterParsingFuzzer`: structured input builds content lines whose parameter values may be quoted and may contain `:`, `;`, `=` and `,`. The parsed property name, parameters and value are compared to an RFC 6350 §3.3 grammar reference.
- Add shared helpers: `VCards` (compatibility hint sets chosen by a selector byte, builder and outputter construction, `FUZZ_MODE=reproduce` debug output) and `Diff` (a deep comparison of entities and properties).
- Add a `vcf.dict` libFuzzer dictionary. Seed corpora come from `src/test/resources/samples/{valid,invalid}/*.vcf`, plus new RFC 6350, vCard 3.0 and vCard 2.1 seeds under `src/fuzz/corpus/`.
- Package the harnesses to join the **existing `ical4j` OSS-Fuzz project** (`projects/ical4j` in google/oss-fuzz) rather than a new one:
  - Every harness name starts with `VCard`, so the targets cannot collide with ical4j's in the shared, flat `$OUT` namespace.
  - `fuzzPackage` writes the same `fuzzers.tsv` format as ical4j, so one `build.sh` loop installs both packages. The vcard `lib/` goes into its own `$OUT` subdirectory, so vcard's ical4j dependency never overwrites the ical4j jars built from HEAD.
- Add `src/fuzz/README.md` with:
  - a table of the harnesses
  - build and local run instructions
  - the OSS-Fuzz integration contract (the Dockerfile clone and the `build.sh` steps the shared project needs)
  - a credit to the ical4j and twake-fuzz harness structure

Out of scope: Tier 2 and Tier 3 harnesses (value types, validation, output injection), CI fuzzing runs, and fixing any defects the harnesses find. Those defects become follow-up changes. The google/oss-fuzz pull request that adds the vcard clone and build steps is a follow-up outside this repository. Upstream `projects/ical4j` has only a `project.yaml` today, so that pull request also needs ical4j's own `Dockerfile` and `build.sh`, and is coordinated with ical4j.

## Capabilities

### New Capabilities
- `fuzz-testing`: the fuzz source set and its isolation from the published artifact, the packaging contract (`fuzzPackage` output layout, harness naming and classpath isolation for the shared ical4j OSS-Fuzz project), the input conventions shared by the harnesses (selector byte, reproduce mode), and the properties each Tier 1 harness checks.

### Modified Capabilities
<!-- None. The existing test-framework and vcard-validation requirements are unchanged. -->

## Impact

- **Build**: new `gradle/fuzz.gradle`; `build.gradle` gains `apply from: "gradle/fuzz.gradle"`; `gradle/libs.versions.toml` gains the Jazzer entries. `./gradlew check` now also compiles `src/fuzz`.
- **Code**: new `src/fuzz/` tree (java, dictionaries, corpus, README). No changes to `src/main`. The harnesses only consume the public API: `VCardBuilder`, `VCardOutputter`, `Entity`, `Property` and `Parameter`.
- **Dependencies**: `com.code-intelligence:jazzer-api` is compile-only in the fuzz source set and is not published. The Jazzer agent is supplied at run time (by OSS-Fuzz or a local jar).
- **OSS-Fuzz**: no new project. vcard crashes are reported under the `ical4j` project, to its existing primary contact. `project.yaml` keeps `main_repo` as ical4j; vcard is cloned as a second source in the Dockerfile.
- **Risk**: low for the shipped library. The harnesses are expected to find real parser defects, especially in parameter quoting. Those findings are triaged into separate changes rather than fixed here.
