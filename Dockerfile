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

# Dockerfile for peppol-reporting-collector
# Downloads the executable JAR of a released version from the GitHub release - a local build is never used.
#   docker build --build-arg VERSION=<version> -t peppol-reporting-collector .

FROM eclipse-temurin:25-jre

LABEL maintainer="Philip Helger <philip@helger.com>"
LABEL org.opencontainers.image.title="peppol-reporting-collector"
LABEL org.opencontainers.image.description="Collects Peppol Reporting items of several Access Points and creates TSR and EUSR"
LABEL org.opencontainers.image.url="https://github.com/phax/peppol-reporting-collector"
LABEL org.opencontainers.image.licenses="Apache-2.0"

# The directories are group owned by GID 0 with the group permissions mirroring the owner permissions,
# so the image also runs as an arbitrary non-root UID (Kubernetes "restricted" PodSecurity profile,
# OpenShift). This must happen before the VOLUME instruction, because changes to a volume path made
# after its VOLUME line are discarded.
RUN mkdir -p /ext /var/peppol-reporting-collector/data && \
    chgrp -R 0 /ext /var/peppol-reporting-collector/data && \
    chmod -R g=u /ext /var/peppol-reporting-collector/data

VOLUME /tmp
VOLUME /var/peppol-reporting-collector/data

# Runtime extensions and extra JDBC drivers: every jar in /ext is added to the classpath by the
# PropertiesLauncher of the ZIP layout (ADR 0016). /ext is a plain directory, not a volume, so that
# derived images can bake extensions in; a bind mount works as well.
ENV LOADER_PATH=/ext

# Block the compromised eMudhra intermediate CA certificates (16 certificates, including the
# ones cross-signed by Sectigo AAA), see https://github.com/phax/phoss-ap/issues/115
# Source: https://emudhra.we-have-a-problem.com/impacted-intermediates.json
# The hashes are appended to the JDK "blocked.certs" file. This is idempotent, so it stays
# harmless once the base image ships a JDK that already blocks them.
# The file must remain world-readable for arbitrary non-root UIDs.
RUN BLOCKED="$JAVA_HOME/lib/security/blocked.certs" && \
    grep -q 42C4ACCD12C4F59597925E1A08A7A90102608543809308D50EC427E118BA1493 "$BLOCKED" || \
      { echo >> "$BLOCKED" && \
        printf '%s\n' \
          '# eMudhra compromised intermediate CAs (disclosed 2026-10-20)' \
          '42C4ACCD12C4F59597925E1A08A7A90102608543809308D50EC427E118BA1493' \
          '45A883F349AEDFD5F3A649B5498FFB121712BA8B448F3F2A91DBC5A766FCDDBE' \
          '98B896625C0C230ADEEC3EB2CF6AAD5001ECF9156A68644E82374CE5833BC25B' \
          '5F1DED4DD590AF74631290CF073B122A2AAC6A1FA479778A0BD43579BD832699' \
          'E7568FE6E12331F4FD7DE61DA4C7559D0F8EB192A218D4741A3BA75184333838' \
          '579480AEA166290BD3C643589E795FC0D0E54E86505D180F1DFF99EFD3199512' \
          '0164D7CEAE5BB909C272AF151FF44B1177AE9B47D9424B94F1D9558C30934D19' \
          '62B7F9868263F72F6911FC78CEAF72C1979158B7368BF648683BB2AA39B02E72' \
          'CB6E15165AC802E9B3F993F16C25D41F4E81C21EBDE71AE1B012AC00BF9C7C3F' \
          '7485B51C0ED192878FA1D2F948FB529AE1842CC5086C4B67F7BE5B2039DE9489' \
          '432EC25F0D28DE9006D97BF752F17BBB2CD41F669933FCB072D9A1148D0261F3' \
          'FD9D5C2DBBD4995AB69B8D50C439D9527B00529199C2FD01B2174EB58F07021F' \
          '9E39DE2881273ACC225A149C72BA3E0F51424963669AB633EE1DC7DF5DB067B4' \
          'A496E23AC0CAB8155FC9B117B97EAE368EFCBB9041AEC8804D5A308D2D01C2D8' \
          '4B2460A466F95FD40113BCDCCA2CEB29B3B093921DE45474DA7DF48874C630B1' \
          '84112972B8E59D14560AE7E7119654474AAD119990CF3722BFC1E3B91615E1FD' >> "$BLOCKED"; }

# Store all ph-oton data (users, roles, audit, ...) below the data volume declared above
ENV GLOBAL_DATAPATH=/var/peppol-reporting-collector/data/

# The version to package - the JAR is always downloaded from the GitHub release, never taken from a local
# build, so that no local files end up in the image
# It is required: "${VERSION:?}" in the URL below fails the build if it is not set
ARG VERSION
LABEL org.opencontainers.image.version="${VERSION}"
ADD --chmod=0444 https://github.com/phax/peppol-reporting-collector/releases/download/peppol-reporting-collector-parent-pom-${VERSION:?}/peppol-reporting-collector-webapp-${VERSION}.jar /app.jar

EXPOSE 8080

# Liveness: "/ping" only tells that the process answers. The readiness ("/ready") must not be used here:
# a container that is merely not ready (e.g. database not reachable) must not be restarted in a loop.
# The base image contains neither curl nor wget, so the request is made with bash only. The port is the default of the application.
HEALTHCHECK --interval=30s --timeout=5s --start-period=60s --retries=3 \
  CMD ["bash", "-c", "exec 3<>/dev/tcp/127.0.0.1/8080 && printf 'GET /ping HTTP/1.0\\r\\nHost: localhost\\r\\n\\r\\n' >&3 && head -n 1 <&3 | grep -q ' 200 '"]

# Disable the HotSpot Base64 intrinsic as mitigation for CVE-2026-114938 ("Java2Shell")
ENTRYPOINT ["java", \
            "-XX:-UseBASE64Intrinsics", \
            "-Djava.security.egd=file:/dev/urandom", \
            "-XX:InitialRAMPercentage=10", \
            "-XX:MinRAMPercentage=50", \
            "-XX:MaxRAMPercentage=80", \
            "-jar", "/app.jar"]
