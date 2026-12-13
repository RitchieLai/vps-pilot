#!/usr/bin/env bash
#
# 下载 Xray 内核 AAR
#
# 用途：构建前获取 libv2ray.aar
# 说明：60MB 二进制不进 Git 仓库，每次构建时按需下载并校验 SHA-256
#
# 用法：./scripts/fetch-xray-aar.sh
#
set -euo pipefail

VERSION="v26.12.11"
FILENAME="libv2ray.aar"
URL="https://github.com/2dust/AndroidLibXrayLite/releases/download/${VERSION}/${FILENAME}"
# 预期 SHA-256，用于完整性校验（首次获取后填入）
EXPECTED_SHA256="${XRAY_AAR_SHA256:-228e169a49c44a7f49474c8eff900201c035f2e1abe16088dfeeaee491544d20}"

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
TARGET_DIR="${SCRIPT_DIR}/../libs"
TARGET="${TARGET_DIR}/${FILENAME}"

mkdir -p "${TARGET_DIR}"

if [[ -f "${TARGET}" ]]; then
    echo "[fetch-xray-aar] 已存在: ${TARGET}"
else
    echo "[fetch-xray-aar] 下载 ${VERSION} ..."
    curl -fL --retry 3 --retry-delay 2 --max-time 600 -o "${TARGET}" "${URL}"
    echo "[fetch-xray-aar] 完成: $(du -h "${TARGET}" | cut -f1)"
fi

# 校验
ACTUAL_SHA256="$(sha256sum "${TARGET}" | cut -d' ' -f1)"
echo "[fetch-xray-aar] SHA-256: ${ACTUAL_SHA256}"

if [[ -n "${EXPECTED_SHA256}" && "${ACTUAL_SHA256}" != "${EXPECTED_SHA256}" ]]; then
    echo "[fetch-xray-aar] 错误：SHA-256 校验失败" >&2
    echo "  期望: ${EXPECTED_SHA256}" >&2
    echo "  实际: ${ACTUAL_SHA256}" >&2
    rm -f "${TARGET}"
    exit 1
fi
