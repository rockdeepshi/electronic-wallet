#!/usr/bin/env bash
# ============================================================
# 安装 git pre-commit hook，提交前自动扫描秘钥
# 用法：bash scripts/install-git-hooks.sh
# 依赖：gitleaks（brew install gitleaks 或 https://github.com/gitleaks/gitleaks）
# ============================================================
set -e

PROJECT_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
HOOK_FILE="$PROJECT_ROOT/.git/hooks/pre-commit"

if [ ! -d "$PROJECT_ROOT/.git" ]; then
    echo "❌ 当前目录不是 git 仓库，请先执行 git init"
    exit 1
fi

cat > "$HOOK_FILE" << 'EOF'
#!/usr/bin/env bash
# pre-commit hook：扫描即将提交的内容是否含有秘钥
echo "🔍 Running gitleaks pre-commit scan..."

if ! command -v gitleaks &> /dev/null; then
    echo "⚠️  gitleaks 未安装，跳过扫描。建议执行：brew install gitleaks"
    exit 0
fi

# 注意：gitleaks v8.19+ 已废弃 `protect` 子命令，改用 `git --staged`
gitleaks git --staged --verbose --redact --no-banner
if [ $? -ne 0 ]; then
    echo ""
    echo "❌ 检测到疑似秘钥！提交已被阻止。"
    echo "如确认是误报，可在 .gitleaks.toml 的 allowlist 中添加豁免。"
    exit 1
fi

echo "✅ 未检测到秘钥泄露"
exit 0
EOF

chmod +x "$HOOK_FILE"
echo "✅ pre-commit hook 已安装到 $HOOK_FILE"
echo "💡 提示：首次使用请安装 gitleaks → brew install gitleaks"
