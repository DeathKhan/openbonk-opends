#!/usr/bin/env bash
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
out="$(mktemp -d)"
trap 'rm -rf "$out"' EXIT
dotnet build "$here/Flow.csproj" --artifacts-path "$out" --nologo -v:q
dotnet "$out/bin/Flow/debug/Flow.dll"
