#!/bin/bash
#
# Copyright (C) 2026 Philip Helger (www.helger.com)
# philip[at]helger[dot]com
#
# Licensed under the Apache License, Version 2.0 (the "License");
# you may not use this file except in compliance with the License.
# You may obtain a copy of the License at
#
#         http://www.apache.org/licenses/LICENSE-2.0
#
# Unless required by applicable law or agreed to in writing, software
# distributed under the License is distributed on an "AS IS" BASIS,
# WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
# See the License for the specific language governing permissions and
# limitations under the License.
#
#

#
# Build the peppol-reporting-collector-extension-demo SPI extension and assemble a collector Docker
# image with it baked into /ext.
#
# Usage:
#   ./assemble.sh                 build the jar + the Docker image "peppol-reporting-collector-with-demo-ext"
#   ./assemble.sh --jar-only      only build the thin extension jar (no Docker)
#   COLLECTOR_IMAGE=peppol-reporting-collector:0.1.0 ./assemble.sh
#                                 base the image on a specific collector tag
#
set -euo pipefail

# Resolve directories independent of the caller's working directory.
MODULE_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "${MODULE_DIR}/.." && pwd)"

IMAGE_NAME="${IMAGE_NAME:-peppol-reporting-collector-with-demo-ext}"
COLLECTOR_IMAGE="${COLLECTOR_IMAGE:-peppol-reporting-collector:latest}"

JAR_ONLY=false
[ "${1:-}" = "--jar-only" ] && JAR_ONLY=true

# 1. Build the thin extension jar. Run from the repository root and use "-am" so the API module is
#    (re)built if it is not yet in the local repository.
echo "==> Building peppol-reporting-collector-extension-demo jar"
mvn -f "${REPO_ROOT}/pom.xml" -pl peppol-reporting-collector-extension-demo -am -DskipTests clean package

JAR=""
for CANDIDATE in "${MODULE_DIR}"/target/peppol-reporting-collector-extension-demo-*.jar; do
  case "${CANDIDATE}" in
    *-sources.jar|*-javadoc.jar) ;;
    *) [ -f "${CANDIDATE}" ] && JAR="${CANDIDATE}" && break ;;
  esac
done
if [ -z "${JAR}" ]; then
  echo "==> No extension jar found in ${MODULE_DIR}/target" >&2
  exit 1
fi
echo "==> Built extension jar: ${JAR}"

if [ "${JAR_ONLY}" = true ]; then
  echo "==> --jar-only given; drop the jar above into the /ext directory of the collector and restart."
  exit 0
fi

# 2. Assemble the Docker image with the extension baked into /ext.
echo "==> Building Docker image '${IMAGE_NAME}' on top of '${COLLECTOR_IMAGE}'"
docker build \
  --build-arg COLLECTOR_IMAGE="${COLLECTOR_IMAGE}" \
  -t "${IMAGE_NAME}" \
  "${MODULE_DIR}"

echo "==> Done. Run it with e.g.:"
echo "    docker run --rm -p 8080:8080 ${IMAGE_NAME}"
echo "    Then watch the log for lines starting with '[extension-demo]'."
