#!/usr/bin/env bash
# Run from the repository root. Each run recreates run/horizonqa.
set -euo pipefail

run_suite() {
  local name=$1 suite=$2 status=0
  shift 2
  local report=build/horizonqa/horizonqa-result.json
  local args=()
  if [[ -n "$suite" ]]; then
    args+=("-PgameTestSelection=minefantasy2:$suite")
  fi
  ./gradlew runServer -PgameTests --console=plain --stacktrace "${args[@]}" "$@" || status=$?
  if [[ -d build/horizonqa ]]; then
    mkdir -p "build/ci-reports/$name"
    cp -R build/horizonqa/. "build/ci-reports/$name/"
  fi
  if (( status != 0 )); then return "$status"; fi
  python3 .github/scripts/check-build.py report "$report" --suite "$suite"
}

run_suite default ""
run_suite etfuturum EtFuturumInstalledTest -PtestEtFuturum

# Alternate recipes change native recipe IDs. Check startup and a config-independent suite.
config=run/config/MineFantasyII
backup=$(mktemp -d)
cp "$config"/{Crafting,Hardcore,Kitchen}.cfg "$backup/"
restore() {
  cp "$backup"/*.cfg "$config/"
  rm "$backup"/*.cfg
  rmdir "$backup"
}
trap restore EXIT
sh .github/scripts/flip-recipe-settings.sh "$config"
for file in Crafting.cfg Hardcore.cfg Kitchen.cfg; do
  if cmp -s "$backup/$file" "$config/$file"; then
    echo "No recipe settings changed in $file" >&2
    exit 1
  fi
done
run_suite recipes PerSourceTest
