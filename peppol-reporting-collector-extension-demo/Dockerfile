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
# Example Dockerfile that bakes the peppol-reporting-collector-extension-demo SPI extension into a
# collector image. It layers on top of an existing collector image and drops the thin extension jar
# into /ext, which the base image already puts on the classpath via LOADER_PATH=/ext (see the
# top-level Dockerfile).
#
# Build (from this module directory, after "mvn package"):
#   docker build -t peppol-reporting-collector-with-demo-ext .
#
# Or override the base image:
#   docker build --build-arg COLLECTOR_IMAGE=peppol-reporting-collector:0.1.0 -t peppol-reporting-collector-with-demo-ext .
#
# The assemble.sh script in this directory performs both the Maven build and this Docker build in
# one step.

ARG COLLECTOR_IMAGE=peppol-reporting-collector:latest
FROM ${COLLECTOR_IMAGE}

LABEL org.opencontainers.image.title="peppol-reporting-collector-with-demo-ext"
LABEL org.opencontainers.image.description="peppol-reporting-collector with the SPI extension demo baked in"

# Copy the thin extension jar (built by "mvn package") into the extension directory. The pattern
# also matches the -sources and -test-sources jars of the build, which are removed again.
COPY target/peppol-reporting-collector-extension-demo-*.jar /ext/
RUN rm -f /ext/*-sources.jar /ext/*-javadoc.jar
