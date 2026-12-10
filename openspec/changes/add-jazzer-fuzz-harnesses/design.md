## Context

ical4j ships Jazzer harnesses in a `fuzz` source set. They are wired up by `gradle/fuzz.gradle` and packaged by `fuzzPackage` into the layout OSS-Fuzz's `build.sh` consumes. The harness structure came from Benoit Tellier's twake-fuzz audit. ical4j-vcard depends on ical4j (4.2.4) but has its own parser:

```
bytes ─▶ InputStreamReader(UTF-8) ─▶ UnfoldingReader (ical4j) ─▶ BufferedReader.readLine()
      ─▶ BEGIN/END regex (strict, or relaxed with trailing whitespace)
      ─▶ PROPERTY_NAME_PATTERN  ^(group.)?NAME(?=[;:])  |  (group.)?X-NAME(?=[;:])
      ─▶ PROPERTY_VALUE_PATTERN (?<=[:]).*$                  value = text after the first ':' in the line
      ─▶ PARAMETERS_PATTERN     (?<=[;])[^:]*(?=[:])  ─▶ split(";") ─▶ split("=")
      ─▶ PropertyBuilder / ParameterBuilder (vCard factory suppliers) ─▶ Entity
```

`VCardOutputter` writes through ical4j's `FoldingWriter`. `UnfoldingReader` and `FoldingWriter` are already fuzzed by ical4j's `UnfoldingFoldingFuzzer`, so this change does not fuzz them in isolation.

`CompatibilityHints` are JVM-wide. `VCardBuilder` reads `KEY_RELAXED_PARSING` once, in its constructor. Some properties (for example `Photo#setValue`) read the hints again while values are being set.

## Goals / Non-Goals

**Goals:**
- Join the existing `ical4j` OSS-Fuzz project: match ical4j's fuzz build contract exactly, so the shared `build.sh` installs both packages with one loop.
- Give coverage-guided testing to the three highest-yield surfaces: whole-input parsing, write/re-parse stability, and parameter grammar.
- Report findings as deterministic, deduplicable crash signatures.

**Non-Goals:**
- Tier 2 and 3 harnesses (value types, `validate()`, output injection).
- Opening the google/oss-fuzz pull request (a follow-up; see Migration Plan) and CI fuzzing runs.
- Fixing defects the harnesses find.
- Sharing helper code with ical4j as a library.

## Decisions

### Copy ical4j's `fuzz.gradle`, adapted rather than shared
Copy the structure: the source set, `fuzzJar`, `fuzzPackage`, the per-harness table and the `check.dependsOn 'fuzzClasses'` wiring. Adapt three things:
- Drop the `options.errorprone` block (Error Prone is not applied in this build).
- Name the jar `ical4j-vcard-fuzz.jar`.
- Drop the ical4j-specific JVM options and keep the general ones: `-XX:-OmitStackTraceInFastThrow`, `-Dslf4j.internal.verbosity=ERROR`, and `-Dnet.fortuna.ical4j.timezone.update.enabled=false` (no network).
*Alternative*: publish the Gradle logic as a shared convention plugin. Rejected for now, because two consumers don't justify a plugin and the copy is about 150 lines.

### Package `net.fortuna.ical4j.vcard.fuzz`; instrument both projects
Harnesses live in `net.fortuna.ical4j.vcard.fuzz`. The documented local run uses `--instrumentation_includes='net.fortuna.ical4j.**'` and excludes `net.fortuna.ical4j.vcard.fuzz.**`. That way the ical4j `PropertyBuilder`, `ParameterBuilder` and `UnfoldingReader` code on the path also gives coverage feedback.

### Helpers are copied and slimmed: `VCards` and `Diff`
`VCards` provides:
- `hints(boolean relaxed)`, which toggles the same five keys as ical4j's `Ical.HINT_KEYS`.
- `builder(InputStream)`, which always builds a **fresh** `VCardBuilder` after the hints are set, so the constructor-time read sees the current input's hints.
- `write(VCard)`, using `new VCardOutputter(false)`.
- `parse(String)`.
- `debug()` and `abbreviate()`, with output gated on `FUZZ_MODE=reproduce`.

`Diff` deep-compares an `EntityList`: the entity count, then for each entity its properties in order, comparing the name (case-insensitive), the group prefix, the `getValue()` string, and the parameters in order (name and value). It returns the first difference as a path string, or `null`. A custom diff is used instead of `equals()` so the AssertionError message shows where the models diverged.

### Join the existing `ical4j` OSS-Fuzz project
OSS-Fuzz builds each project in one Docker image and installs every fuzz target into a single flat `$OUT`. Joining `projects/ical4j` means its Dockerfile clones `ical4j-vcard` next to `ical4j`, and its `build.sh` runs `./gradlew fuzzPackage` in both repos and generates a launcher for each `fuzzers.tsv` line.

```
$SRC/ical4j        ─ fuzzPackage ─▶ build/fuzz/{lib/, *.dict, *.options, *_seed_corpus.zip, fuzzers.tsv}
$SRC/ical4j-vcard  ─ fuzzPackage ─▶ build/fuzz/{lib/, ...same layout...}
                                          │
build.sh, per package:                    ▼
  cp lib/*.jar  → $OUT/<pkg>-lib/          (ical4j-lib/, ical4j-vcard-lib/)
  cp *.dict *.options *_seed_corpus.zip → $OUT/
  for each fuzzers.tsv line → $OUT/<Harness> launcher, classpath = $OUT/<pkg>-lib/*
```

This imposes three constraints on this repo:
- **Unique names.** Every vcard harness class name starts with `VCard`. `ParameterParsingFuzzer` was renamed to `VCardParameterParsingFuzzer` for this reason, since ical4j could plausibly add a harness with that name. The `.dict`, `.options` and `_seed_corpus.zip` names follow the class name, so they cannot clash either.
- **Identical package format.** `fuzzers.tsv` keeps ical4j's two columns (the fully qualified class, a tab, then the JVM options), so `build.sh` needs no vcard-specific parsing. The harness classes are in `net.fortuna.ical4j.vcard.fuzz` and its launchers pass `--instrumentation_excludes=net.fortuna.ical4j.vcard.fuzz.**`. `build.sh` derives this from the class's package rather than hard-coding it.
- **Separate classpath.** vcard's `lib/` contains the *released* ical4j jar it declares (4.2.4). It is installed into its own `$OUT` subdirectory instead of merged with ical4j's. Merging would put two ical4j versions on one classpath, or make vcard run against ical4j HEAD jars it was never compiled against.

*Alternative (rejected)*: build vcard against ical4j HEAD (a Gradle composite build or a `mavenLocal` substitution in `build.sh`). That would catch ical4j regressions that break vcard. But a source-incompatible ical4j change would then break the shared OSS-Fuzz build for both projects, and vcard releases pair with released ical4j versions anyway.

*Alternative (rejected for now)*: a separate `ical4j-vcard` OSS-Fuzz project.

| | Shared `ical4j` (chosen) | Separate `ical4j-vcard` |
|---|---|---|
| Acceptance | Already accepted | Needs a new review; may be refused |
| Build failure contained | ✗ a vcard breakage stops ical4j fuzzing too, and the reverse | ✓ |
| CIFuzz on vcard PRs | Awkward: vcard is a secondary checkout, not `main_repo` | ✓ native |
| Coverage and Fuzz Introspector reports | Mixed with ical4j | ✓ vcard on its own |
| Regression bisection | Ranges follow ical4j's commits; vcard commits are less clear (assumed, not checked against OSS-Fuzz) | ✓ |
| Fuzzing CPU budget | Shared with ical4j's 18 targets | Own allocation |
| Setup and maintenance | One `build.sh` loop | Two `project.yaml`, `Dockerfile` and `build.sh` sets |
| Naming and classpath rules | `VCard` prefix, separate `lib` folder | None |
| Triage | One project label | Two labels, same contact |

The shared project is chosen for three reasons:
- **Acceptance is the deciding factor.** New OSS-Fuzz projects must show a significant user base or importance to critical infrastructure. vcard is a niche companion module and is likely to be redirected to `ical4j` anyway.
- **The main downside is reduced.** One build breaking both is mitigated: `check` compiles the harnesses on every vcard build, and `build.sh` builds vcard's default branch.
- **Upstream has nothing to build yet.** `projects/ical4j` has no Dockerfile or `build.sh`, so a split would double the onboarding work before either repo is fuzzed.

**PR-time fuzzing without a separate project.** If vcard wants fuzzing on its own pull requests, the route is ClusterFuzzLite in vcard's GitHub Actions. It reuses the same `fuzzPackage` output and needs no OSS-Fuzz project. That is a follow-up, outside this change.

**When to revisit.** Revisit the split if vcard build breakages or crash volume start disrupting ical4j's fuzzing, or if vcard-specific coverage reporting becomes important. Splitting would be cheap: the `VCard` naming and the separate `lib` folder already make vcard's package stand alone, so a new project would reuse it unchanged.

### Selector byte: bit 0 only
ical4j uses bit 1 to choose the suppress-invalid builder. VCardBuilder has no such variant, so only bit 0 (strict or relaxed hints) is defined, and the seed prefixes are `00` and `01`. The remaining bits are reserved and ignored. Bits are ignored rather than rejected so that a mutated selector still runs a case.

### Harness contracts
- **VCardBuilderParseFuzzer** (`byte[]`): selector, then `build()`.
  - `ParserException` and `IOException` are a normal return.
  - Any other throwable propagates, and Jazzer reports it.
  - A `ParserException` whose cause is an NPE or ClassCastException is rethrown as `WrappedRuntimeDefect`, a separate low-severity signature, as in ical4j.
  - An accepted `VCard` has `toString()` called on it.
- **VCardOutputRoundTripFuzzer** (`byte[]`):
  - Parse. If parsing fails, or `toString`/`write` throws on the first model, return, because the parse harness already reports that.
  - Before writing, check every property and parameter name against `[A-Za-z0-9-]+`. A group prefix is checked separately against the same pattern. This catches first-parse corruption that stays stable on re-parse.
  - Write, then re-parse. A re-parse failure or a non-null `Diff` is an AssertionError.
  - Write a second time. The output must be byte-identical to the first.
  - Line checks: the output ends with CRLF, contains no bare CR or LF, and every physical line is at most 75 chars. A line over 75 UTF-8 octets throws `LineOverSeventyFiveOctets` (an AssertionError subclass), so this already-known FoldingWriter behaviour has its own signature.
- **VCardParameterParsingFuzzer** (`FuzzedDataProvider`):
  - Builds one entity: `BEGIN:VCARD`, `VERSION:4.0`, then a generated property line, then `END:VCARD`.
  - The property name is drawn from a small pool of known names (`NOTE`, `TEL`, `EMAIL`, `X-FOO`, `ADR`) with an optional `group.` prefix.
  - Each of 0–4 parameters has a name from a pool (`TYPE`, `PREF`, `LABEL`, `X-P`, `ALTID`, `LANGUAGE`). Its value is a DQUOTE-wrapped `QSAFE-CHAR*` (which may contain `:`, `;`, `,` and `=`) or a `SAFE-CHAR*` token.
  - The value is drawn from text without CR/LF.
  - The harness keeps the intended (name, group, params, value) tuple as the reference. After parsing (strict hints), the property must have that name and group, the parameter values with DQUOTEs removed (RFC 6350 §3.3, §5), and the exact value text.
  - Comparisons go through `getValue()`. A pool property whose factory normalises the value (`TEL`) is compared after applying the same normalisation, or is limited to values that the factory accepts verbatim. That choice is made per pool entry in the harness.
  - The reference is the generator's own intent, not a second parser. This keeps it independent of the code under test.

### Seeds and dictionary
- `fuzzPackage` reads seeds from `src/test/resources/samples/{valid,invalid}/*.vcf` (prefixed `00` and `01`), plus `src/fuzz/corpus/<Harness>/` files as they are.
- New corpus seeds are added for the byte-input harnesses:
  - RFC 6350 §8 example
  - vCard 3.0 (RFC 2426) example
  - vCard 2.1 with `ENCODING=QUOTED-PRINTABLE` and bare `TEL;HOME;VOICE:` types
  - quoted parameter values with `:`, `;` and `,`
  - grouped properties (`item1.EMAIL`, `item1.X-ABLabel`)
  - a multi-entity file
- `vcf.dict` contains `BEGIN:VCARD`, `END:VCARD`, the property and parameter names from `PropertyName` and `ParameterName`, `VERSION:4.0`, `VERSION:3.0`, `VERSION:2.1`, `ENCODING=b`, `VALUE=uri`, `\r\n`, `\r\n `, `\\,`, `\\;`, `\\n` and `"`.
- `VCardParameterParsingFuzzer` draws from a FuzzedDataProvider, so it gets a single empty seed and a small `-extra` dict of the pool tokens.

## Risks / Trade-offs

- [The harnesses crash on a known defect immediately, which blocks exploration (for example, quoted `:` in a parameter)] → Expected and acceptable. Findings are recorded as follow-up changes. For local exploration past a known crash, Jazzer's `--keep_going` / `-ignore_crashes` and the separate signature subclasses keep distinct defects apart. The harnesses are not loosened to hide defects.
- [The JVM-wide `CompatibilityHints` leak between inputs] → Every input sets the hints before it builds anything, and `fuzzerInitialize` resets them to strict. The VCardBuilder is never reused.
- [The copied helpers drift from ical4j] → Acceptable at this size. If a third project adopts fuzzing, revisit a shared test-fixtures artifact (see Open Questions).
- [Upstream `projects/ical4j` currently has only `project.yaml` (no Dockerfile or build.sh), so neither package is actually fuzzed until the oss-fuzz pull request lands] → The pull request adds both packages at once. Until then, harnesses run locally per the README. Packaging both repos identically means that pull request is one generic loop.
- [A vcard harness that fails to build breaks the shared OSS-Fuzz build for ical4j too] → `check` compiles the harnesses on every vcard build. `build.sh` pins vcard to its default branch, the same way it pins ical4j.
- [`check` gets slower because it compiles `src/fuzz`] → Negligible: a handful of classes.
- [`VCardParameterParsingFuzzer`'s reference encodes our reading of RFC 6350 §3.3] → The generator emits only grammar-conformant lines, so any mismatch is a parser defect or a deliberate deviation. Deviations get a documented exclusion in the harness Javadoc.

## Migration Plan

Additive only: there are no `src/main` changes and nothing is published. To roll back, revert the commit. `fuzzPackage` is opt-in; only `check`'s compile step is always on.

Rollout to OSS-Fuzz (follow-up, outside this repo):
1. Land this change and ical4j's packaging (already on its default branch).
2. Open one google/oss-fuzz pull request against `projects/ical4j`:
   - the `Dockerfile` clones both repos
   - `build.sh` runs `fuzzPackage` in each and installs each package as described above
3. Check it with `infra/helper.py build_fuzzers ical4j` and `check_build ical4j`. The `VCard*` targets should be listed next to ical4j's.

To roll back on OSS-Fuzz, drop the vcard clone and loop entry from the pull request or a later one. ical4j is unaffected.

## Open Questions

- Who opens the oss-fuzz pull request, and does it wait for ical4j's own `build.sh` to be upstreamed first or add both together? (This design assumes both together.)
- Should `VCards`, `Diff` and the Gradle logic eventually move to a shared ical4j artifact?
