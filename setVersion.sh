#!/bin/sh

set -eu
cd "$(dirname "$0")"

if [ "$#" -ne 1 ] || [ -z "$1" ]; then
	echo "Usage: $0 VERSION" >&2
	exit 1
fi

mvn versions:set -DgenerateBackupPoms=false "-DnewVersion=$1"
