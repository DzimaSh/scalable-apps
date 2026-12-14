#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
if command -v tectonic >/dev/null; then
  compiler=tectonic
elif [[ -x /Applications/ChatGPT.app/Contents/Resources/tectonic/tectonic ]]; then
  compiler=/Applications/ChatGPT.app/Contents/Resources/tectonic/tectonic
elif [[ -x "$HOME/.cache/codex-runtimes/codex-primary-runtime/dependencies/bin/override/tectonic" ]]; then
  compiler="$HOME/.cache/codex-runtimes/codex-primary-runtime/dependencies/bin/override/tectonic"
else
  compiler=xelatex
fi
if [[ $# == 0 ]]; then set -- 1 2 3 4; fi
for n in "$@"; do
  if [[ "$compiler" == xelatex ]]; then
    for pass in 1 2; do xelatex -interaction=nonstopmode -halt-on-error "lab$n.tex"; done
  else
    "$compiler" "lab$n.tex"
  fi
done
