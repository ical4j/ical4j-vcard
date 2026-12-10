## 1. Build wiring

- [x] 1.1 Add `jazzer = "0.30.0"` and a `jazzer-api` library entry (`com.code-intelligence:jazzer-api`) to `gradle/libs.versions.toml`
- [x] 1.2 Create `gradle/fuzz.gradle` from ical4j's version:
  - add the `fuzz` source set and the `fuzzImplementation`/`fuzzRuntimeOnly` configurations
  - add `fuzzCompileOnly libs.jazzer.api`, with no Error Prone block
  - wire `check.dependsOn 'fuzzClasses'`
  - add a `fuzzJar` task producing `ical4j-vcard-fuzz.jar`
- [x] 1.3 Add the `fuzzPackage` task with the per-harness table for the three Tier 1 harnesses:
  - dicts, `maxLen`, heap and selector prefixes `00`/`01`
  - seeds `samples/valid/*.vcf` and `samples/invalid/*.vcf`
  - JVM options `-XX:-OmitStackTraceInFastThrow`, `-Dnet.fortuna.ical4j.timezone.update.enabled=false` and `-Dslf4j.internal.verbosity=ERROR`
  - `fuzzers.tsv` uses the `net.fortuna.ical4j.vcard.fuzz.` prefix
- [x] 1.4 Add `apply from: "gradle/fuzz.gradle"` to `build.gradle`
- [x] 1.5 Verify that `./gradlew fuzzClasses` succeeds with an empty source set, and that the main `jar` and the generated POM do not include the fuzz classes or Jazzer

## 2. Shared helpers

- [x] 2.1 Add `VCards` in `src/fuzz/java/net/fortuna/ical4j/vcard/fuzz/`:
  - `HINT_KEYS`, `hints(boolean)`, `relaxed()`
  - `builder(InputStream)` (a fresh `VCardBuilder` each call), `parse(String)`, `write(VCard)` (non-validating `VCardOutputter`)
  - `DEBUG` (`FUZZ_MODE=reproduce`), `debug()`, `abbreviate()`
- [x] 2.2 Add `Diff`, which deep-compares entity lists (entity count; per entity, properties in order by name, group, `getValue()` and parameters in order) and returns the first difference path or `null`

## 3. Tier 1 harnesses

- [x] 3.1 Add `VCardBuilderParseFuzzer`:
  - selector bit 0 chooses the hints, then `build()`
  - `ParserException` and `IOException` return normally
  - a `ParserException` caused by an NPE or ClassCastException is rethrown as `WrappedRuntimeDefect`
  - `toString()` is called on the result
  - class Javadoc documents the input format and the checks
- [x] 3.2 Add `VCardOutputRoundTripFuzzer`:
  - selector, then parse; skip if the parse or first write fails
  - name and group check against `[A-Za-z0-9-]+`
  - write, re-parse, `Diff`, then a second write that must be byte-identical
  - line checks: CRLF ending, no bare CR/LF, at most 75 chars per line; the `LineOverSeventyFiveOctets` signature covers lines over 75 UTF-8 octets
- [x] 3.3 Add `VCardParameterParsingFuzzer` (`FuzzedDataProvider`):
  - draw the property name pool with an optional group, 0–4 parameters (quoted QSAFE-CHAR or SAFE-CHAR token) and a CR/LF-free value
  - build the entity text, then parse it under strict hints
  - assert the name, group, parameters in order with DQUOTEs removed, and the value
  - document any per-pool value normalisation (for example `TEL`) in the Javadoc

## 4. Dictionaries and seeds

- [x] 4.1 Add `src/fuzz/dictionaries/vcf.dict`: BEGIN/END, `VERSION` values, property and parameter names from `PropertyName`/`ParameterName`, `ENCODING=b`, `VALUE=uri`, CRLF and fold sequences, escapes `\,` `\;` `\n`, and DQUOTE
- [x] 4.2 Add `src/fuzz/dictionaries/VCardParameterParsingFuzzer-extra.dict` with the pooled property and parameter names, and set each harness's `dicts` in the fuzz.gradle table
- [x] 4.3 Add corpus seeds under `src/fuzz/corpus/VCardBuilderParseFuzzer/` and `VCardOutputRoundTripFuzzer/`, each with its selector byte:
  - RFC 6350 §8 example
  - RFC 2426 (3.0) example
  - vCard 2.1 with QUOTED-PRINTABLE and bare TYPE values
  - quoted parameters containing `:`, `;` and `,`
  - grouped properties (`item1.EMAIL`, `item1.X-ABLabel`)
  - a multi-entity file
- [x] 4.4 Run `./gradlew fuzzPackage` and check that `build/fuzz` has `lib/`, a `.dict`, a `.options` and a non-empty `_seed_corpus.zip` for each harness, and a three-line `fuzzers.tsv`

## 5. Documentation and verification

- [x] 5.1 Write `src/fuzz/README.md`: an "OSS-Fuzz" section stating that vcard joins the existing `ical4j` project, with the Dockerfile clone line and the `build.sh` per-package install loop (`$OUT/ical4j-vcard-lib/`, launcher per `fuzzers.tsv` line); harness table, layout, the `fuzzPackage` build, a local Jazzer run (`--instrumentation_includes='net.fortuna.ical4j.**'`, excluding `net.fortuna.ical4j.vcard.fuzz.**`), single-input replay with `FUZZ_MODE=reproduce`, and the credit to ical4j and Benoit Tellier's twake-fuzz harness structure
- [x] 5.2 Run each harness locally for a short time (for example `-max_total_time=60`) to confirm it starts from its corpus. Record any findings as follow-up issues or changes instead of fixing them here
- [x] 5.3 Run `./gradlew check` and confirm it passes with the fuzz source set compiled
- [x] 5.4 Verify shared-project compatibility:
  - every `fuzzers.tsv` class starts with `VCard` and none clashes with ical4j's `fuzzers.tsv`
  - each line has exactly two tab-separated fields
  - one harness starts using only `build/fuzz/lib/*.jar` plus the Jazzer jars
- [x] 5.5 Draft the follow-up google/oss-fuzz pull request for `projects/ical4j`: a Dockerfile that clones both repos, and a `build.sh` that runs `fuzzPackage` in each and installs each package into `$OUT/<pkg>-lib/`. Record it as a follow-up note in the README or an issue. Do not open the pull request from this change
