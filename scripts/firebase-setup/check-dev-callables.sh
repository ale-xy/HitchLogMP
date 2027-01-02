#!/usr/bin/env bash
# Run after building functions. A malformed callable request must be rejected by
# the Firebase SDK before the business handler runs, even for public handlers.
set -euo pipefail
cd "$(dirname "$0")/../.."
source scripts/firebase-setup/env/dev.conf
[[ "$PROJECT_ID" == hitchlogmp-dev ]] || exit 1
callables=$(node -e '
  const functions = require("./functions");
  for (const [name, fn] of Object.entries(functions)) {
    if (fn.__endpoint?.callableTrigger) console.log(name);
  }
')
[[ -n "$callables" ]] || { echo "No callable functions found" >&2; exit 1; }
body=$(mktemp)
trap 'rm -f "$body"' EXIT
failed=0
for name in $callables; do
  url="https://$FUNCTIONS_REGION-$PROJECT_ID.cloudfunctions.net/$name"
  for attempt in 1 2 3 4 5; do
    code=$(curl --silent --show-error --max-time 20 --output "$body" --write-out '%{http_code}' \
      --header 'Content-Type: application/json' --data '{}' "$url") || code=000
    if [[ "$code" == 400 ]] && jq -e '.error.status == "INVALID_ARGUMENT"' "$body" >/dev/null; then
      echo "$name reached the callable endpoint"
      continue 2
    fi
    if [[ "$attempt" != 5 ]]; then sleep 5; fi
  done
  echo "$name returned HTTP $code instead of the Firebase INVALID_ARGUMENT response. Check Cloud Run invoker access and function logs." >&2
  failed=1
done
exit "$failed"
