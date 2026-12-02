#!/usr/bin/env bash
# KUSI push guard. Refuses a push that would publish a device serial or another private value.
#
# `make hooks` installs a small pre-push hook into the common git dir (all branches and worktrees) and copies this
# script to ~/.config/kusi/prepush-guard.sh, which the hook runs. So the guard also runs when a branch without this
# file is pushed. See docs/kusi/HOW_IT_IS_BUILT.md, "Private device file and push guard".
#
# What it scans: for every pushed ref, the commits the remote does not have yet (local sha, minus the old remote sha
# and every ref of that remote; for a new branch: the commits not on any ref of that remote), their added lines,
# file names and commit messages. Commits on the refs of the public upstream remotes (nightscout/AndroidAPS,
# blaqone/AAPS-autoISF, T-o-b-i-a-s/AndroidAPS; KUSI_GUARD_UPSTREAM_RE) are public already and not scanned, so an
# upstream sync does not drown the push in findings from other people's code. It refuses the push on
#   - a term of the deny lists (case-insensitive): ~/.config/kusi/deny.txt (KUSI_DENY_FILE) and
#     ~/.config/whatif-autoisf/deny.txt (KUSI_WHATIF_DENY_FILE) when present. One term per line; lines starting
#     with '#' and terms under 3 characters are ignored. A hit names file, commit and "deny-list term", never the term;
#   - a key or secret file: *.jks *.keystore *.p12 *.pem keystore.properties .env *.env google-services.json,
#     except the three known safe files below;
#   - a password or token assignment with a literal value (storePassword, keyPassword, password, secret, token,
#     api key ... = "<value>"); variables, placeholders and preference key names are not literals;
#   - adb -s followed by a literal device id (not a variable or placeholder).
# Matched values are never printed.
#
# Modes
#   pre-push hook:  prepush-guard.sh <remote> <url>, ref lines on stdin (git does this)
#   dry run:        prepush-guard.sh --dry-run <remote> <local branch>[:<remote branch>] ...   (always exits 0)
# Escape hatch for one push: KUSI_PUSH_GUARD=off git push ...

set -u
set -o pipefail

ZERO=0000000000000000000000000000000000000000
# Upstream AAPS files and the test app's dummy (project number 0): known safe, reviewed 2 Dec 2026.
ALLOW_FILES="_docs/demo_keystore.jks
app/google-services.json
kusi/testapp/google-services.json"

KUSI_DENY_FILE="${KUSI_DENY_FILE:-$HOME/.config/kusi/deny.txt}"
KUSI_WHATIF_DENY_FILE="${KUSI_WHATIF_DENY_FILE:-$HOME/.config/whatif-autoisf/deny.txt}"
# Fetch URLs of third-party public upstreams; their remote-tracking refs are excluded from the scan.
KUSI_GUARD_UPSTREAM_RE="${KUSI_GUARD_UPSTREAM_RE:-github\.com[:/](nightscout/AndroidAPS|blaqone/AAPS-autoISF|T-o-b-i-a-s/AndroidAPS)(\.git)?/?$}"

say() { printf '%s\n' "$*" >&2; }

mode=hook
if [ "${1:-}" = "--dry-run" ]; then mode=dry; shift; fi
remote="${1:-origin}"
[ $# -gt 0 ] && shift

if [ "$mode" = hook ] && [ "${KUSI_PUSH_GUARD:-}" = "off" ]; then
	say ""
	say "############################################################################"
	say "##  KUSI PUSH GUARD IS OFF FOR THIS PUSH (KUSI_PUSH_GUARD=off).           ##"
	say "##  Nothing was checked. Serials, keys and passwords can go public now.  ##"
	say "############################################################################"
	say ""
	exit 0
fi

denyfiles=""
if [ -f "$KUSI_DENY_FILE" ]; then
	denyfiles="$KUSI_DENY_FILE"
else
	say "push guard: WARNING: deny list $KUSI_DENY_FILE is missing (make secrets-setup). Device serials are not checked;"
	say "            the key file, password/token and adb -s checks still run."
fi
if [ -f "$KUSI_WHATIF_DENY_FILE" ]; then
	denyfiles="$denyfiles
$KUSI_WHATIF_DENY_FILE"
fi

# Ref lines: "<local ref> <local sha> <remote ref> <remote sha>"
reflines=""
if [ "$mode" = hook ]; then
	reflines=$(cat)
else
	[ $# -gt 0 ] || set -- "$(git rev-parse --abbrev-ref HEAD)"
	for spec in "$@"; do
		lb="${spec%%:*}"
		rb="${spec#*:}"
		[ "$rb" = "$spec" ] && rb="$lb"
		lsha=$(git rev-parse --verify -q "$lb^{commit}") || { say "push guard: no such branch: $lb"; continue; }
		rsha=$(git rev-parse --verify -q "refs/remotes/$remote/$rb^{commit}") || rsha=$ZERO
		reflines="$reflines
refs/heads/$lb $lsha refs/heads/$rb $rsha"
	done
fi

# Excluded: the commits the push remote has (its remote-tracking refs) and those of the public upstream remotes.
# A push to a URL or to a remote without refs scans everything that is not on a public upstream.
exclude=""
if [ -n "$(git for-each-ref --count=1 "refs/remotes/$remote/" 2>/dev/null)" ]; then
	exclude="--remotes=$remote"
fi
for r in $(git remote); do
	[ "$r" = "$remote" ] && continue
	u=$(git config --get "remote.$r.url")
	if [[ "$u" =~ $KUSI_GUARD_UPSTREAM_RE ]]; then
		exclude="$exclude --remotes=$r"
	fi
done

IFS= read -r -d '' AWKPROG <<'AWK' || true
function trim(s) { gsub(/^[ \t\r]+|[ \t\r]+$/, "", s); return s }
function base(p,   i) { i = split(p, parts, "/"); return parts[i] }
function hit(file, cls, ln,   key) {
	key = commit SUBSEP file SUBSEP cls
	if (!(key in seen)) {
		seen[key] = ln; cnt[key] = 0
		order[++norder] = key
	}
	cnt[key]++
}
function denyhit(s,   ls, i) {
	ls = tolower(s)
	for (i = 1; i <= nterms; i++) if (index(ls, T[i])) return 1
	return 0
}
function keyfile(p,   b) {
	if (p in allowed) return 0
	b = base(p)
	if (b == "keystore.properties" || b == ".env" || b == "google-services.json") return 1
	if (b ~ /\.(jks|keystore|p12|pem|env)$/) return 1
	return 0
}
function configfile(p,   b) {
	b = tolower(base(p))
	return (b ~ /\.(properties|env|ya?ml|ini|cfg|conf|toml|mk|sh|bash|zsh)$/ || b ~ /^\.env/ || b == "makefile")
}
function placeholder(v,   lv) {
	if (length(v) < 6) return 1
	if (substr(v, 1, 1) ~ /[$<{%@\[(\\]/) return 1
	if (index(v, "${") || index(v, "$(") || index(v, "{{") || index(v, " ")) return 1
	lv = tolower(v)
	if (lv ~ /example|change_?me|placeholder|your|xxx|\*\*\*|\.\.\.|dummy|fake|sample|redacted|secret|passw|token|keystore|[<>]/) return 1
	if (v ~ /^[A-Z_]+$/) return 1                    # CONSTANT_NAME or SERIAL-style placeholder
	if (v ~ /^[a-z_]+$/ && index(v, "_")) return 1  # preference key name
	if (lv ~ /^(true|false|null|none|empty)$/) return 1
	return 0
}
function pwlit(t, file,   lt, rest, q, v, i, c) {
	lt = tolower(t)
	if (match(lt, /(store_?password|key_?password|passwd|password|pwd|secret|token|api_?key)["']?[ \t]*(:=|\?=|=|:)[ \t]*/)) {
		rest = substr(t, RSTART + RLENGTH)
		c = substr(rest, 1, 1)
		if (c == "=" || c == ">") return 0       # == or => is no assignment
		if (c == "\"" || c == "'") {
			q = c; rest = substr(rest, 2); i = index(rest, q)
			if (i == 0) return 0
			v = substr(rest, 1, i - 1)
		} else {
			if (!configfile(file)) return 0      # unquoted values only count in config and shell files
			v = rest; sub(/[ \t;,)#"'].*$/, "", v)
		}
		return !placeholder(v)
	}
	if (match(lt, /(store_?password|key_?password)[ \t]+["']/)) {   # Groovy: storePassword "<value>"
		rest = substr(t, RSTART + RLENGTH); i = index(rest, substr(t, RSTART + RLENGTH - 1, 1))
		if (i == 0) return 0
		return !placeholder(substr(rest, 1, i - 1))
	}
	return 0
}
function adblit(t,   lt, v) {
	lt = tolower(t)
	if (!match(lt, /(^|[^a-z0-9_])adb[)}"']?[ \t]+(-[a-z][ \t]+)?-s[ \t]+["']?/)) return 0
	v = substr(t, RSTART + RLENGTH); sub(/[ \t"'`;)|&].*$/, "", v)
	if (v == "" || substr(v, 1, 1) ~ /[$<{%\\]/) return 0
	if (v !~ /[0-9]/) return 0                      # SERIAL, ip:port, DEVICE: placeholders
	if (v ~ /^(emulator-[0-9]+|localhost:[0-9]+|127\.0\.0\.1:[0-9]+)$/) return 0
	return 1
}
BEGIN {
	nterms = 0
	nf = split(ENVIRON["KUSI_GUARD_DENYFILES"], F, "\n")
	for (k = 1; k <= nf; k++) {
		f = trim(F[k]); if (f == "") continue
		while ((getline line < f) > 0) {
			line = trim(line)
			if (line == "" || substr(line, 1, 1) == "#" || length(line) < 3) continue
			T[++nterms] = tolower(line)
		}
		close(f)
	}
	na = split(ENVIRON["KUSI_GUARD_ALLOW"], A, "\n"); for (k = 1; k <= na; k++) allowed[A[k]] = 1
	ncommits = 0; inmsg = 0; inhunk = 0; curfile = ""; np = 1
}
substr($0, 1, 3) == "\001C " {
	commit = $2; np = NF - 2; if (np < 1) np = 1
	ncommits++; inmsg = 1; inhunk = 0; curfile = ""
	next
}
inmsg {
	if ($0 == "\003") { inmsg = 0; next }
	if (denyhit($0)) hit("(commit message)", "deny-list term", 0)
	if (adblit($0)) hit("(commit message)", "adb -s with a literal device id", 0)
	next
}
/^:/ {
	inhunk = 0
	p = $0; sub(/^[^\t]*\t/, "", p); sub(/\t.*$/, "", p)
	st = $0; sub(/\t.*$/, "", st); n = split(st, S, " "); st = S[n]
	if (st ~ /^D+$/) next
	if (keyfile(p)) hit(p, "key or secret file", 0)
	if (denyhit(p)) hit(p, "deny-list term (file name)", 0)
	next
}
/^diff --(git|cc|combined) / {
	inhunk = 0; curfile = ""
	if ($0 ~ /^diff --(cc|combined) /) { curfile = $0; sub(/^diff --(cc|combined) /, "", curfile) }
	next
}
!inhunk && /^\+\+\+ / {
	if ($0 == "+++ /dev/null") curfile = ""
	else { curfile = substr($0, 5); sub(/^b\//, "", curfile) }
	next
}
!inhunk && /^--- / { next }
/^@@/ {
	inhunk = 1
	h = $0; sub(/^@+ /, "", h); n = split(h, H, " "); ln = 0
	for (k = 1; k <= n; k++) if (substr(H[k], 1, 1) == "+") { ln = H[k]; sub(/^\+/, "", ln); sub(/,.*$/, "", ln); ln += 0; break }
	next
}
inhunk {
	c1 = substr($0, 1, 1)
	if (c1 != " " && c1 != "+" && c1 != "-" && c1 != "\\") { inhunk = 0; next }
	if (c1 == "\\") next
	pre = substr($0, 1, np)
	if (pre ~ /-/) next
	if (index(pre, "+") && curfile != "") {
		t = substr($0, np + 1)
		if (denyhit(t)) hit(curfile, "deny-list term", ln)
		if (pwlit(t, curfile)) hit(curfile, "password or token literal", ln)
		if (adblit(t)) hit(curfile, "adb -s with a literal device id", ln)
	}
	ln++
	next
}
END {
	for (k = 1; k <= norder; k++) {
		split(order[k], P, SUBSEP)
		where = P[2]
		if (denyhit(where)) {                       # never print a file name that holds a term
			d = where; if (!sub(/\/[^\/]*$/, "", d) || denyhit(d)) d = ""
			where = (d == "" ? "" : d "/") "<file name withheld>"
		}
		if (seen[order[k]] > 0) where = where ":" seen[order[k]]
		extra = cnt[order[k]] > 1 ? " (" cnt[order[k]] " lines)" : ""
		printf "  %s  %s: %s%s\n", substr(P[1], 1, 10), where, P[3], extra
	}
	printf "#SUMMARY %d %d\n", ncommits, norder
}
AWK

total=0
refused=0
while read -r lref lsha rref rsha; do
	[ -n "${lref:-}" ] || continue
	[ "$lsha" = "$ZERO" ] && continue   # deleting a remote ref publishes nothing
	notargs="$exclude"
	if [ "$rsha" != "$ZERO" ] && git cat-file -e "$rsha^{commit}" 2>/dev/null; then
		notargs="$notargs $rsha"
	fi
	# shellcheck disable=SC2086
	n=$(git rev-list --count "$lsha" --not $notargs)
	if [ "$n" = 0 ]; then
		say "push guard: $rref: no new commits"
		continue
	fi
	# shellcheck disable=SC2086
	out=$(git -c core.quotepath=off -c log.showsignature=false --no-pager log --no-color --no-ext-diff --no-textconv \
		--no-renames --raw -p --cc --unified=0 --src-prefix=a/ --dst-prefix=b/ \
		--format='%x01C %H %P%n%B%n%x03' "$lsha" --not $notargs |
		KUSI_GUARD_DENYFILES="$denyfiles" KUSI_GUARD_ALLOW="$ALLOW_FILES" awk "$AWKPROG")
	st=$?
	findings=$(printf '%s\n' "$out" | grep -v '^#SUMMARY' || true)
	summary=$(printf '%s\n' "$out" | sed -n 's/^#SUMMARY //p')
	# Fail closed: a git or awk error, or fewer commits read than counted, refuses the push.
	if [ "$st" != 0 ] || [ -z "$summary" ] || [ "${summary%% *}" != "$n" ]; then
		refused=1
		say "push guard: $rref: the scan failed (status $st, ${summary%% *} of $n commits read). Refused."
		continue
	fi
	nf=${summary#* }
	total=$((total + nf))
	if [ "$nf" -gt 0 ]; then
		refused=1
		say "push guard: $rref: $n commits scanned, $nf findings:"
		say "$findings"
	else
		say "push guard: $rref: $n commits scanned, clean"
	fi
done <<EOF
$reflines
EOF

if [ "$refused" = 1 ]; then
	if [ "$mode" = dry ]; then
		say "push guard (dry run): a push would be REFUSED ($total findings)."
		exit 0
	fi
	say ""
	say "PUSH REFUSED by the KUSI push guard ($total findings, values not shown)."
	say "Remove the value from the commits before pushing (amend or rebase the unpushed commits)."
	say "Deliberate exception for one push only: KUSI_PUSH_GUARD=off git push ..."
	exit 1
fi
[ "$mode" = dry ] && say "push guard (dry run): a push would pass."
exit 0
