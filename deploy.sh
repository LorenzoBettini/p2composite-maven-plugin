#!/bin/sh

set -eu
cd "$(dirname "$0")"

mvn --show-version -Psonatype-oss-release -Dmaven.test.skip=true clean deploy -Dmaven.repository.credentialScope=id
