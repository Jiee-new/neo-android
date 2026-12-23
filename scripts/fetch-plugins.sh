#!/usr/bin/env bash
# Fetch offline LazyVim core + minimal pure-Lua plugins into app/src/main/assets/lazyvim/plugins.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
P="$ROOT/app/src/main/assets/lazyvim/plugins"
DL="${TMPDIR:-/tmp/opencode}/nvimdroid-plugins"
mkdir -p "$DL" "$P"

fetch() {
  local name="$1" repo="$2" ref="${3:-}"
  if [ -z "$ref" ]; then
    ref=$(curl -fsSL "https://api.github.com/repos/$repo/releases/latest" | grep '"tag_name"' | head -1 | cut -d'"' -f4)
  fi
  [ -n "$ref" ] || ref=main
  local kind=tags
  [[ "$ref" == "main" || "$ref" == "master" ]] && kind=heads
  echo "$name @ $ref ($repo)"
  curl -fsSL "https://github.com/$repo/archive/refs/$kind/$ref.tar.gz" -o "$DL/$name.tgz"
  rm -rf "$P/$name" && mkdir -p "$P/$name"
  tar xzf "$DL/$name.tgz" -C "$P/$name" --strip-components=1 \
    --exclude='.github' --exclude='tests' --exclude='docs' --exclude='*.md' --exclude='Makefile'
}

fetch lazy.nvim folke/lazy.nvim
fetch LazyVim LazyVim/LazyVim
fetch tokyonight.nvim folke/tokyonight.nvim
fetch which-key.nvim folke/which-key.nvim
fetch indent-blankline.nvim lukas-reineke/indent-blankline.nvim
fetch plenary.nvim nvim-lua/plenary.nvim master
fetch snacks.nvim folke/snacks.nvim

echo "=== plugins size ==="
du -sh "$P"
