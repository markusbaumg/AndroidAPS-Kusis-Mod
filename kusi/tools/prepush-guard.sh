#!/usr/bin/env bash
# KUSI push guard. Refuses a push that would publish a device serial or another private value.
#
# `make hooks` installs a small pre-push hook into the common git dir (all branches and worktrees) and copies this
# script to ~/.config/kusi/prepush-guard.sh, which the hook runs. So the guard also runs when a branch without this
# file is pushed. See docs/kusi/HOW_IT_IS_BUILT.md, "Private device file and push guard".
#
# What it scans: for every pushed ref, the commits the remote does not have yet (local sha, minus the old remote sha
# and every ref of that remote; for a new branch: the commits not on any ref of that remote): their added lines, file
# names, commit messages and the whole contents of added binary files (UTF-16 text too, which git treats as binary);
# for an annotated tag also its message; and the pushed ref names. Commits on the refs of the public upstream remotes
# (nightscout/AndroidAPS, blaqone/AAPS-autoISF, T-o-b-i-a-s/AndroidAPS; KUSI_GUARD_UPSTREAM_RE) are public already
# and not scanned, so an upstream sync does not drown the push in findings from other people's code.
# It refuses the push on
#   - a term of the deny lists (case-insensitive): ~/.config/kusi/deny.txt (KUSI_DENY_FILE) and
#     ~/.config/whatif-autoisf/deny.txt (KUSI_WHATIF_DENY_FILE) when present. One term per line; lines starting
#     with '#' and terms under 3 characters are ignored (in binary contents: under 6). A hit names file, commit and
#     "deny-list term", never the term;
#   - the signing passwords (storePassword, keyPassword) of ~/dev/androidkey/keystore.properties (KUSI_KEYPROPS),
#     read at run time, kept in memory only and never printed ("keystore password");
#   - a key or secret file, name case-insensitive: *.jks *.keystore *.p12 *.pfx *.pem *.key *.env .env .env.*
#     *keystore.properties* google-services.json devices.mk local.mk id_rsa id_dsa id_ecdsa id_ed25519, except the
#     three known safe files below;
#   - a password or token assignment with a literal value (storePassword, keyPassword, password, secret, token,
#     api key ... = "<value>"; unquoted values count in config and shell files, and after "=" in doc files);
#     variables, placeholders and preference key names are not literals;
#   - adb -s (also after other adb options) or ANDROID_SERIAL= followed by a literal device id.
# Matched values are never printed. Not covered: git push --no-verify, edits on the GitHub web site, a core.hooksPath
# that points elsewhere (git then never runs this hook), and Git LFS contents.
#
# Modes
#   pre-push hook:  prepush-guard.sh <remote> <url>, ref lines on stdin (git does this)
#   dry run:        prepush-guard.sh --dry-run <remote> <local branch>[:<remote branch>] ...   (always exits 0)
# Escape hatch for one push: KUSI_PUSH_GUARD=off git push ...

set -u
set -o pipefail
export LC_ALL=C   # bytes, not characters: a Latin-1 or binary line must not stop awk or grep

ZERO=0000000000000000000000000000000000000000
# Upstream AAPS files and the test app's dummy (project number 0): known safe, reviewed 2 Dec 2026.
ALLOW_FILES="_docs/demo_keystore.jks
app/google-services.json
kusi/testapp/google-services.json"

KUSI_DENY_FILE="${KUSI_DENY_FILE:-$HOME/.config/kusi/deny.txt}"
KUSI_WHATIF_DENY_FILE="${KUSI_WHATIF_DENY_FILE:-$HOME/.config/whatif-autoisf/deny.txt}"
KUSI_KEYPROPS="${KUSI_KEYPROPS:-$HOME/dev/androidkey/keystore.properties}"
# Fetch URLs of third-party public upstreams; their remote-tracking refs are excluded from the scan.
KUSI_GUARD_UPSTREAM_RE="${KUSI_GUARD_UPSTREAM_RE:-github\.com[:/](nightscout/AndroidAPS|blaqone/AAPS-autoISF|T-o-b-i-a-s/AndroidAPS)(\.git)?/?$}"
BIN_MINLEN=6   # shorter terms could match by chance inside compressed binary data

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

# Terms live in shell variables and pipes only, never in a file or a command argument. One per line, first character
# the class: d = deny list, k = keystore password.
terms=""
addterms() {
	[ -n "$1" ] || return 0
	terms="$terms${terms:+
}$1"
}
DENY_AWK='{ gsub(/^[ \t\r]+|[ \t\r]+$/, "") } $0 != "" && substr($0, 1, 1) != "#" && length($0) >= 3 { print "d" $0 }'
if [ -f "$KUSI_DENY_FILE" ]; then
	addterms "$(awk "$DENY_AWK" "$KUSI_DENY_FILE")"
else
	say "push guard: WARNING: deny list $KUSI_DENY_FILE is missing (make secrets-setup). Device serials are not checked;"
	say "            the key file, password/token and adb -s checks still run."
fi
if [ -f "$KUSI_WHATIF_DENY_FILE" ]; then
	addterms "$(awk "$DENY_AWK" "$KUSI_WHATIF_DENY_FILE")"
fi
if [ -r "$KUSI_KEYPROPS" ]; then
	addterms "$(awk '/^[ \t]*(storePassword|keyPassword)[ \t]*[=:]/ { v = $0; sub(/^[^=:]*[=:]/, "", v); gsub(/^[ \t\r]+|[ \t\r]+$/, "", v); if (length(v) >= 3) print "k" v }' "$KUSI_KEYPROPS")"
fi
# Plain terms of one class (d, k, or . for all) of at least $2 characters, one per line, for grep -F -f.
termlist() { [ -n "$terms" ] && printf '%s\n' "$terms" | awk -v c="$1" -v m="$2" '(c == "." || substr($0, 1, 1) == c) && length($0) > m { print substr($0, 2) }'; }
# Status 0 when stdin holds a term of the list $1, 1 when not, 2 on an error. An empty list matches nothing (an empty
# pattern, or with BSD grep an empty pattern file, would match everything).
grepterms() {
	[ -n "$1" ] || { cat >/dev/null; return 1; }
	grep -a -F -i -c -f <(printf '%s\n' "$1") >/dev/null
}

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

# Input: the terms (class char + term) up to a line "\004"; for an annotated tag "\001T <sha>", the tag text and
# "\003"; then git log: per commit "\001C <sha> <parents>", the message, "\003", the raw lines and the patch.
# Output: findings, "#BIN <commit> <blob> <path>" for every added binary blob, and "#SUMMARY <commits> <tags> <n>".
IFS= read -r -d '' AWKPROG <<'AWK' || true
function base(p,   i, parts) { i = split(p, parts, "/"); return parts[i] }
function hit(file, cls, ln,   key) {
	key = commit SUBSEP file SUBSEP cls
	if (!(key in seen)) {
		seen[key] = ln; cnt[key] = 0
		order[++norder] = key
	}
	cnt[key]++
}
function termhit(s, minlen,   ls, i) {   # the class label of the first term in s, or ""
	ls = tolower(s)
	for (i = 1; i <= nterms; i++) if (length(T[i]) >= minlen && index(ls, T[i])) return TL[i]
	return ""
}
function showpath(p,   d) {                 # never print a path that holds a term
	if (termhit(p, 3) == "") return p
	d = p; if (!sub(/\/[^\/]*$/, "", d) || termhit(d, 3) != "") d = ""
	return (d == "" ? "" : d "/") "<file name withheld>"
}
function keyfile(p,   b) {
	if (p in allowed) return 0
	b = tolower(base(p))
	if (b ~ /keystore\.properties/ || b == ".env" || b ~ /^\.env\./ || b == "google-services.json") return 1
	if (b == "devices.mk" || b == "local.mk" || b ~ /^id_(rsa|dsa|ecdsa|ed25519)$/) return 1
	if (b ~ /\.(jks|keystore|p12|pfx|pem|key|env)$/) return 1
	return 0
}
function configfile(p,   b) {
	b = tolower(base(p))
	return (b ~ /\.(properties|env|ya?ml|ini|cfg|conf|toml|mk|sh|bash|zsh)$/ || b ~ /^\.env/ || b == "makefile")
}
function docfile(p,   b) {
	b = tolower(base(p))
	return (b ~ /\.(md|markdown|txt|text|rst|adoc|asciidoc|html?|csv|log)$/ || b !~ /\./)
}
function placeholder(v,   lv) {
	if (length(v) < 6) return 1
	if (substr(v, 1, 1) ~ /[$<{%@\[(\\]/) return 1
	if (index(v, "${") || index(v, "$(") || index(v, "{{") || index(v, " ")) return 1
	lv = tolower(v)
	if (lv ~ /^(password|passwd|secret|token|apikey|api_key|keystore|serial|value|string|required|optional|true|false|null|none|empty|undefined|hidden|unset|changeit|changeme|change_me)$/) return 1
	if (lv ~ /example|placeholder|your|xxx|\*\*\*|\.\.\.|dummy|fake|sample|redacted|[<>]/) return 1
	if (v ~ /^[A-Z][A-Z0-9]*(_[A-Z0-9]+)+$/) return 1                   # ENV_VAR or CONSTANT_NAME
	if (v ~ /^[a-z_]+$/ && index(v, "_")) return 1                       # preference key name
	if (v ~ /^[A-Za-z_]+$/ && lv ~ /passw|secret|token|key/) return 1    # variable name like keyPassword
	if (v ~ /^[A-Za-z_]+(\.[A-Za-z_]+)+$/) return 1                      # property name like store.password
	return 0
}
function pwlit(t, file,   lt, m, rest, q, v, i, c) {
	lt = tolower(t)
	if (match(lt, /(store_?password|key_?password|passwd|password|pwd|secret|token|api_?key)["']?[ \t]*(:=|\?=|=|:)[ \t]*/)) {
		m = substr(lt, RSTART, RLENGTH)
		rest = substr(t, RSTART + RLENGTH)
		c = substr(rest, 1, 1)
		if (c == "=" || c == ">") return 0       # == or => is no assignment
		if (c == "\"" || c == "'") {
			q = c; rest = substr(rest, 2); i = index(rest, q)
			if (i == 0) return 0
			v = substr(rest, 1, i - 1)
		} else {
			# Unquoted values count in config and shell files, and after "=" in doc files (code blocks, command
			# lines); prose with a colon after the word does not. In code they are variables.
			if (!configfile(file) && !(docfile(file) && index(m, "="))) return 0
			v = rest; sub(/[ \t;,)#"'`].*$/, "", v)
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
function devlit(v) {
	sub(/[ \t"'`;)|&].*$/, "", v)
	if (v == "" || substr(v, 1, 1) ~ /[$<{%\\]/) return 0
	if (v !~ /[0-9]/) return 0                      # SERIAL, ip:port, DEVICE: placeholders
	if (v ~ /^(emulator-[0-9]+|localhost:[0-9]+|127\.0\.0\.1:[0-9]+)$/) return 0
	return 1
}
function adblit(t,   lt) {
	lt = tolower(t)
	if (match(lt, /(^|[^a-z0-9_])adb[)}"']?([ \t]+-[a-z]+([ \t]+[^- \t][^ \t]*)?)*[ \t]+-s[ \t]+["']?/) && devlit(substr(t, RSTART + RLENGTH))) return 1
	if (match(lt, /android_serial[ \t]*[:?]?=[ \t]*["']?/) && devlit(substr(t, RSTART + RLENGTH))) return 1
	return 0
}
function msgline(s,   cls) {
	cls = termhit(s, 3); if (cls != "") hit(msgwhere, cls, 0)
	if (adblit(s)) hit(msgwhere, "adb -s with a literal device id", 0)
}
BEGIN {
	interms = 1; nterms = 0
	na = split(ENVIRON["KUSI_GUARD_ALLOW"], A, "\n"); for (k = 1; k <= na; k++) allowed[A[k]] = 1
	ncommits = 0; ntags = 0; inmsg = 0; inhunk = 0; curfile = ""; np = 1
}
interms {
	if ($0 == "\004") { interms = 0; next }
	if (length($0) < 4) next
	T[++nterms] = tolower(substr($0, 2)); TL[nterms] = (substr($0, 1, 1) == "k" ? "keystore password" : "deny-list term")
	next
}
substr($0, 1, 3) == "\001T " {
	commit = $2; ntags++; inmsg = 1; inhunk = 0; curfile = ""; msgwhere = "(tag message)"
	next
}
substr($0, 1, 3) == "\001C " {
	commit = $2; np = NF - 2; if (np < 1) np = 1
	ncommits++; inmsg = 1; inhunk = 0; curfile = ""; msgwhere = "(commit message)"
	next
}
inmsg {
	if ($0 == "\003") { inmsg = 0; next }
	msgline($0)
	next
}
/^:/ {
	inhunk = 0
	p = $0; sub(/^[^\t]*\t/, "", p); sub(/\t.*$/, "", p)
	st = $0; sub(/\t.*$/, "", st); n = split(st, S, " "); st = S[n]
	if (st ~ /^D+$/) next
	if (keyfile(p)) hit(p, "key or secret file", 0)
	cls = termhit(p, 3); if (cls != "") hit(p, cls " (file name)", 0)
	next
}
/^diff --(git|cc|combined) / {
	inhunk = 0; curfile = ""; isha = ""
	if ($0 ~ /^diff --git a\//) dpath = substr($0, 14, (length($0) - 16) / 2)   # diff --git a/<p> b/<p>
	else if ($0 ~ /^diff --git /) dpath = substr($0, 12)
	else { dpath = $0; sub(/^diff --(cc|combined) /, "", dpath); curfile = dpath }
	next
}
!inhunk && /^index / { isha = $2; sub(/^.*\.\./, "", isha); next }
!inhunk && /^Binary files / {
	if (isha != "" && isha !~ /^0+$/) print "#BIN " substr(commit, 1, 10) " " isha " " showpath(dpath)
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
		cls = termhit(t, 3); if (cls != "") hit(curfile, cls, ln)
		if (pwlit(t, curfile)) hit(curfile, "password or token literal", ln)
		if (adblit(t)) hit(curfile, "adb -s with a literal device id", ln)
	}
	ln++
	next
}
END {
	for (k = 1; k <= norder; k++) {
		split(order[k], P, SUBSEP)
		where = showpath(P[2])
		if (seen[order[k]] > 0) where = where ":" seen[order[k]]
		extra = cnt[order[k]] > 1 ? " (" cnt[order[k]] " lines)" : ""
		printf "  %s  %s: %s%s\n", substr(P[1], 1, 10), where, P[3], extra
	}
	printf "#SUMMARY %d %d %d\n", ncommits, ntags, norder
}
AWK

all_terms=$(termlist . 0)
bin_d=$(termlist d $BIN_MINLEN)
bin_k=$(termlist k $BIN_MINLEN)

total=0
refused=0
while read -r lref lsha rref rsha; do
	[ -n "${lref:-}" ] || continue
	[ "$lsha" = "$ZERO" ] && continue   # deleting a remote ref publishes nothing
	disp="$rref"
	refhit=0
	if printf '%s\n%s\n' "$lref" "$rref" | grepterms "$all_terms"; then
		disp="<ref name withheld>"; refhit=1
	fi
	notargs="$exclude"
	if [ "$rsha" != "$ZERO" ] && git cat-file -e "$rsha^{commit}" 2>/dev/null; then
		notargs="$notargs $rsha"
	fi
	tags=0; tagtext=""
	if [ "$(git cat-file -t "$lsha" 2>/dev/null)" = tag ]; then
		tags=1; tagtext=$(git cat-file tag "$lsha") || tagtext=""   # unread: the tag count below refuses the push
	fi
	# shellcheck disable=SC2086
	n=$(git rev-list --count "$lsha" --not $notargs)
	if [ "$n" = 0 ] && [ "$tags" = 0 ] && [ "$refhit" = 0 ]; then
		say "push guard: $disp: no new commits"
		continue
	fi
	# shellcheck disable=SC2086
	out=$(
		{
			printf '%s\n\004\n' "$terms"
			[ -n "$tagtext" ] && printf '\001T %s\n%s\n\003\n' "$lsha" "$tagtext"
			if [ "$n" != 0 ]; then
				git -c core.quotepath=off -c log.showsignature=false --no-pager log --no-color --no-ext-diff --no-textconv \
					--no-renames --raw -p --cc --unified=0 --full-index --src-prefix=a/ --dst-prefix=b/ \
					--format='%x01C %H %P%n%B%n%x03' "$lsha" --not $notargs
			fi
		} | tr -d '\000' | KUSI_GUARD_ALLOW="$ALLOW_FILES" awk "$AWKPROG"
	)
	st=$?
	findings=$(printf '%s\n' "$out" | grep -v -e '^#SUMMARY' -e '^#BIN ' || true)
	summary=$(printf '%s\n' "$out" | sed -n 's/^#SUMMARY //p')
	sc=${summary%% *}; rest=${summary#* }; stg=${rest%% *}; nf=${summary##* }
	# Fail closed: a git or awk error, or fewer commits or tags read than counted, refuses the push.
	if [ "$st" != 0 ] || [ -z "$summary" ] || [ "$sc" != "$n" ] || [ "$stg" != "$tags" ]; then
		refused=1
		say "push guard: $disp: the scan failed (status $st, ${sc:-0} of $n commits, ${stg:-0} of $tags tags read). Refused."
		continue
	fi
	# Added binary files (and UTF-16 text): their whole contents, NUL bytes removed so that UTF-16 matches too.
	bins=$(printf '%s\n' "$out" | sed -n 's/^#BIN //p' | sort -u -k2,2)
	nb=0
	if [ -n "$bins" ]; then
		while read -r bc bsha bpath; do
			[ -n "${bsha:-}" ] || continue
			nb=$((nb + 1))
			for cls in d k; do
				if [ "$cls" = d ]; then list="$bin_d"; label="deny-list term"; else list="$bin_k"; label="keystore password"; fi
				[ -n "$list" ] || continue
				git cat-file blob "$bsha" 2>/dev/null | tr -d '\000' | grepterms "$list"
				ps=("${PIPESTATUS[@]}")
				if [ "${ps[0]}" != 0 ] || [ "${ps[1]}" != 0 ] || [ "${ps[2]}" -gt 1 ]; then
					findings="$findings
  $bc  $bpath: binary file not readable, scan failed"
					nf=$((nf + 1))
				elif [ "${ps[2]}" = 0 ]; then
					findings="$findings
  $bc  $bpath: $label (binary content)"
					nf=$((nf + 1))
				fi
			done
		done <<EOF
$bins
EOF
	fi
	if [ "$refhit" = 1 ]; then
		findings="$findings
  (ref name)  $disp: deny-list term or keystore password"
		nf=$((nf + 1))
	fi
	findings=$(printf '%s\n' "$findings" | sed '/^$/d')
	total=$((total + nf))
	what="$n commits"
	[ "$tags" = 1 ] && what="$what and a tag message"
	[ "$nb" -gt 0 ] && what="$what ($nb binary files)"
	if [ "$nf" -gt 0 ]; then
		refused=1
		say "push guard: $disp: $what scanned, $nf findings:"
		say "$findings"
	else
		say "push guard: $disp: $what scanned, clean"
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
