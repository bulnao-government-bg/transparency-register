#!/usr/bin/env bash
# Спира trbg-app + trbg-gateway, стартирани от pull-and-run-3planes.sh.
set -euo pipefail
docker rm -f trbg-app trbg-gateway
