#!/data/data/com.termux/files/usr/bin/bash
# Uso: bash termux.sh UbikStock.zip USUARIO/REPOSITORIO
set -euo pipefail
[ $# -eq 2 ] || { echo "Uso: bash termux.sh ZIP USUARIO/REPO"; exit 1; }
pkg install -y git gh unzip
gh auth status >/dev/null 2>&1 || gh auth login -s workflow
gh auth setup-git
[ ! -e UbikStock ] || { echo "Ya existe la carpeta UbikStock"; exit 1; }
unzip -q "$1"
cd UbikStock
git init -b main
git config user.name >/dev/null || git config user.name "$(gh api user -q .login)"
git config user.email >/dev/null || git config user.email "$(gh api user -q .login)@users.noreply.github.com"
git add .
git commit -m "UBIK STOCK inicial"
gh repo create "$2" --private --source=. --remote=origin --push
echo "APK: https://github.com/$2/actions"
