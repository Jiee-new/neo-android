#!/usr/bin/env bash
# Fetch Termux aarch64 neovim + dependency closure into app/src/main/assets/usr.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
DL="${TMPDIR:-/tmp/opencode}/nvimdroid-debs"
IDX="$DL/Packages.gz"
OUT="$ROOT/app/src/main/assets/usr"
LINKS="$ROOT/app/src/main/assets/symlinks.txt"
BASE="https://packages.termux.dev/apt/termux-main"

mkdir -p "$DL" "$OUT"
: > "$LINKS"
[ -f "$IDX" ] || curl -fsSL "$BASE/dists/stable/main/binary-aarch64/Packages.gz" -o "$IDX"

python3 - "$IDX" "$BASE" "$DL" "$OUT" <<'PY'
import gzip, os, subprocess, sys, tarfile

idx, base, dl, out = sys.argv[1:]
pkgs, cur = {}, None
with gzip.open(idx, "rt") as f:
    for line in f:
        line = line.strip()
        if not line:
            if cur: pkgs[cur["Package"]] = cur
            cur = None
        elif ":" in line and not line.startswith(" "):
            k, v = line.split(":", 1)
            if cur is None: cur = {"Package": v.strip()}
            else: cur[k] = v.strip()
if cur: pkgs[cur["Package"]] = cur

seen, queue = set(), ["neovim", "libc++", "libandroid-spawn"]
while queue:
    p = queue.pop(0)
    if p in seen or p not in pkgs: continue
    seen.add(p)
    info = pkgs[p]
    fn = info["Filename"]
    deb = os.path.join(dl, os.path.basename(fn))
    if not os.path.exists(deb):
        subprocess.run(["curl", "-fsSL", f"{base}/{fn}", "-o", deb], check=True)
    # ar x data.tar.* | tar -x -C out
    subprocess.run(["ar", "x", deb], cwd=dl, check=True)
    data = [x for x in os.listdir(dl) if x.startswith("data.tar")]
    assert data, deb
    with tarfile.open(os.path.join(dl, data[0])) as t:
        for m in t.getmembers():
            name = m.name.lstrip("./")
            prefix = "data/data/com.termux/files/usr/"
            if name.startswith(prefix):
                name = name[len(prefix):]
            elif name.startswith("usr/"):
                name = name[4:]
            else:
                continue
            # skip docs, headers, static libs, pkgconfig
            if any(s in name for s in ("/share/man/", "/include/", "/share/doc/", "/share/info/")): continue
            if name.endswith((".a", ".la", ".pc")): continue
            if m.issym():
                link = m.linkname.replace("/data/data/com.termux/files/usr", "@PREFIX@")
                if not link.startswith("@PREFIX@"):
                    import posixpath
                    link = "@PREFIX@/" + posixpath.normpath(posixpath.join(posixpath.dirname(name), link)).lstrip("/")
                with open(os.path.join(out, ".links"), "a") as lf:
                    lf.write(f"{name}|{link}\n")
                continue
            if m.islnk(): continue
            m.name = name
            t.extract(m, out, filter="data")
    for x in data: os.remove(os.path.join(dl, x))
    for dep in info.get("Depends", "").split(","):
        name = dep.strip().split(" ")[0].split("(")[0].strip()
        if name and name not in seen and name in pkgs: queue.append(name)
    print("extracted", p, flush=True)
PY

[ -f "$OUT/.links" ] && mv "$OUT/.links" "$LINKS"

# Rewrite Termux-hardcoded RUNPATH & nvim launcher shim to app-relative paths
python3 - "$OUT" <<'PY'
import sys, os
out = sys.argv[1]
bin_path = os.path.join(out, "libexec/nvim/nvim")
data = open(bin_path, "rb").read()
old = b"/data/data/com.termux/files/usr/lib"
new = b"$ORIGIN/../lib".ljust(len(old), b"\0")
assert data.count(old) >= 1
open(bin_path, "wb").write(data.replace(old, new))
for p in [os.path.join(out, "libexec/nvim/ex"), os.path.join(out, "libexec/nvim/view"),
          os.path.join(out, "libexec/nvim/vimdiff"), os.path.join(out, "libexec/nvim/vimtutor")]:
    if os.path.exists(p):
        d = open(p, "rb").read().replace(old, new)
        open(p, "wb").write(d)
PY
cat > "$OUT/bin/nvim" <<'SH'
#!/system/bin/sh
PREFIX="${PREFIX:-/data/user/0/com.wiji.nvimdroid/files/usr}"
LD_LIBRARY_PATH="$PREFIX/lib${LD_LIBRARY_PATH:+:$LD_LIBRARY_PATH}"
LD_PRELOAD="${LD_PRELOAD:+$LD_PRELOAD:}$PREFIX/lib/libluajit.so"
VIMRUNTIME="$PREFIX/share/nvim/runtime"
export LD_LIBRARY_PATH LD_PRELOAD VIMRUNTIME PREFIX
exec "$PREFIX/libexec/nvim/nvim" "$@"
SH
chmod 755 "$OUT/bin/nvim"

echo "=== runtime size ==="
du -sh "$OUT"
