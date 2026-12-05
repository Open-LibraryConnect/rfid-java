#!/usr/bin/env bash
# ==============================================================================
# Script: install-feig-sdk.sh
# Description: Installs bundled FEIG SDK Gen3 JARs into the local Maven repository (~/.m2/repository)
#              or publishes them to a remote Maven repository / GitHub Packages.
# ==============================================================================

set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
PROJECT_ROOT="$(cd "${SCRIPT_DIR}/.." && pwd)"
LIB_DIR="${PROJECT_ROOT}/lib"

MVN_CMD="${PROJECT_ROOT}/mvnw"
if [ ! -x "${MVN_CMD}" ]; then
    MVN_CMD="mvn"
fi

REPO_URL="${1:-}"
REPO_ID="${2:-}"

echo "=========================================================="
echo " FEIG SDK Gen3 Maven Installer"
echo " Project root: ${PROJECT_ROOT}"
echo "=========================================================="

declare -A ARTIFACTS=(
    ["fedm-java-api-7.1.0.jar"]="de.feig:fedm-java-api:7.1.0"
    ["fedm-funit-java-api-1.1.0.jar"]="de.feig:fedm-funit-java-api:1.1.0"
    ["fedm-service-java-api-11.2.1.jar"]="de.feig:fedm-service-java-api:11.2.1"
)

for JAR in "${!ARTIFACTS[@]}"; do
    FILE="${LIB_DIR}/${JAR}"
    COORDS="${ARTIFACTS[$JAR]}"
    IFS=':' read -r GROUP_ID ARTIFACT_ID VERSION <<< "${COORDS}"

    if [ ! -f "${FILE}" ]; then
        echo "Error: FEIG JAR file not found: ${FILE}" >&2
        exit 1
    fi

    if [ -n "${REPO_URL}" ] && [ -n "${REPO_ID}" ]; then
        echo "Deploying ${ARTIFACT_ID} (${VERSION}) to ${REPO_URL} (${REPO_ID})..."
        "${MVN_CMD}" deploy:deploy-file \
            -Dfile="${FILE}" \
            -DgroupId="${GROUP_ID}" \
            -DartifactId="${ARTIFACT_ID}" \
            -Dversion="${VERSION}" \
            -Dpackaging=jar \
            -Durl="${REPO_URL}" \
            -DrepositoryId="${REPO_ID}"
    else
        echo "Installing ${ARTIFACT_ID} (${VERSION}) to local Maven repo (~/.m2)..."
        "${MVN_CMD}" install:install-file \
            -Dfile="${FILE}" \
            -DgroupId="${GROUP_ID}" \
            -DartifactId="${ARTIFACT_ID}" \
            -Dversion="${VERSION}" \
            -Dpackaging=jar
    fi
done

echo ""
echo "All FEIG SDK JARs processed successfully."
