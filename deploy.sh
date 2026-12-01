#!/bin/sh

set -eu
cd "$(dirname "$0")"

mvn --show-version -Prun-its,sonatype-oss-release clean deploy
