#!/usr/bin/env bash
#
# 下载 Xray 内核 AAR 并放入本地 maven 仓库
#
# 为什么放 maven 仓库而不是直接放 libs/：
#   AGP 不允许 Library 模块直接依赖本地 .aar 文件
#   （报错 "Direct local .aar file dependencies are not supported"）。
#   把它组织成标准 maven 坐标，即可正常作为依赖使用。
#
# 产出：
#   maven/com/vpspilot/libv2ray/26.12.11/libv2ray-26.12.11.aar
#   maven/com/vpspilot/libv2ray/26.12.11/libv2ray-26.12.11.pom
#
# 用法：./scripts/fetch-xray-aar.sh
#
set -euo pipefail

VERSION_DIR="26.12.11"
UPSTREAM_TAG="v26.12.11"
FILENAME="libv2ray.aar"
URL="https://github.com/2dust/AndroidLibXrayLite/releases/download/${UPSTREAM_TAG}/${FILENAME}"

# 上游 AAR 的 SHA-256（首次获取后固化，用于完整性校验）
EXPECTED_SHA256="${XRAY_AAR_SHA256:-228e169a49c44a7f49474c8eff900201c035f2e1abe16088dfeeaee491544d20}"

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT="${SCRIPT_DIR}/.."
TARGET_DIR="${ROOT}/maven/com/vpspilot/libv2ray/${VERSION_DIR}"
TARGET="${TARGET_DIR}/libv2ray-${VERSION_DIR}.aar"

mkdir -p "${TARGET_DIR}"

if [[ -f "${TARGET}" ]]; then
    echo "[fetch-xray-aar] 已存在: ${TARGET}"
else
    echo "[fetch-xray-aar] 下载 ${UPSTREAM_TAG} ..."
    curl -fL --retry 3 --retry-delay 2 --max-time 600 -o "${TARGET}" "${URL}"
    echo "[fetch-xray-aar] 完成: $(du -h "${TARGET}" | cut -f1)"
fi

# 完整性校验
ACTUAL_SHA256="$(sha256sum "${TARGET}" | cut -d' ' -f1)"
echo "[fetch-xray-aar] SHA-256: ${ACTUAL_SHA256}"

if [[ -n "${EXPECTED_SHA256}" && "${ACTUAL_SHA256}" != "${EXPECTED_SHA256}" ]]; then
    echo "[fetch-xray-aar] 错误：SHA-256 校验失败" >&2
    echo "  期望: ${EXPECTED_SHA256}" >&2
    echo "  实际: ${ACTUAL_SHA256}" >&2
    rm -f "${TARGET}"
    exit 1
fi

# 生成校验文件（Maven 仓库惯例）
(cd "${TARGET_DIR}" && sha1sum "libv2ray-${VERSION_DIR}.aar" | cut -d' ' -f1 > "libv2ray-${VERSION_DIR}.aar.sha1")
(cd "${TARGET_DIR}" && md5sum "libv2ray-${VERSION_DIR}.aar" | cut -d' ' -f1 > "libv2ray-${VERSION_DIR}.aar.md5")

echo "[fetch-xray-aar] maven 仓库就绪: ${TARGET_DIR}"
