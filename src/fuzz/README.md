# Fuzz harnesses

[Jazzer](https://github.com/CodeIntelligenceTesting/jazzer) harnesses for iCal4j vCard, built for the existing
[OSS-Fuzz](https://google.github.io/oss-fuzz/) `ical4j` project and runnable locally. They are not part of the
published artifact.

Each harness is a class in `net.fortuna.ical4j.vcard.fuzz` with a `fuzzerTestOneInput` method. Its simple name starts
with `VCard`, so it cannot collide with an ical4j harness in the shared OSS-Fuzz project. A harness that takes a whole
vCard reads a selector byte first: bit 0 set chooses the relaxed compatibility hints (relaxed parsing, unfolding,
validation, Outlook and Notes compatibility), clear the strict ones. The class Javadoc of each harness describes its
input and the behaviour it checks.

| Harness | Target |
|---|---|
| `VCardBuilderParseFuzzer` | `VCardBuilder#build` on raw bytes, then `toString()`: only `ParserException` / `IOException` may escape |
| `VCardOutputRoundTripFuzzer` | parse, write (`VCardOutputter`), parse: same model, stable output, well-formed lines |
| `VCardParameterParsingFuzzer` | content-line parameters (quoted values holding `:` `;` `,` `=`) against RFC 6350 §3.3 |

## Layout

- `java/`: the harnesses and their shared helpers (`VCards`, `Diff`).
- `dictionaries/`: libFuzzer dictionaries. `vcf.dict` is shared; `<Harness>-extra.dict` is specific to a harness.
- `corpus/<Harness>/`: seed inputs kept as they are, selector byte included (RFC 6350 and RFC 2426 examples, vCard
  2.1 quoted-printable, quoted parameters, grouped properties, several entities).

The per-harness settings (dictionaries, `max_len`, heap, extra JVM options and the seeds taken from
`src/test/resources/samples`) are in `gradle/fuzz.gradle`.

## Building

```bash
./gradlew fuzzPackage
```

This writes `build/fuzz`:

- `lib/`: the runtime classpath, as jars, including the ical4j release this project depends on. Jazzer itself is
  not included.
- `<Harness>.dict`, `<Harness>.options` and `<Harness>_seed_corpus.zip`, named as OSS-Fuzz expects.
- `fuzzers.tsv`: the harness class and its JVM options, separated by a tab, one per line (the same format as
  ical4j's).

`./gradlew check` compiles the harnesses, so API changes that break them fail the build.

## Running locally

With the [Jazzer](https://github.com/CodeIntelligenceTesting/jazzer/releases) jars (`jazzer` and `jazzer-api`,
from Maven Central or a release) in `$JAZZER`:

```bash
./gradlew fuzzPackage
CP="$(ls build/fuzz/lib/*.jar | tr '\n' ':')$JAZZER/jazzer-0.30.0.jar:$JAZZER/jazzer-api-0.30.0.jar"
H=VCardBuilderParseFuzzer
mkdir -p corpus/$H && unzip -oq build/fuzz/${H}_seed_corpus.zip -d corpus/$H
java $(grep "\.$H	" build/fuzz/fuzzers.tsv | cut -f2) -cp "$CP" com.code_intelligence.jazzer.Jazzer \
  --target_class=net.fortuna.ical4j.vcard.fuzz.$H \
  --instrumentation_includes='net.fortuna.ical4j.**' --instrumentation_excludes='net.fortuna.ical4j.vcard.fuzz.**' \
  -dict=build/fuzz/$H.dict corpus/$H
```

The instrumentation includes ical4j itself, so coverage of the `PropertyBuilder`, `ParameterBuilder` and
`UnfoldingReader` code on the path guides the fuzzer too. Add `--keep_going=N` to carry on past the first findings
(they are deduplicated by stack trace).

To replay a single input, pass the file instead of the corpus directory. With `FUZZ_MODE=reproduce` set, the harnesses
print the case they decoded (`[case]` lines on stderr):

```bash
FUZZ_MODE=reproduce java ... com.code_intelligence.jazzer.Jazzer --target_class=... crash-<sha1>
```

## OSS-Fuzz

vCard joins the existing `ical4j` project (`projects/ical4j` in google/oss-fuzz) rather than having one of its own;
`main_repo` stays ical4j, and crashes are reported under that project. The project's `Dockerfile` clones this
repository next to ical4j:

```dockerfile
RUN git clone --depth 1 https://github.com/ical4j/ical4j-vcard.git ical4j-vcard
```

and its `build.sh` installs each package the same way, each with its own classpath directory, so vcard runs against
the ical4j release it declares and never against the ical4j jars built from HEAD:

```bash
for pkg in ical4j ical4j-vcard; do
  (cd "$SRC/$pkg" && ./gradlew --no-daemon fuzzPackage)
  F="$SRC/$pkg/build/fuzz"
  mkdir -p "$OUT/$pkg-lib" && cp "$F"/lib/*.jar "$OUT/$pkg-lib/"
  cp "$F"/*.dict "$F"/*.options "$F"/*_seed_corpus.zip "$OUT/"
  while IFS=$'\t' read -r class jvm; do
    name="${class##*.}"
    pkgname="${class%.*}"
    cat > "$OUT/$name" <<LAUNCHER
#!/bin/bash
# LLVMFuzzerTestOneInput for fuzzer detection.
this_dir=\$(dirname "\$0")
CP=\$(ls \$this_dir/$pkg-lib/*.jar | tr '\n' ':')
LD_LIBRARY_PATH="$JVM_LD_LIBRARY_PATH":\$this_dir \\
\$this_dir/jazzer_driver --agent_path=\$this_dir/jazzer_agent_deploy.jar --cp=\$CP \\
  --target_class=$class --jvm_args="${jvm// /:}" \\
  --instrumentation_includes='net.fortuna.ical4j.**' --instrumentation_excludes="$pkgname.**" \$@
LAUNCHER
    chmod +x "$OUT/$name"
  done < "$F/fuzzers.tsv"
done
```

Upstream `projects/ical4j` has only a `project.yaml` today, so that pull request adds both packages at once. It is a
follow-up to this change, coordinated with ical4j; check it with
`python infra/helper.py build_fuzzers ical4j && python infra/helper.py check_build ical4j`, which should list the
`VCard*` targets next to ical4j's.

## Credits

The harness structure, helpers and packaging follow ical4j's fuzz harnesses, contributed by Benoit Tellier
([@chibenwa](https://github.com/chibenwa)) from the `twake-fuzz` audit of the iCal4j parsing surface.
