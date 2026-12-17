#!/usr/bin/env bash
#
# 敏感信息检查
#
# 在 CI 与本地提交前执行，确保仓库不含真实凭据。
# 退出码非 0 表示发现疑似敏感信息，应阻止提交。
#
# 用法：./scripts/check-no-secrets.sh
#
set -uo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT="${SCRIPT_DIR}/.."
cd "${ROOT}" || exit 1

FOUND=0
RED='\033[0;31m'
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
NC='\033[0m'

# 仅检查源码与配置，跳过构建产物与二进制
FILES=$(find . -type f \
    \( -name "*.kt" -o -name "*.kts" -o -name "*.xml" -o -name "*.toml" \
       -o -name "*.yml" -o -name "*.yaml" -o -name "*.md" -o -name "*.json" \
       -o -name "*.sh" -o -name "*.properties" \) \
    -not -path "./.git/*" \
    -not -path "*/build/*" \
    -not -path "./.gradle/*" \
    -not -name "check-no-secrets.sh" \
    -not -name "fetch-xray-aar.sh" \
    2>/dev/null)

report() {
    echo -e "${RED}❌ $1${NC}"
    echo "$2" | head -10
    echo
    FOUND=1
}

echo "=== 1. 检查 PEM 私钥块 ==="
# 用 Python 做上下文判断：仅当出现真实特征（长 base64 正文且非测试标记）才报错
R=$(python3 - <<'PYEOF'
import re, subprocess, sys
files = subprocess.run(
    ["bash","-c","find . -type f \\( -name '*.kt' -o -name '*.kts' -o -name '*.xml' -o -name '*.toml' -o -name '*.yml' -o -name '*.yaml' -o -name '*.md' -o -name '*.json' -o -name '*.sh' -o -name '*.properties' \\) -not -path './.git/*' -not -path '*/build/*' -not -path './.gradle/*' -not -name 'check-no-secrets.sh' -not -name 'fetch-xray-aar.sh'"],
    capture_output=True, text=True).stdout.split()

TEST_MARKERS = ("FAKEKEYFORTESTONLY","DONOTUSE","test1234567890","LogSanitizer","BEGIN ... PRIVATE KEY","***REDACTED***")
hits=[]
for f in files:
    try: text=open(f,encoding="utf-8",errors="ignore").read()
    except Exception: continue
    for m in re.finditer(r"-----BEGIN [A-Z ]*PRIVATE KEY-----(.*?)-----END [A-Z ]*PRIVATE KEY-----", text, re.S):
        body=m.group(1)
        if any(k in body for k in TEST_MARKERS): continue
        if any(k in text[max(0,m.start()-300):m.start()] for k in TEST_MARKERS): continue
        # 真实私钥正文特征：存在 >=40 字符的纯 base64 行
        if re.search(r"^[A-Za-z0-9+/=]{40,}$", body, re.M):
            line = text[:m.start()].count("\n")+1
            hits.append(f"{f}:{line}: 疑似真实私钥")
print("\n".join(hits))
PYEOF
)
if [[ -n "${R}" ]]; then report "发现真实 PEM 私钥" "${R}"; else echo -e "${GREEN}✅ 无私钥${NC}"; fi

echo "=== 2. 检查代理 URI（含真实主机） ==="
R=$(grep -rnE "(vless|vmess|trojan|hysteria2?)://[^\"'\s]*@[0-9]{1,3}\.[0-9]{1,3}\.[0-9]{1,3}\.[0-9]{1,3}" ${FILES} 2>/dev/null \
    | grep -vE "192\.0\.2\.|198\.51\.100\.|203\.0\.113\." \
    | grep -v "example\.com")
if [[ -n "${R}" ]]; then report "发现含真实 IP 的代理 URI" "${R}"; else echo -e "${GREEN}✅ 无（仅文档地址）${NC}"; fi

echo "=== 3. 检查非保留网段的 IPv4 ==="
# 排除：127.x / 10.x / 192.168.x / 172.16-31.x / 192.0.2.x / 198.51.100.x / 203.0.113.x / 0.0.0.0 / 255.x
R=$(grep -rnoE "\b([0-9]{1,3})\.([0-9]{1,3})\.([0-9]{1,3})\.([0-9]{1,3})\b" ${FILES} 2>/dev/null \
    | awk -F: '{print $1":"$2":"$3}' \
    | while IFS=: read -r file line ip; do
        IFS=. read -r a b c d <<< "$ip"
        # 跳过保留/私有网段
        [[ "$a" == "127" ]] && continue
        [[ "$a" == "10" ]] && continue
        [[ "$a" == "0" ]] && continue
        [[ "$a" == "255" ]] && continue
        [[ "$a" == "192" && "$b" == "168" ]] && continue
        [[ "$a" == "192" && "$b" == "0" && "$c" == "2" ]] && continue
        [[ "$a" == "198" && "$b" == "51" && "$c" == "100" ]] && continue
        [[ "$a" == "203" && "$b" == "0" && "$c" == "113" ]] && continue
        [[ "$a" == "172" && "$b" -ge 16 && "$b" -le 31 ]] && continue
        # 公共 DNS / 连通性探测地址（用于「取默认路由网卡」等合法用途）
        [[ "$ip" == "1.1.1.1" ]] && continue
        [[ "$ip" == "1.0.0.1" ]] && continue
        [[ "$ip" == "8.8.8.8" ]] && continue
        [[ "$ip" == "8.8.4.4" ]] && continue
        [[ "$ip" == "9.9.9.9" ]] && continue
        [[ "$ip" == "223.5.5.5" ]] && continue
        [[ "$ip" == "119.29.29.29" ]] && continue
        # 跳过版本号样式（如 1.2.3.4 在依赖坐标中出现较少，保守报告）
        echo "$file:$line: $ip"
      done)
if [[ -n "${R}" ]]; then report "发现疑似真实 IP" "${R}"; else echo -e "${GREEN}✅ 无${NC}"; fi

echo "=== 4. 检查 UUID（排除测试占位） ==="
R=$(grep -rnoE "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}" ${FILES} 2>/dev/null \
    | grep -vE "11111111-2222-4333-8444-555555555555|00000000-0000-0000-0000-000000000000|/versions/9/OSGI")
if [[ -n "${R}" ]]; then report "发现疑似真实 UUID" "${R}"; else echo -e "${GREEN}✅ 无${NC}"; fi

echo "=== 5. 检查疑似 REALITY 公钥（43 字符 base64url） ==="
R=$(grep -rnoE "\"[A-Za-z0-9_-]{43}\"" ${FILES} 2>/dev/null \
    | grep -vE "TEST_PUBLIC_KEY")
if [[ -n "${R}" ]]; then report "发现疑似 REALITY 公钥" "${R}"; else echo -e "${GREEN}✅ 无${NC}"; fi

echo "=== 6. 检查硬编码密码关键字 ==="
R=$(grep -rnE "(password|passwd|secret|token)\s*=\s*\"[^\"]{8,}\"" ${FILES} 2>/dev/null \
    | grep -vE "test-password|TEST_|not-real|示例|placeholder|xxx|\*\*\*" \
    | grep -v "LogSanitizer")
if [[ -n "${R}" ]]; then report "发现疑似硬编码密码" "${R}"; else echo -e "${GREEN}✅ 无${NC}"; fi

echo "============================================"
if [[ ${FOUND} -eq 0 ]]; then
    echo -e "${GREEN}✅ 检查通过：未发现敏感信息${NC}"
    exit 0
else
    echo -e "${RED}❌ 检查失败：请清理后重新提交${NC}"
    echo -e "${YELLOW}参考规范：docs/ZERO_PRESET_POLICY.md${NC}"
    exit 1
fi
