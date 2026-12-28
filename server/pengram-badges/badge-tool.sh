#!/usr/bin/env bash
# Pengram Badges: выдача бейджей одной командой на самом сервере.
# Токен читается из /opt/pengram-badges/admin.token — вводить ничего не нужно.
#
#   pengram-badge grant  <userId> <badgeId> [badgeId...]   добавить к имеющимся
#   pengram-badge set    <userId> <badgeId> [badgeId...]   заменить список
#   pengram-badge revoke <userId>                          снять все бейджи
#   pengram-badge show   <userId>                          что у пользователя
#   pengram-badge list                                     весь список
#   pengram-badge def    <badgeId> <icon> <#RRGGBB> <#RRGGBB>  новое определение
#   pengram-badge deftext <badgeId> <TEXT> <#RRGGBB> [#RRGGBB] текстовый бейдж
#   pengram-badge title  <userId> <текст|-> [#RRGGBB] [#RRGGBB] титул у имени
#   pengram-badge verified <userId> on|off                 verified-печать
#   pengram-badge drop-def <badgeId>                       удалить определение
#
# Иконки: spark gem shield crown bolt
set -euo pipefail

PORT="${BADGES_PORT:-18080}"
BASE="http://127.0.0.1:$PORT"
TOKEN_FILE="${BADGES_TOKEN_FILE:-/opt/pengram-badges/admin.token}"
TOKEN="${BADGES_ADMIN_TOKEN:-}"
[ -n "$TOKEN" ] || TOKEN="$(cat "$TOKEN_FILE" 2>/dev/null || true)"
[ -n "$TOKEN" ] || { echo "токен не найден: $TOKEN_FILE" >&2; exit 1; }

api() { curl -fsS -H "X-Admin-Token: $TOKEN" "$@"; }
pub() { curl -fsS "$@"; }

current_badges() {
  local uid="$1"
  pub "$BASE/api/v1/profiles/$uid" 2>/dev/null \
    | python3 -c 'import json,sys; print("\n".join(json.load(sys.stdin).get("badges", [])))' 2>/dev/null || true
}

cmd="${1:-}"
case "$cmd" in
  grant|set)
    uid="${2:?нужен userId}"
    shift 2
    [ "$#" -ge 1 ] || { echo "нужен хотя бы один badgeId" >&2; exit 1; }
    if [ "$cmd" = grant ]; then
      merged="$( { current_badges "$uid"; printf '%s\n' "$@"; } | awk '!seen[$0]++' )"
    else
      merged="$(printf '%s\n' "$@")"
    fi
    json="$(printf '%s\n' "$merged" | python3 -c 'import json,sys; print(json.dumps({"badges": [l.strip() for l in sys.stdin if l.strip()]}))')"
    echo "userId=$uid badges=$(echo "$json" | python3 -c 'import json,sys; print(" ".join(json.load(sys.stdin)["badges"]))' 2>/dev/null || echo "$json")"
    api -X PUT -d "$json" "$BASE/admin/profiles/$uid"
    echo
    ;;
  revoke)
    uid="${2:?нужен userId}"
    api -X DELETE "$BASE/admin/profiles/$uid"
    echo
    ;;
  show)
    uid="${2:?нужен userId}"
    pub "$BASE/api/v1/profiles/$uid" || echo "у пользователя $uid бейджей нет"
    echo
    ;;
  list)
    pub "$BASE/api/v1/profiles" | python3 -m json.tool
    ;;
  def)
    bid="${2:?нужен badgeId}"; icon="${3:?нужна иконка}"; c1="${4:?нужен #RRGGBB}"; c2="${5:-$c1}"
    api -X PUT -d "{\"icon\":\"$icon\",\"color\":\"$c1\",\"color2\":\"$c2\"}" "$BASE/admin/badges/$bid"
    echo
    ;;
  deftext)
    bid="${2:?нужен badgeId}"; text="${3:?нужна подпись}"; c1="${4:-#7C5CFF}"; c2="${5:-$c1}"
    json="$(python3 -c 'import json,sys; print(json.dumps({"type":"text","text":sys.argv[1],"color":sys.argv[2],"color2":sys.argv[3]}))' "$text" "$c1" "$c2")"
    api -X PUT -d "$json" "$BASE/admin/badges/$bid"
    echo
    ;;
  title)
    uid="${2:?нужен userId}"; text="${3:?нужен текст титула или - для сброса}"; c1="${4:-}"; c2="${5:-}"
    [ "$text" = "-" ] && text=""
    badges_json="$(current_badges "$uid" | python3 -c 'import json,sys; print(json.dumps([l.strip() for l in sys.stdin if l.strip()]))')"
    json="$(python3 -c 'import json,sys; d={"badges":json.loads(sys.argv[1]),"title":sys.argv[2]}; d.update({"titleColor":sys.argv[3]} if sys.argv[3] else {}); d.update({"titleColor2":sys.argv[4]} if sys.argv[4] else {}); print(json.dumps(d))' "$badges_json" "$text" "$c1" "$c2")"
    api -X PUT -d "$json" "$BASE/admin/profiles/$uid"
    echo
    ;;
  verified)
    uid="${2:?нужен userId}"; state="${3:?нужно on или off}"
    badges_json="$(current_badges "$uid" | python3 -c 'import json,sys; print(json.dumps([l.strip() for l in sys.stdin if l.strip()]))')"
    json="$(python3 -c 'import json,sys; print(json.dumps({"badges":json.loads(sys.argv[1]),"verified":sys.argv[2]=="on"}))' "$badges_json" "$state")"
    api -X PUT -d "$json" "$BASE/admin/profiles/$uid"
    echo
    ;;
  drop-def)
    bid="${2:?нужен badgeId}"
    api -X DELETE "$BASE/admin/badges/$bid"
    echo
    ;;
  *)
    echo "использование: pengram-badge grant|set|revoke|show|list|def|deftext|title|verified|drop-def ..." >&2
    exit 1
    ;;
esac
