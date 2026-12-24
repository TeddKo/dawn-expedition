#!/bin/sh
# Claude Code 상태줄 입력에서 한도 숫자만 저장하고, 기존 상태줄 명령을 그대로 실행한다.
# 사용법: statusline_bridge.sh <저장 파일> [기존 명령...]
target=$1
shift
input=$(cat; printf x)
input=${input%x}

limit() {
    object=$(printf '%s' "$input" | tr -d '\n\r' | grep -oE "\"$1\"[[:space:]]*:[[:space:]]*\{[^{}]*\}" | head -n 1)
    used=$(printf '%s' "$object" | grep -oE '"used_percentage"[[:space:]]*:[[:space:]]*[0-9.]+' | grep -oE '[0-9.]+$')
    resets=$(printf '%s' "$object" | grep -oE '"resets_at"[[:space:]]*:[[:space:]]*[0-9]+' | grep -oE '[0-9]+$')
    [ -n "$used" ] && [ -n "$resets" ] &&
        printf ', "%s": {"used_percentage": %s, "resets_at": %s}' "$1" "$used" "$resets"
}

limits=$(limit five_hour; limit seven_day)
if [ -n "$limits" ]; then
    temp=$target.$$
    {
        printf '{"at": %s%s}\n' "$(date +%s)" "$limits" >"$temp" && mv -f "$temp" "$target" || rm -f "$temp"
    } 2>/dev/null
fi

[ $# -eq 0 ] && exit 0
printf '%s' "$input" | "$@"
