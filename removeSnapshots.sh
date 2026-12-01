#!/bin/sh

set -eu
cd "$(dirname "$0")"

mvn versions:set -DgenerateBackupPoms=false -DremoveSnapshot=true
