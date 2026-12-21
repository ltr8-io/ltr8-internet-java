#!/usr/bin/env bash
# Runs the benchmarks of benchmarks/RESULTS.md on Java 27 and writes JMH's text and JSON output to benchmarks/raw/.
#
#   benchmarks/run.sh public <label>      the public entry points, which run on any commit from the harness's on
#   benchmarks/run.sh pollution <label>   the public entry points, clean and polluted; public alone, so the same
#   benchmarks/run.sh windows             a kept window of each type, and the ladder of receiver types
#   benchmarks/run.sh facts               facts a lexer measures on the window: its cost, the parser's saving, both
#   benchmarks/run.sh lexer               facts collected by TSON's two lexers, as they are and with no copy
#   benchmarks/run.sh lexer-recheck       the arms of that whose forks parted, with four forks
#
# JAVA_HOME may name another JDK to run Gradle; the benchmarks run on the toolchain's Java 27 whichever it is.
set -euo pipefail
cd "$(dirname "$0")/.."
OUT=$PWD/benchmarks/raw
mkdir -p "$OUT"
export JAVA_HOME="${JAVA_HOME:-$HOME/.sdkman/candidates/java/27.0.1.1-oracle}"
./gradlew -q jmhClasses
run() { ./gradlew -q jmh -Pjmh="$1 -prof gc -rf json -rff $OUT/$2.json -o $OUT/$2.txt"; }
# The load average before and after a run, beside its output.
load() { echo "$(date '+%Y-%m-%d %H:%M:%S') $1 $(sysctl -n vm.loadavg)" >> "$OUT/lexer-load.txt"; }

case "${1:-}" in
  public)
    label="${2:?a label for the output, such as before or after}"
    run 'IriIsValidBenchmark.string' "$label-isvalid-string"
    run 'IriIsValidBenchmark.(builder|octets) -p input=short,long,nonAscii' "$label-isvalid-other"
    run 'IriParseBenchmark.string' "$label-parse-string"
    run 'IriParseBenchmark.(builder|octets) -p input=short,long,nonAscii' "$label-parse-other"
    ;;
  pollution)
    label="${2:?a label for the output, such as before or after}"
    run 'IriPublicPollutionBenchmark' "$label-public-pollution"
    ;;
  windows)
    run 'IriWindowBenchmark.isValid' windows-isvalid
    run 'IriWindowBenchmark.parse -p window=array,directBuffer -p input=nonAscii' windows-parse
    run 'IriDispatchBenchmark' dispatch
    ;;
  facts)
    run 'IriLexBenchmark' facts-lex
    run 'IriFactsBenchmark.isValid' facts-isvalid
    run 'IriFactsBenchmark.parse -p input=short,long,nonAscii,percent' facts-parse
    run 'IriLexParseBenchmark' facts-lexparse
    run 'IriFactsProfileBenchmark' facts-profile
    run 'IriIsValidBenchmark.(string|builder|octets) -p input=long,nonAscii' facts-public-isvalid
    run 'IriParseBenchmark.(string|builder|octets) -p input=long,nonAscii' facts-public-parse
    ;;
  lexer)
    ./gradlew -q jmh -Pjmh="LexFixturesCheck" > "$OUT/lexer-check.txt" 2>&1
    for lexer in Json Tson; do
      load "before ${lexer}LexFactsBenchmark"
      run "${lexer}LexFactsBenchmark" "lexer-$(echo $lexer | tr '[:upper:]' '[:lower:]')"
      load "after ${lexer}LexFactsBenchmark"
    done
    ;;
  lexer-recheck)
    # The arms whose forks parted in the first run, again with four forks.
    load "before recheck"
    json='none,string.local,number.measure,number.range,number.local,number.kept,number.fresh'
    tson='none,nfcOff,unquoted.range,unquoted.local,unquoted.range.skip,unquoted.local.skip'
    run "JsonLexFactsBenchmark.copy -f 4 -p arm=$json" lexer-json-copy-recheck
    run 'JsonLexFactsBenchmark.window -f 4 -p arm=none,string.local' lexer-json-window-recheck
    run "TsonLexFactsBenchmark.copy -f 4 -p arm=$tson" lexer-tson-copy-recheck
    load "after recheck"
    ;;
  *)
    echo "usage: $0 public <label> | pollution <label> | windows | facts | lexer | lexer-recheck" >&2
    exit 2
    ;;
esac
