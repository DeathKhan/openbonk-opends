#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
set -eu
if [[ ${1:-} == verify ]]; then exec python3 -B "$(dirname "$0")/verify.py"; fi
exec python3 "$(dirname "$0")/emulator.py" "$@"
