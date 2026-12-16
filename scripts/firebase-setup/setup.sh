#!/usr/bin/env bash
# Repeatable setup of a HitchlogMP Firebase / Google Cloud project (prod or dev).
#
#   scripts/firebase-setup/setup.sh --env prod --check          # read only, report
#   scripts/firebase-setup/setup.sh --env dev  --apply          # create / fix, asks per section
#   scripts/firebase-setup/setup.sh --env dev  --apply --only project,firebase
#
# Options:
#   --env prod|dev        which env/<name>.conf to use (required)
#   --check               read only (default)
#   --apply               fix what --check reports as MISSING / DIFFERS (asks before each section)
#   --yes                 with --apply: do not ask
#   --only a,b,c          run only these sections (see SECTIONS below)
#   --adc                 use Application Default Credentials for gcloud and REST calls
#                         (when `gcloud auth login` was not done but `gcloud auth application-default login` was)
#
# Environment variables (not stored in the repo):
#   BILLING_ACCOUNT_ID    billing account to link (needed only by --apply of "billing"; budget uses the
#                         account the project is linked to)
#   ORGANIZER_UID         Firebase Auth uid of the first organizer (section "organizer"; skipped if empty)
#
# Report statuses: OK, MISSING, DIFFERS, ERROR (could not check), INFO, WARN, SKIP, MANUAL.
# Exit code: 0 all OK, 1 something MISSING/DIFFERS, 2 some checks failed with ERROR, 64 bad usage.
#
# Works with macOS bash 3.2. Needs gcloud, firebase, jq, curl.

set -uo pipefail
set -f # no globbing: lists contain patterns like https://site.web.app/*
# gcloud must never wait for an answer (it would hang the script); our own confirm() asks.
export CLOUDSDK_CORE_DISABLE_PROMPTS=1

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "$SCRIPT_DIR/../.." && pwd)"

SECTIONS="project firebase billing apis pubsub budget killswitch artifacts invoker ci firestore rules indexes storage hosting webapp auth apikey organizer"

# APIs every environment needs (same list for prod and dev). See README for why each is here.
REQUIRED_APIS="
serviceusage.googleapis.com
cloudresourcemanager.googleapis.com
firebase.googleapis.com
cloudbilling.googleapis.com
billingbudgets.googleapis.com
pubsub.googleapis.com
firestore.googleapis.com
firebaserules.googleapis.com
identitytoolkit.googleapis.com
securetoken.googleapis.com
firebasehosting.googleapis.com
storage.googleapis.com
firebasestorage.googleapis.com
apikeys.googleapis.com
cloudfunctions.googleapis.com
run.googleapis.com
cloudbuild.googleapis.com
artifactregistry.googleapis.com
eventarc.googleapis.com
cloudscheduler.googleapis.com
cloudtasks.googleapis.com
iam.googleapis.com
"

BUDGET_PUBLISHER="serviceAccount:billing-budget-alert@system.gserviceaccount.com"

# Roles of the kill switch service account on the project (section killswitch):
#   billing.projectManager — unlink the billing account (resourcemanager.projects.deleteBillingAssignment);
#   browser — read the project's billing info (resourcemanager.projects.get) to stay idempotent.
# No role on the billing account itself is needed to unlink a project.
KILL_SWITCH_ROLES="roles/billing.projectManager roles/browser"
# Artifact Registry repository where Cloud Functions (2nd gen) keep their images, and the id of the
# cleanup policy that `firebase functions:artifacts:setpolicy` creates.
GCF_REPO=gcf-artifacts
GCF_CLEANUP_POLICY=firebase-functions-cleanup
# Cloud Run service of billingKillSwitch (function name, lower case)
KILL_SWITCH_SERVICE=billingkillswitch

MODE=check
ENV_NAME=""
ONLY=""
USE_ADC=0
ASSUME_YES=0

usage() { sed -n '2,25p' "$0" | sed 's/^# \{0,1\}//'; }

while [ $# -gt 0 ]; do
  case "$1" in
    --env) ENV_NAME="${2:-}"; shift 2 ;;
    --env=*) ENV_NAME="${1#--env=}"; shift ;;
    --check) MODE=check; shift ;;
    --apply) MODE=apply; shift ;;
    --yes|-y) ASSUME_YES=1; shift ;;
    --only) ONLY="${2:-}"; shift 2 ;;
    --only=*) ONLY="${1#--only=}"; shift ;;
    --adc) USE_ADC=1; shift ;;
    -h|--help) usage; exit 0 ;;
    *) echo "Unknown option: $1" >&2; usage >&2; exit 64 ;;
  esac
done

if [ -z "$ENV_NAME" ] || [ ! -f "$SCRIPT_DIR/env/$ENV_NAME.conf" ]; then
  echo "Specify --env prod|dev (file $SCRIPT_DIR/env/<env>.conf)" >&2
  exit 64
fi
# shellcheck source=/dev/null
. "$SCRIPT_DIR/env/$ENV_NAME.conf"

BILLING_ACCOUNT_ID="${BILLING_ACCOUNT_ID:-}"
ORGANIZER_UID="${ORGANIZER_UID:-}"
# Cloud Functions (task 1.7); defaults for env files written before it.
FUNCTIONS_REGION="${FUNCTIONS_REGION:-europe-west1}"
KILL_SWITCH_SA="${KILL_SWITCH_SA:-billing-kill-switch}"
ARTIFACT_CLEANUP_DAYS="${ARTIFACT_CLEANUP_DAYS:-1}"

for tool in gcloud firebase jq curl; do
  if ! command -v "$tool" >/dev/null 2>&1; then
    echo "Required tool not found: $tool" >&2
    exit 64
  fi
done

TMP_DIR="$(mktemp -d)"
chmod 700 "$TMP_DIR"
trap 'rm -rf "$TMP_DIR"' EXIT

# ---------------------------------------------------------------------------
# Reporting

N_OK=0; N_MISSING=0; N_DIFFERS=0; N_ERROR=0
report() { # STATUS SECTION MESSAGE
  local status="$1" section="$2"; shift 2
  printf '%-8s %-10s %s\n' "$status" "$section" "$*"
  case "$status" in
    OK) N_OK=$((N_OK + 1)) ;;
    MISSING) N_MISSING=$((N_MISSING + 1)) ;;
    DIFFERS) N_DIFFERS=$((N_DIFFERS + 1)) ;;
    ERROR) N_ERROR=$((N_ERROR + 1)) ;;
  esac
}
detail() { printf '%-8s %-10s   %s\n' "" "" "$*"; }

mask() { # keep first 2 and last 4 characters
  local s="$1" n=${#1}
  if [ "$n" -le 8 ]; then echo "****"; else echo "${s:0:2}…${s:$((n - 4))}"; fi
}

# Words of $1 that are not in $2
words_minus() {
  local w out=""
  for w in $1; do
    case " $2 " in *" $w "*) ;; *) out="$out $w" ;; esac
  done
  echo "${out# }"
}

# Like words_minus, for HTTP referrers: a referrer without a scheme ("site.web.app/*")
# matches both http and https, so it covers a required "https://site.web.app/*".
referrers_minus() {
  local w a found out=""
  for w in $1; do
    found=0
    for a in $2; do
      if [ "$a" = "$w" ] || [ "$a" = "${w#*://}" ]; then found=1; break; fi
    done
    [ "$found" -eq 1 ] || out="$out $w"
  done
  echo "${out# }"
}

run() { # echo and run a command that changes something; billing account and organizer uid are masked
  local line="$*" v
  for v in "${LINKED_BILLING_ACCOUNT:-}" "${BILLING_ACCOUNT_ID:-}" "${ORGANIZER_UID:-}"; do
    [ -n "$v" ] && line="${line//$v/$(mask "$v")}"
  done
  printf '  + %s\n' "$line"
  "$@"
}

confirm() {
  [ "$ASSUME_YES" -eq 1 ] && return 0
  local answer
  printf '  ? %s [y/N] ' "$1"
  read -r answer </dev/tty || return 1
  case "$answer" in y|Y|yes|YES) return 0 ;; *) return 1 ;; esac
}

# ---------------------------------------------------------------------------
# Credentials

GCLOUD_OK=0
FIREBASE_OK=0
AUTH_HEADER_FILE="$TMP_DIR/auth-header"
AUTH_NOTE=""

setup_credentials() {
  local token=""
  if [ "$USE_ADC" -eq 1 ]; then
    if token="$(gcloud auth application-default print-access-token 2>/dev/null)" && [ -n "$token" ]; then
      printf '%s' "$token" >"$TMP_DIR/access-token"
      chmod 600 "$TMP_DIR/access-token"
      export CLOUDSDK_AUTH_ACCESS_TOKEN_FILE="$TMP_DIR/access-token"
      AUTH_NOTE="Application Default Credentials (--adc)"
    else
      AUTH_NOTE="--adc: no Application Default Credentials (run: gcloud auth application-default login)"
    fi
  else
    if [ -n "$(gcloud auth list --filter=status:ACTIVE --format='value(account)' 2>/dev/null)" ]; then
      token="$(gcloud auth print-access-token 2>/dev/null || true)"
      AUTH_NOTE="gcloud account $(gcloud auth list --filter=status:ACTIVE --format='value(account)' 2>/dev/null)"
    else
      AUTH_NOTE="gcloud is not logged in (run: gcloud auth login, or use --adc)"
    fi
  fi
  if [ -n "$token" ]; then
    GCLOUD_OK=1
    printf 'Authorization: Bearer %s\n' "$token" >"$AUTH_HEADER_FILE"
    chmod 600 "$AUTH_HEADER_FILE"
  fi
  unset token
  if firebase projects:list --json >/dev/null 2>&1; then FIREBASE_OK=1; fi
}

# REST call. Sets API_CODE and API_BODY. Usage: api METHOD URL [JSON_BODY]
API_CODE=""; API_BODY=""
api() {
  local method="$1" url="$2" data="${3:-}" out="$TMP_DIR/api-body"
  : >"$out"
  if [ -n "$data" ]; then
    API_CODE="$(curl -sS -o "$out" -w '%{http_code}' -X "$method" -H @"$AUTH_HEADER_FILE" \
      -H "x-goog-user-project: $PROJECT_ID" -H 'Content-Type: application/json' --data "$data" "$url" 2>/dev/null)"
  else
    API_CODE="$(curl -sS -o "$out" -w '%{http_code}' -X "$method" -H @"$AUTH_HEADER_FILE" \
      -H "x-goog-user-project: $PROJECT_ID" "$url" 2>/dev/null)"
  fi
  API_BODY="$(cat "$out")"
}
api_error() { echo "$API_BODY" | jq -r '.error.message // empty' 2>/dev/null | head -1; }

need_gcloud() { # SECTION
  if [ "$GCLOUD_OK" -ne 1 ]; then report ERROR "$1" "not checked: $AUTH_NOTE"; return 1; fi
}
need_firebase() {
  if [ "$FIREBASE_OK" -ne 1 ]; then report ERROR "$1" "not checked: firebase CLI is not logged in (run: firebase login)"; return 1; fi
}
need_project() {
  # Without gcloud we cannot tell whether the project exists; let firebase-CLI sections try anyway.
  [ "$GCLOUD_OK" -ne 1 ] && return 0
  if [ "$PROJECT_EXISTS" -ne 1 ]; then report SKIP "$1" "project $PROJECT_ID is not available"; return 1; fi
}

first_line() { echo "$1" | grep -v '^[[:space:]]*$' | head -1; }

# ---------------------------------------------------------------------------
# Sections. check_X prints the report and sets STATE (OK|MISSING|DIFFERS|ERROR|SKIP|MANUAL).
# apply_X fixes it; it is called only with --apply and only when STATE is MISSING or DIFFERS.

PROJECT_EXISTS=0
PROJECT_NUMBER=""
LINKED_BILLING_ACCOUNT=""
STATE=""

check_project() {
  need_gcloud project || { STATE=ERROR; return; }
  local json err
  if json="$(gcloud projects describe "$PROJECT_ID" --format=json 2>"$TMP_DIR/err")"; then
    PROJECT_NUMBER="$(echo "$json" | jq -r '.projectNumber')"
    local lifecycle; lifecycle="$(echo "$json" | jq -r '.lifecycleState')"
    if [ "$lifecycle" = "ACTIVE" ]; then
      PROJECT_EXISTS=1
      report OK project "$PROJECT_ID (number $PROJECT_NUMBER, \"$(echo "$json" | jq -r '.name')\")"
      STATE=OK
    else
      report DIFFERS project "$PROJECT_ID lifecycleState=$lifecycle (expected ACTIVE)"
      STATE=MANUAL
    fi
  else
    err="$(first_line "$(cat "$TMP_DIR/err")")"
    report MISSING project "$PROJECT_ID not found or no access: $err"
    STATE=MISSING
  fi
}
apply_project() {
  run gcloud projects create "$PROJECT_ID" --name="$PROJECT_NAME"
}

check_firebase() {
  need_project firebase || { STATE=SKIP; return; }
  need_gcloud firebase || { STATE=ERROR; return; }
  api GET "https://firebase.googleapis.com/v1beta1/projects/$PROJECT_ID"
  case "$API_CODE" in
    200) report OK firebase "Firebase is enabled (display name \"$(echo "$API_BODY" | jq -r '.displayName')\")"; STATE=OK ;;
    403|404) report MISSING firebase "Firebase is not added to the project ($API_CODE: $(api_error))"; STATE=MISSING ;;
    *) report ERROR firebase "HTTP $API_CODE: $(api_error)"; STATE=ERROR ;;
  esac
}
apply_firebase() {
  run firebase projects:addfirebase "$PROJECT_ID"
}

check_billing() {
  need_project billing || { STATE=SKIP; return; }
  need_gcloud billing || { STATE=ERROR; return; }
  local json
  if ! json="$(gcloud billing projects describe "$PROJECT_ID" --format=json 2>"$TMP_DIR/err")"; then
    report ERROR billing "$(first_line "$(cat "$TMP_DIR/err")")"; STATE=ERROR; return
  fi
  local enabled account
  enabled="$(echo "$json" | jq -r '.billingEnabled')"
  account="$(echo "$json" | jq -r '.billingAccountName // ""' | sed 's#^billingAccounts/##')"
  LINKED_BILLING_ACCOUNT="$account"
  if [ "$enabled" != "true" ]; then
    report MISSING billing "billing is not enabled (Blaze plan needs a linked billing account)"; STATE=MISSING
  elif [ -n "$BILLING_ACCOUNT_ID" ] && [ "$account" != "$BILLING_ACCOUNT_ID" ]; then
    report DIFFERS billing "linked to $(mask "$account"), BILLING_ACCOUNT_ID is $(mask "$BILLING_ACCOUNT_ID")"; STATE=DIFFERS
  else
    report OK billing "billing enabled (Blaze), account $(mask "$account")"; STATE=OK
  fi
}
apply_billing() {
  if [ -z "$BILLING_ACCOUNT_ID" ]; then
    echo "  BILLING_ACCOUNT_ID is not set; run: BILLING_ACCOUNT_ID=XXXXXX-XXXXXX-XXXXXX $0 --env $ENV_NAME --apply --only billing"
    return 1
  fi
  run gcloud billing projects link "$PROJECT_ID" --billing-account="$BILLING_ACCOUNT_ID"
}

MISSING_APIS=""
check_apis() {
  need_project apis || { STATE=SKIP; return; }
  need_gcloud apis || { STATE=ERROR; return; }
  local enabled
  if ! enabled="$(gcloud services list --enabled --project "$PROJECT_ID" --format='value(config.name)' 2>"$TMP_DIR/err")"; then
    report ERROR apis "$(first_line "$(cat "$TMP_DIR/err")")"; STATE=ERROR; return
  fi
  enabled="$(echo $enabled)"
  MISSING_APIS="$(words_minus "$(echo $REQUIRED_APIS)" "$enabled")"
  if [ -z "$MISSING_APIS" ]; then
    report OK apis "all $(echo $REQUIRED_APIS | wc -w | tr -d ' ') required APIs are enabled"; STATE=OK
  else
    report MISSING apis "not enabled: $MISSING_APIS"; STATE=MISSING
  fi
}
apply_apis() {
  # shellcheck disable=SC2086
  run gcloud services enable $MISSING_APIS --project "$PROJECT_ID"
}

TOPIC_EXISTS=0
check_pubsub() {
  need_project pubsub || { STATE=SKIP; return; }
  need_gcloud pubsub || { STATE=ERROR; return; }
  TOPIC_EXISTS=0
  if ! gcloud pubsub topics describe "$BILLING_TOPIC" --project "$PROJECT_ID" --format=json >/dev/null 2>"$TMP_DIR/err"; then
    if grep -qi 'not.found\|NOT_FOUND' "$TMP_DIR/err"; then
      report MISSING pubsub "topic $BILLING_TOPIC does not exist"; STATE=MISSING
    else
      report ERROR pubsub "$(first_line "$(cat "$TMP_DIR/err")")"; STATE=ERROR
    fi
    return
  fi
  TOPIC_EXISTS=1
  local members
  members="$(gcloud pubsub topics get-iam-policy "$BILLING_TOPIC" --project "$PROJECT_ID" --format=json 2>/dev/null \
    | jq -r '.bindings[]? | select(.role=="roles/pubsub.publisher") | .members[]')"
  if echo "$members" | grep -qx "$BUDGET_PUBLISHER"; then
    report OK pubsub "topic $BILLING_TOPIC exists, budget service account can publish"; STATE=OK
  else
    report DIFFERS pubsub "topic $BILLING_TOPIC exists, but ${BUDGET_PUBLISHER#serviceAccount:} has no roles/pubsub.publisher on it"
    STATE=DIFFERS
  fi
}
apply_pubsub() {
  if [ "$TOPIC_EXISTS" -ne 1 ]; then
    run gcloud pubsub topics create "$BILLING_TOPIC" --project "$PROJECT_ID" || return 1
  fi
  run gcloud pubsub topics add-iam-policy-binding "$BILLING_TOPIC" --project "$PROJECT_ID" \
    --member="$BUDGET_PUBLISHER" --role=roles/pubsub.publisher --format=none
}

BUDGET_NAME=""
budget_account() {
  # The billing section may not have run (--only budget): read the linked account here.
  if [ -z "$LINKED_BILLING_ACCOUNT" ]; then
    LINKED_BILLING_ACCOUNT="$(gcloud billing projects describe "$PROJECT_ID" --format='value(billingAccountName)' 2>/dev/null | sed 's#^billingAccounts/##')"
  fi
  if [ -n "$LINKED_BILLING_ACCOUNT" ]; then echo "$LINKED_BILLING_ACCOUNT"; else echo "$BILLING_ACCOUNT_ID"; fi
}
normalize_thresholds() { echo "$1" | jq -R -r 'split(" ") | map(select(length > 0) | tonumber + 0) | sort | map(tostring) | join(" ")'; }
check_budget() {
  need_project budget || { STATE=SKIP; return; }
  need_gcloud budget || { STATE=ERROR; return; }
  local account; account="$(budget_account)"
  if [ -z "$account" ]; then
    report ERROR budget "no billing account: project is not linked and BILLING_ACCOUNT_ID is not set"; STATE=ERROR; return
  fi
  local json
  if ! json="$(gcloud billing budgets list --billing-account="$account" --billing-project="$PROJECT_ID" --format=json 2>"$TMP_DIR/err")"; then
    report ERROR budget "$(first_line "$(cat "$TMP_DIR/err")")"; STATE=ERROR; return
  fi
  local mine
  mine="$(echo "$json" | jq -c --arg p "projects/$PROJECT_NUMBER" --arg n "$BUDGET_DISPLAY_NAME" \
    '[.[] | select(((.budgetFilter.projects // []) | index($p)) or .displayName == $n)]')"
  local count; count="$(echo "$mine" | jq 'length')"
  if [ "$count" -eq 0 ]; then
    report MISSING budget "no budget for projects/$PROJECT_NUMBER in billing account $(mask "$account")"; STATE=MISSING; BUDGET_NAME=""; return
  fi
  [ "$count" -gt 1 ] && report INFO budget "$count budgets match this project, checking the first one"
  local b; b="$(echo "$mine" | jq -c '.[0]')"
  BUDGET_NAME="$(echo "$b" | jq -r '.name')"
  local units currency thresholds topic projects problems=""
  units="$(echo "$b" | jq -r '.amount.specifiedAmount.units // "?"')"
  currency="$(echo "$b" | jq -r '.amount.specifiedAmount.currencyCode // "?"')"
  thresholds="$(echo "$b" | jq -r '[.thresholdRules[]?.thresholdPercent + 0] | sort | map(tostring) | join(" ")')"
  topic="$(echo "$b" | jq -r '.notificationsRule.pubsubTopic // ""')"
  projects="$(echo "$b" | jq -r '(.budgetFilter.projects // []) | join(",")')"
  [ "$units $currency" != "$BUDGET_AMOUNT $BUDGET_CURRENCY" ] && problems="$problems; amount $units $currency (expected $BUDGET_AMOUNT $BUDGET_CURRENCY)"
  [ "$thresholds" != "$(normalize_thresholds "$BUDGET_THRESHOLDS")" ] && problems="$problems; thresholds [$thresholds] (expected [$(normalize_thresholds "$BUDGET_THRESHOLDS")])"
  [ "$topic" != "projects/$PROJECT_ID/topics/$BILLING_TOPIC" ] && problems="$problems; Pub/Sub topic '${topic:-none}' (expected projects/$PROJECT_ID/topics/$BILLING_TOPIC)"
  [ "$projects" != "projects/$PROJECT_NUMBER" ] && problems="$problems; project filter '${projects:-all projects}' (expected projects/$PROJECT_NUMBER)"
  local desc="\"$(echo "$b" | jq -r '.displayName')\" $units $currency, thresholds [$thresholds], topic ${topic##*/}"
  if [ -z "$problems" ]; then
    report OK budget "$desc"; STATE=OK
  else
    report DIFFERS budget "$desc"
    detail "${problems#; }"
    STATE=DIFFERS
  fi
}
apply_budget() {
  local account; account="$(budget_account)"
  local rules="$TMP_DIR/threshold-rules.json"
  echo "$BUDGET_THRESHOLDS" | jq -R 'split(" ") | map(select(length > 0) | {thresholdPercent: tonumber, spendBasis: "CURRENT_SPEND"})' >"$rules"
  if [ -z "$BUDGET_NAME" ]; then
    local args="" t
    for t in $BUDGET_THRESHOLDS; do args="$args --threshold-rule=percent=$t"; done
    # shellcheck disable=SC2086
    run gcloud billing budgets create --billing-account="$account" --billing-project="$PROJECT_ID" \
      --display-name="$BUDGET_DISPLAY_NAME" --budget-amount="${BUDGET_AMOUNT}${BUDGET_CURRENCY}" \
      --filter-projects="projects/$PROJECT_ID" $args \
      --notifications-rule-pubsub-topic="projects/$PROJECT_ID/topics/$BILLING_TOPIC" --format=none
  else
    run gcloud billing budgets update "$BUDGET_NAME" --billing-project="$PROJECT_ID" \
      --budget-amount="${BUDGET_AMOUNT}${BUDGET_CURRENCY}" --threshold-rules-from-file="$rules" \
      --filter-projects="projects/$PROJECT_ID" \
      --notifications-rule-pubsub-topic="projects/$PROJECT_ID/topics/$BILLING_TOPIC" --format=none
  fi
}

# Kill switch (functions/src/index.ts, billingKillSwitch): its own service account with the roles
# above, and functions/.env.<project> consistent with this env file.
env_file_value() { # FILE KEY -> value without surrounding quotes
  sed -n "s/^$2=//p" "$1" | tail -1 | sed -e 's/^"\(.*\)"$/\1/' -e "s/^'\(.*\)'$/\1/"
}
KILL_SWITCH_SA_EMAIL=""
KILL_SWITCH_SA_EXISTS=0
KILL_SWITCH_MISSING_ROLES=""
check_killswitch() {
  need_project killswitch || { STATE=SKIP; return; }
  need_gcloud killswitch || { STATE=ERROR; return; }
  KILL_SWITCH_SA_EMAIL="$KILL_SWITCH_SA@$PROJECT_ID.iam.gserviceaccount.com"
  STATE=OK

  # 1. Params of the functions must match this env file (they are read by the deployed function).
  local env_file="$REPO_ROOT/functions/.env.$PROJECT_ID" problems="" v
  if [ ! -f "$env_file" ]; then
    report DIFFERS killswitch "functions/.env.$PROJECT_ID does not exist (params of the functions)"; STATE=MANUAL
  else
    v="$(env_file_value "$env_file" FUNCTIONS_REGION)"
    [ "$v" != "$FUNCTIONS_REGION" ] && problems="$problems; FUNCTIONS_REGION='$v' (expected $FUNCTIONS_REGION)"
    v="$(env_file_value "$env_file" BILLING_TOPIC)"
    [ "$v" != "$BILLING_TOPIC" ] && problems="$problems; BILLING_TOPIC='$v' (expected $BILLING_TOPIC)"
    v="$(env_file_value "$env_file" KILL_SWITCH_BUDGET_NAME)"
    [ "$v" != "$BUDGET_DISPLAY_NAME" ] && problems="$problems; KILL_SWITCH_BUDGET_NAME='$v' (expected BUDGET_DISPLAY_NAME '$BUDGET_DISPLAY_NAME')"
    if [ -n "$problems" ]; then
      report DIFFERS killswitch "functions/.env.$PROJECT_ID does not match env/$ENV_NAME.conf (fix the file by hand)"
      detail "${problems#; }"
      STATE=MANUAL
    else
      report OK killswitch "functions/.env.$PROJECT_ID matches: region $FUNCTIONS_REGION, topic $BILLING_TOPIC, budget \"$BUDGET_DISPLAY_NAME\""
    fi
  fi

  # 2. Service account.
  KILL_SWITCH_SA_EXISTS=0
  if gcloud iam service-accounts describe "$KILL_SWITCH_SA_EMAIL" --project "$PROJECT_ID" --format=json >/dev/null 2>"$TMP_DIR/err"; then
    KILL_SWITCH_SA_EXISTS=1
  elif grep -qi 'not.found\|NOT_FOUND\|does not exist' "$TMP_DIR/err"; then
    report MISSING killswitch "service account $KILL_SWITCH_SA_EMAIL does not exist"
    [ "$STATE" = OK ] && STATE=MISSING
  elif grep -qi 'SERVICE_DISABLED\|has not been used\|is disabled' "$TMP_DIR/err"; then
    report MISSING killswitch "service account $KILL_SWITCH_SA_EMAIL: IAM API is not enabled (section apis)"
    [ "$STATE" = OK ] && STATE=MISSING
  else
    report ERROR killswitch "service account: $(first_line "$(cat "$TMP_DIR/err")")"; STATE=ERROR; return
  fi

  # 3. Its roles on the project.
  local policy role members
  if ! policy="$(gcloud projects get-iam-policy "$PROJECT_ID" --format=json 2>"$TMP_DIR/err")"; then
    report ERROR killswitch "project IAM policy: $(first_line "$(cat "$TMP_DIR/err")")"; STATE=ERROR; return
  fi
  KILL_SWITCH_MISSING_ROLES=""
  for role in $KILL_SWITCH_ROLES; do
    members="$(echo "$policy" | jq -r --arg r "$role" '.bindings[]? | select(.role == $r and (.condition == null)) | .members[]')"
    echo "$members" | grep -qx "serviceAccount:$KILL_SWITCH_SA_EMAIL" || KILL_SWITCH_MISSING_ROLES="$KILL_SWITCH_MISSING_ROLES $role"
  done
  KILL_SWITCH_MISSING_ROLES="${KILL_SWITCH_MISSING_ROLES# }"
  if [ -n "$KILL_SWITCH_MISSING_ROLES" ]; then
    report MISSING killswitch "$KILL_SWITCH_SA_EMAIL lacks project roles: $KILL_SWITCH_MISSING_ROLES"
    [ "$STATE" = OK ] && STATE=MISSING
  elif [ "$KILL_SWITCH_SA_EXISTS" -eq 1 ]; then
    report OK killswitch "$KILL_SWITCH_SA_EMAIL exists, project roles: $KILL_SWITCH_ROLES"
  fi
  # A MANUAL problem in the env file must not hide that the account/roles can be fixed.
  if [ "$STATE" = MANUAL ] && { [ "$KILL_SWITCH_SA_EXISTS" -ne 1 ] || [ -n "$KILL_SWITCH_MISSING_ROLES" ]; }; then
    STATE=MISSING
  fi
  return 0
}
apply_killswitch() {
  if [ "$KILL_SWITCH_SA_EXISTS" -ne 1 ]; then
    run gcloud iam service-accounts create "$KILL_SWITCH_SA" --project "$PROJECT_ID" \
      --display-name="Billing kill switch (Cloud Function billingKillSwitch)" \
      --description="Unlinks billing from the project when the budget is exceeded. See functions/README.md" || return 1
  fi
  local role attempt
  for role in $KILL_SWITCH_MISSING_ROLES; do
    # A just-created service account may not be visible to IAM for a few seconds: retry.
    for attempt in 1 2 3 4; do
      run gcloud projects add-iam-policy-binding "$PROJECT_ID" --member="serviceAccount:$KILL_SWITCH_SA_EMAIL" \
        --role="$role" --condition=None --format=none && break
      [ "$attempt" -eq 4 ] && return 1
      sleep 10
    done
  done
}

# Eventarc calls billingKillSwitch as the function's own service account, which needs
# roles/run.invoker on the function's Cloud Run service. Firebase CLI grants it only to the default
# compute account, not to a custom one, so without it every message gets 403 and never reaches the
# function. The service exists only after the first functions deploy.
check_invoker() {
  need_project invoker || { STATE=SKIP; return; }
  need_gcloud invoker || { STATE=ERROR; return; }
  local sa="$KILL_SWITCH_SA@$PROJECT_ID.iam.gserviceaccount.com" json
  if ! json="$(gcloud run services get-iam-policy "$KILL_SWITCH_SERVICE" --region="$FUNCTIONS_REGION" --project "$PROJECT_ID" --format=json 2>"$TMP_DIR/err")"; then
    if grep -qi 'not.found\|NOT_FOUND\|could not be found' "$TMP_DIR/err"; then
      report MANUAL invoker "service $KILL_SWITCH_SERVICE ($FUNCTIONS_REGION) does not exist yet: deploy functions first, then run --apply --only invoker"
      STATE=SKIP
    elif grep -qi 'SERVICE_DISABLED\|has not been used\|is disabled' "$TMP_DIR/err"; then
      report MANUAL invoker "Cloud Run API is not enabled yet (the first functions deploy enables it): deploy functions first, then run --apply --only invoker"
      STATE=SKIP
    else
      report ERROR invoker "$(first_line "$(cat "$TMP_DIR/err")")"; STATE=ERROR
    fi
    return
  fi
  if echo "$json" | jq -e --arg m "serviceAccount:$sa" '(.bindings // [])[] | select(.role == "roles/run.invoker") | .members[] | select(. == $m)' >/dev/null; then
    report OK invoker "$sa can invoke $KILL_SWITCH_SERVICE ($FUNCTIONS_REGION)"; STATE=OK
  else
    report MISSING invoker "$sa lacks roles/run.invoker on $KILL_SWITCH_SERVICE: budget messages get 403"; STATE=MISSING
  fi
}

apply_invoker() {
  run gcloud run services add-iam-policy-binding "$KILL_SWITCH_SERVICE" --region="$FUNCTIONS_REGION" \
    --project "$PROJECT_ID" --member="serviceAccount:$KILL_SWITCH_SA@$PROJECT_ID.iam.gserviceaccount.com" \
    --role=roles/run.invoker --format=none
}

# GitHub Actions deploy (task 1.8): keyless sign-in through Workload Identity Federation.
# A pool + OIDC provider trust GitHub's tokens only from CI_REPO_ID and only for CI_BRANCHES;
# the deploy service account CI_SA has CI_ROLES on the project and may act as CI_ACT_AS
# (Cloud Functions deploy runs and builds functions as these accounts).
# The workflow (.github/workflows/deploy.yml) gets the provider and the account from GitHub
# environment variables GCP_WIF_PROVIDER and GCP_SERVICE_ACCOUNT (printed below as INFO).
WIF_ISSUER="https://token.actions.githubusercontent.com"
CI_SA_EMAIL=""
CI_SA_EXISTS=0
CI_MISSING_ROLES=""
CI_MISSING_ACT_AS=""
CI_POOL_STATE=""      # OK | MISSING
CI_PROVIDER_STATE=""  # OK | MISSING | DIFFERS
CI_WIF_USER_OK=0
ci_condition() {
  local b refs=""
  for b in $CI_BRANCHES; do refs="$refs || assertion.ref == 'refs/heads/$b'"; done
  echo "assertion.repository_id == '$CI_REPO_ID' && (${refs# || })"
}
ci_act_as_email() { # name from CI_ACT_AS -> email
  case "$1" in
    compute) echo "$PROJECT_NUMBER-compute@developer.gserviceaccount.com" ;;
    appspot) echo "$PROJECT_ID@appspot.gserviceaccount.com" ;;
    *) echo "$1@$PROJECT_ID.iam.gserviceaccount.com" ;;
  esac
}
ci_principal_set() {
  echo "principalSet://iam.googleapis.com/projects/$PROJECT_NUMBER/locations/global/workloadIdentityPools/$CI_WIF_POOL/attribute.repository_id/$CI_REPO_ID"
}
check_ci() {
  need_project ci || { STATE=SKIP; return; }
  need_gcloud ci || { STATE=ERROR; return; }
  if [ -z "${CI_SA:-}" ]; then report SKIP ci "CI_SA is not set in env/$ENV_NAME.conf"; STATE=SKIP; return; fi
  CI_SA_EMAIL="$CI_SA@$PROJECT_ID.iam.gserviceaccount.com"
  STATE=OK
  local json policy role members name email

  # 1. Deploy service account.
  CI_SA_EXISTS=0
  if gcloud iam service-accounts describe "$CI_SA_EMAIL" --project "$PROJECT_ID" --format=json >/dev/null 2>"$TMP_DIR/err"; then
    CI_SA_EXISTS=1
  elif grep -qi 'not.found\|NOT_FOUND\|does not exist' "$TMP_DIR/err"; then
    report MISSING ci "service account $CI_SA_EMAIL does not exist"; STATE=MISSING
  else
    report ERROR ci "service account: $(first_line "$(cat "$TMP_DIR/err")")"; STATE=ERROR; return
  fi

  # 2. Its roles on the project (extra roles are reported, never removed).
  if ! policy="$(gcloud projects get-iam-policy "$PROJECT_ID" --format=json 2>"$TMP_DIR/err")"; then
    report ERROR ci "project IAM policy: $(first_line "$(cat "$TMP_DIR/err")")"; STATE=ERROR; return
  fi
  CI_MISSING_ROLES=""
  for role in $CI_ROLES; do
    members="$(echo "$policy" | jq -r --arg r "$role" '.bindings[]? | select(.role == $r and (.condition == null)) | .members[]')"
    echo "$members" | grep -qx "serviceAccount:$CI_SA_EMAIL" || CI_MISSING_ROLES="$CI_MISSING_ROLES $role"
  done
  CI_MISSING_ROLES="${CI_MISSING_ROLES# }"
  local extra
  extra="$(words_minus "$(echo "$policy" | jq -r --arg m "serviceAccount:$CI_SA_EMAIL" '[.bindings[]? | select(.members | index($m)) | .role] | join(" ")')" "$CI_ROLES")"
  if [ -n "$CI_MISSING_ROLES" ]; then
    report MISSING ci "$CI_SA_EMAIL lacks project roles: $CI_MISSING_ROLES"; STATE=MISSING
  elif [ "$CI_SA_EXISTS" -eq 1 ]; then
    report OK ci "$CI_SA_EMAIL exists, project roles: $CI_ROLES"
  fi
  [ -n "$extra" ] && report INFO ci "$CI_SA_EMAIL also has (not in CI_ROLES, kept): $extra"

  # 3. May act as the accounts the deploy needs (roles/iam.serviceAccountUser on each account).
  CI_MISSING_ACT_AS=""
  for name in ${CI_ACT_AS:-}; do
    email="$(ci_act_as_email "$name")"
    if ! json="$(gcloud iam service-accounts get-iam-policy "$email" --project "$PROJECT_ID" --format=json 2>"$TMP_DIR/err")"; then
      if grep -qi 'not.found\|NOT_FOUND\|does not exist' "$TMP_DIR/err"; then
        report MANUAL ci "service account $email does not exist (section killswitch creates billing-kill-switch)"
      else
        report ERROR ci "IAM policy of $email: $(first_line "$(cat "$TMP_DIR/err")")"; STATE=ERROR
      fi
      continue
    fi
    echo "$json" | jq -e --arg m "serviceAccount:$CI_SA_EMAIL" \
      '(.bindings // [])[] | select(.role == "roles/iam.serviceAccountUser") | .members[] | select(. == $m)' >/dev/null \
      || CI_MISSING_ACT_AS="$CI_MISSING_ACT_AS $email"
  done
  CI_MISSING_ACT_AS="${CI_MISSING_ACT_AS# }"
  if [ -n "$CI_MISSING_ACT_AS" ]; then
    report MISSING ci "$CI_SA_EMAIL cannot act as: $CI_MISSING_ACT_AS"; [ "$STATE" = OK ] && STATE=MISSING
  elif [ -n "${CI_ACT_AS:-}" ]; then
    report OK ci "$CI_SA_EMAIL can act as: $(for name in $CI_ACT_AS; do printf '%s ' "$(ci_act_as_email "$name")"; done)"
  fi

  # 4. Workload identity pool and GitHub OIDC provider.
  CI_POOL_STATE=OK
  if ! gcloud iam workload-identity-pools describe "$CI_WIF_POOL" --location=global --project "$PROJECT_ID" --format=json >"$TMP_DIR/pool" 2>"$TMP_DIR/err"; then
    if grep -qi 'not.found\|NOT_FOUND' "$TMP_DIR/err"; then
      CI_POOL_STATE=MISSING; report MISSING ci "workload identity pool $CI_WIF_POOL does not exist"; [ "$STATE" = OK ] && STATE=MISSING
    else
      report ERROR ci "pool $CI_WIF_POOL: $(first_line "$(cat "$TMP_DIR/err")")"; STATE=ERROR; return
    fi
  elif [ "$(jq -r '.state' "$TMP_DIR/pool")" != ACTIVE ] || [ "$(jq -r '.disabled // false' "$TMP_DIR/pool")" = true ]; then
    report DIFFERS ci "pool $CI_WIF_POOL is $(jq -r '.state' "$TMP_DIR/pool"), disabled=$(jq -r '.disabled // false' "$TMP_DIR/pool") (deleted pools are restored in the console)"
    STATE=MANUAL; return
  fi
  local want_cond; want_cond="$(ci_condition)"
  CI_PROVIDER_STATE=MISSING
  if [ "$CI_POOL_STATE" = OK ]; then
    if json="$(gcloud iam workload-identity-pools providers describe "$CI_WIF_PROVIDER" --workload-identity-pool="$CI_WIF_POOL" \
        --location=global --project "$PROJECT_ID" --format=json 2>"$TMP_DIR/err")"; then
      local issuer cond repo_map
      issuer="$(echo "$json" | jq -r '.oidc.issuerUri // ""')"
      cond="$(echo "$json" | jq -r '.attributeCondition // ""')"
      repo_map="$(echo "$json" | jq -r '.attributeMapping["attribute.repository_id"] // ""')"
      if [ "$issuer" = "$WIF_ISSUER" ] && [ "$cond" = "$want_cond" ] && [ "$repo_map" = "assertion.repository_id" ] \
          && [ "$(echo "$json" | jq -r '.state')" = ACTIVE ]; then
        CI_PROVIDER_STATE=OK
        report OK ci "provider $CI_WIF_POOL/$CI_WIF_PROVIDER trusts $CI_REPO (id $CI_REPO_ID), branches: $CI_BRANCHES"
      else
        CI_PROVIDER_STATE=DIFFERS
        report DIFFERS ci "provider $CI_WIF_POOL/$CI_WIF_PROVIDER: issuer $issuer, state $(echo "$json" | jq -r '.state')"
        detail "condition: $cond"
        detail "expected:  $want_cond"
        [ "$STATE" = OK ] && STATE=DIFFERS
      fi
    elif grep -qi 'not.found\|NOT_FOUND' "$TMP_DIR/err"; then
      report MISSING ci "provider $CI_WIF_POOL/$CI_WIF_PROVIDER does not exist"; [ "$STATE" = OK ] && STATE=MISSING
    else
      report ERROR ci "provider: $(first_line "$(cat "$TMP_DIR/err")")"; STATE=ERROR; return
    fi
  fi

  # 5. GitHub identities of the repository may impersonate the deploy account.
  CI_WIF_USER_OK=0
  if [ "$CI_SA_EXISTS" -eq 1 ] && json="$(gcloud iam service-accounts get-iam-policy "$CI_SA_EMAIL" --project "$PROJECT_ID" --format=json 2>"$TMP_DIR/err")" \
      && echo "$json" | jq -e --arg m "$(ci_principal_set)" \
        '(.bindings // [])[] | select(.role == "roles/iam.workloadIdentityUser") | .members[] | select(. == $m)' >/dev/null; then
    CI_WIF_USER_OK=1
    report OK ci "repository $CI_REPO may impersonate $CI_SA_EMAIL (roles/iam.workloadIdentityUser)"
  else
    report MISSING ci "repository $CI_REPO may not impersonate $CI_SA_EMAIL (roles/iam.workloadIdentityUser)"; [ "$STATE" = OK ] && STATE=MISSING
  fi

  if [ "$STATE" = OK ]; then
    report INFO ci "GitHub environment variables: GCP_WIF_PROVIDER=projects/$PROJECT_NUMBER/locations/global/workloadIdentityPools/$CI_WIF_POOL/providers/$CI_WIF_PROVIDER"
    detail "GCP_SERVICE_ACCOUNT=$CI_SA_EMAIL"
  fi
  return 0
}
apply_ci() {
  local role attempt email
  if [ "$CI_SA_EXISTS" -ne 1 ]; then
    run gcloud iam service-accounts create "$CI_SA" --project "$PROJECT_ID" \
      --display-name="GitHub Actions deploy" \
      --description="Deploys from GitHub Actions ($CI_REPO, branches: $CI_BRANCHES) via Workload Identity Federation. See scripts/firebase-setup/README.md" || return 1
  fi
  for role in $CI_MISSING_ROLES; do
    # A just-created service account may not be visible to IAM for a few seconds: retry.
    for attempt in 1 2 3 4; do
      run gcloud projects add-iam-policy-binding "$PROJECT_ID" --member="serviceAccount:$CI_SA_EMAIL" \
        --role="$role" --condition=None --format=none && break
      [ "$attempt" -eq 4 ] && return 1
      sleep 10
    done
  done
  for email in $CI_MISSING_ACT_AS; do
    run gcloud iam service-accounts add-iam-policy-binding "$email" --project "$PROJECT_ID" \
      --member="serviceAccount:$CI_SA_EMAIL" --role=roles/iam.serviceAccountUser --format=none || return 1
  done
  if [ "$CI_POOL_STATE" = MISSING ]; then
    run gcloud iam workload-identity-pools create "$CI_WIF_POOL" --location=global --project "$PROJECT_ID" \
      --display-name="GitHub Actions" --description="GitHub Actions of $CI_REPO" || return 1
  fi
  local mapping="google.subject=assertion.sub,attribute.repository=assertion.repository,attribute.repository_id=assertion.repository_id,attribute.ref=assertion.ref"
  case "$CI_PROVIDER_STATE" in
    MISSING)
      run gcloud iam workload-identity-pools providers create-oidc "$CI_WIF_PROVIDER" --workload-identity-pool="$CI_WIF_POOL" \
        --location=global --project "$PROJECT_ID" --display-name="GitHub OIDC" --issuer-uri="$WIF_ISSUER" \
        --attribute-mapping="$mapping" --attribute-condition="$(ci_condition)" || return 1 ;;
    DIFFERS)
      run gcloud iam workload-identity-pools providers update-oidc "$CI_WIF_PROVIDER" --workload-identity-pool="$CI_WIF_POOL" \
        --location=global --project "$PROJECT_ID" --issuer-uri="$WIF_ISSUER" \
        --attribute-mapping="$mapping" --attribute-condition="$(ci_condition)" || return 1 ;;
  esac
  if [ "$CI_WIF_USER_OK" -ne 1 ]; then
    for attempt in 1 2 3 4; do
      run gcloud iam service-accounts add-iam-policy-binding "$CI_SA_EMAIL" --project "$PROJECT_ID" \
        --member="$(ci_principal_set)" --role=roles/iam.workloadIdentityUser --format=none && break
      [ "$attempt" -eq 4 ] && return 1
      sleep 10
    done
  fi
}

# Cleanup policy for function images in Artifact Registry: keep ARTIFACT_CLEANUP_DAYS days.
# The repository gcf-artifacts is created by the first functions deploy; before that there is nothing to set.
check_artifacts() {
  need_project artifacts || { STATE=SKIP; return; }
  need_gcloud artifacts || { STATE=ERROR; return; }
  local json
  if ! json="$(gcloud artifacts repositories describe "$GCF_REPO" --location="$FUNCTIONS_REGION" --project "$PROJECT_ID" --format=json 2>"$TMP_DIR/err")"; then
    if grep -qi 'not.found\|NOT_FOUND' "$TMP_DIR/err"; then
      report MANUAL artifacts "repository $GCF_REPO in $FUNCTIONS_REGION does not exist yet: it is created by the first functions deploy, then run --apply --only artifacts"
      STATE=SKIP
    elif grep -qi 'SERVICE_DISABLED\|has not been used\|is disabled' "$TMP_DIR/err"; then
      report MANUAL artifacts "Artifact Registry API is not enabled (section apis); the cleanup policy is set after the first functions deploy"
      STATE=SKIP
    else
      report ERROR artifacts "$(first_line "$(cat "$TMP_DIR/err")")"; STATE=ERROR
    fi
    return
  fi
  local want=$((ARTIFACT_CLEANUP_DAYS * 86400)) policy older dry
  policy="$(echo "$json" | jq -c --arg id "$GCF_CLEANUP_POLICY" '(.cleanupPolicies // {})[$id] // empty')"
  dry="$(echo "$json" | jq -r '.cleanupPolicyDryRun // false')"
  if [ -z "$policy" ]; then
    report MISSING artifacts "repository $GCF_REPO ($FUNCTIONS_REGION) has no cleanup policy $GCF_CLEANUP_POLICY"; STATE=MISSING; return
  fi
  older="$(echo "$policy" | jq -r '.condition.olderThan // ""' | sed 's/s$//')"
  if [ "$(echo "$policy" | jq -r '.action')" != "DELETE" ] || [ "$older" != "$want" ] || [ "$dry" = "true" ]; then
    report DIFFERS artifacts "cleanup policy: action $(echo "$policy" | jq -r '.action'), olderThan ${older}s, dry run $dry (expected DELETE, ${want}s, dry run false)"
    STATE=DIFFERS
  else
    report OK artifacts "repository $GCF_REPO ($FUNCTIONS_REGION): images older than $ARTIFACT_CLEANUP_DAYS day(s) are deleted"; STATE=OK
  fi
}
apply_artifacts() {
  (cd "$REPO_ROOT" && run firebase functions:artifacts:setpolicy --project "$PROJECT_ID" \
    --location "$FUNCTIONS_REGION" --days "$ARTIFACT_CLEANUP_DAYS" --force --non-interactive)
}

check_firestore() {
  need_project firestore || { STATE=SKIP; return; }
  need_gcloud firestore || { STATE=ERROR; return; }
  local json
  if ! json="$(gcloud firestore databases describe --database='(default)' --project "$PROJECT_ID" --format=json 2>"$TMP_DIR/err")"; then
    if grep -qi 'not.found\|NOT_FOUND\|does not exist' "$TMP_DIR/err"; then
      report MISSING firestore "(default) database does not exist"; STATE=MISSING
    else
      report ERROR firestore "$(first_line "$(cat "$TMP_DIR/err")")"; STATE=ERROR
    fi
    return
  fi
  local loc type
  loc="$(echo "$json" | jq -r '.locationId')"; type="$(echo "$json" | jq -r '.type')"
  if [ "$loc" = "$FIRESTORE_LOCATION" ] && [ "$type" = "FIRESTORE_NATIVE" ]; then
    report OK firestore "(default) $type in $loc"; STATE=OK
  else
    report DIFFERS firestore "(default) $type in $loc (expected FIRESTORE_NATIVE in $FIRESTORE_LOCATION; location cannot be changed)"
    STATE=MANUAL
  fi
}
apply_firestore() {
  run gcloud firestore databases create --database='(default)' --location="$FIRESTORE_LOCATION" \
    --type=firestore-native --project "$PROJECT_ID"
}

check_rules() {
  need_project rules || { STATE=SKIP; return; }
  need_gcloud rules || { STATE=ERROR; return; }
  api GET "https://firebaserules.googleapis.com/v1/projects/$PROJECT_ID/releases/cloud.firestore"
  if [ "$API_CODE" = "404" ]; then
    report MISSING rules "no Firestore rules released"; STATE=MISSING; return
  elif [ "$API_CODE" != "200" ]; then
    report ERROR rules "HTTP $API_CODE: $(api_error)"; STATE=ERROR; return
  fi
  local ruleset updated
  ruleset="$(echo "$API_BODY" | jq -r '.rulesetName')"
  updated="$(echo "$API_BODY" | jq -r '.updateTime')"
  api GET "https://firebaserules.googleapis.com/v1/$ruleset"
  if [ "$API_CODE" != "200" ]; then
    report ERROR rules "HTTP $API_CODE: $(api_error)"; STATE=ERROR; return
  fi
  echo "$API_BODY" | jq -j '.source.files[0].content' >"$TMP_DIR/deployed.rules"
  if diff -q <(sed -e 's/[[:space:]]*$//' "$TMP_DIR/deployed.rules") <(sed -e 's/[[:space:]]*$//' "$REPO_ROOT/firestore.rules") >/dev/null; then
    report OK rules "deployed rules match firestore.rules (released $updated)"; STATE=OK
  else
    report DIFFERS rules "deployed rules differ from firestore.rules (released $updated)"; STATE=DIFFERS
  fi
}
apply_rules() {
  (cd "$REPO_ROOT" && run firebase deploy --only firestore:rules --project "$PROJECT_ID" --non-interactive) && return 0
  # On a freshly created project firebase CLI 15.x got HTTP 400 on POST .../rulesets while the
  # same request through REST worked: fall back to REST (create ruleset, then create/update release).
  echo "  firebase deploy failed, falling back to the Rules REST API"
  local body ruleset release="projects/$PROJECT_ID/releases/cloud.firestore"
  body="$(jq -n --rawfile c "$REPO_ROOT/firestore.rules" '{source: {files: [{name: "firestore.rules", content: $c}]}}')"
  echo "  + POST firebaserules.googleapis.com/v1/projects/$PROJECT_ID/rulesets"
  api POST "https://firebaserules.googleapis.com/v1/projects/$PROJECT_ID/rulesets" "$body"
  if [ "$API_CODE" != "200" ]; then echo "  HTTP $API_CODE: $(api_error)"; return 1; fi
  ruleset="$(echo "$API_BODY" | jq -r '.name')"
  echo "  + POST/PATCH $release -> $ruleset"
  api POST "https://firebaserules.googleapis.com/v1/projects/$PROJECT_ID/releases" \
    "$(jq -n --arg n "$release" --arg r "$ruleset" '{name: $n, rulesetName: $r}')"
  if [ "$API_CODE" = "409" ]; then
    api PATCH "https://firebaserules.googleapis.com/v1/$release" \
      "$(jq -n --arg n "$release" --arg r "$ruleset" '{release: {name: $n, rulesetName: $r}}')"
  fi
  if [ "$API_CODE" != "200" ]; then echo "  HTTP $API_CODE: $(api_error)"; return 1; fi
}

# Composite indexes: the app's log list (where userId, orderBy creationTime desc) fails without one.
indexes_normalize() { jq -S '{indexes: ((.indexes // []) | map(del(.density)) | sort_by(tostring)), fieldOverrides: ((.fieldOverrides // []) | sort_by(tostring))}'; }
check_indexes() {
  need_project indexes || { STATE=SKIP; return; }
  local deployed
  if ! deployed="$(cd "$REPO_ROOT" && firebase firestore:indexes --project "$PROJECT_ID" 2>"$TMP_DIR/err")"; then
    report ERROR indexes "$(first_line "$(cat "$TMP_DIR/err")")"; STATE=ERROR; return
  fi
  if [ "$(echo "$deployed" | indexes_normalize)" = "$(indexes_normalize <"$REPO_ROOT/firestore.indexes.json")" ]; then
    report OK indexes "deployed indexes match firestore.indexes.json"; STATE=OK
  elif [ "$(echo "$deployed" | jq '(.indexes // []) | length')" -eq 0 ]; then
    report MISSING indexes "no composite indexes deployed (firestore.indexes.json has $(jq '.indexes | length' "$REPO_ROOT/firestore.indexes.json"))"; STATE=MISSING
  else
    report DIFFERS indexes "deployed indexes differ from firestore.indexes.json"; STATE=DIFFERS
  fi
}
apply_indexes() {
  # Adds/updates indexes from the file; never deletes extra ones (no --force).
  (cd "$REPO_ROOT" && run firebase deploy --only firestore:indexes --project "$PROJECT_ID" --non-interactive)
}

STORAGE_BUCKET=""
check_storage() {
  need_project storage || { STATE=SKIP; return; }
  need_gcloud storage || { STATE=ERROR; return; }
  STORAGE_BUCKET="$PROJECT_ID.firebasestorage.app"
  local json
  if ! json="$(gcloud storage buckets describe "gs://$STORAGE_BUCKET" --format=json 2>"$TMP_DIR/err")"; then
    if grep -qi 'not.found\|404' "$TMP_DIR/err"; then
      report MISSING storage "bucket $STORAGE_BUCKET does not exist"; STATE=MISSING
    else
      report ERROR storage "$(first_line "$(cat "$TMP_DIR/err")")"; STATE=ERROR
    fi
    return
  fi
  local loc expected
  loc="$(echo "$json" | jq -r '.location' | tr '[:upper:]' '[:lower:]')"
  expected="$(echo "$STORAGE_LOCATION" | tr '[:upper:]' '[:lower:]')"
  if [ "$loc" = "$expected" ]; then
    report OK storage "bucket $STORAGE_BUCKET in $loc"; STATE=OK
  else
    report DIFFERS storage "bucket $STORAGE_BUCKET in $loc (expected $expected; location cannot be changed)"; STATE=MANUAL
  fi
}
apply_storage() {
  # Default Firebase bucket (*.firebasestorage.app) can only be created through Firebase.
  printf '  + POST firebasestorage.googleapis.com/v1alpha/projects/%s/defaultBucket {location: %s}\n' "$PROJECT_ID" "$STORAGE_LOCATION"
  api POST "https://firebasestorage.googleapis.com/v1alpha/projects/$PROJECT_ID/defaultBucket" \
    "{\"location\": \"$STORAGE_LOCATION\"}"
  if [ "$API_CODE" != "200" ]; then
    echo "  HTTP $API_CODE: $(api_error)"
    echo "  Create it by hand: Firebase Console -> Storage -> Get started, location $STORAGE_LOCATION"
    return 1
  fi
}

MISSING_SITES=""
check_hosting() {
  need_project hosting || { STATE=SKIP; return; }
  need_firebase hosting || { STATE=ERROR; return; }
  local json sites
  if ! json="$(firebase hosting:sites:list --project "$PROJECT_ID" --json 2>/dev/null)"; then
    report ERROR hosting "firebase hosting:sites:list failed"; STATE=ERROR; return
  fi
  sites="$(echo "$json" | jq -r '.result.sites[]?.name' | sed 's#.*/##' | tr '\n' ' ')"
  MISSING_SITES="$(words_minus "$HOSTING_SITES" "$sites")"
  local extra; extra="$(words_minus "$sites" "$HOSTING_SITES")"
  if [ -z "$MISSING_SITES" ]; then
    report OK hosting "sites: $HOSTING_SITES"; STATE=OK
  else
    report MISSING hosting "sites not found in project: $MISSING_SITES"; STATE=MISSING
  fi
  [ -n "$extra" ] && report INFO hosting "other sites in this project (not touched): $extra"
  return 0
}
apply_hosting() {
  local s
  for s in $MISSING_SITES; do
    run firebase hosting:sites:create "$s" --project "$PROJECT_ID" --non-interactive || return 1
  done
}

check_webapp() {
  need_project webapp || { STATE=SKIP; return; }
  need_firebase webapp || { STATE=ERROR; return; }
  local json
  if ! json="$(firebase apps:list --project "$PROJECT_ID" --json 2>/dev/null)"; then
    report ERROR webapp "firebase apps:list failed"; STATE=ERROR; return
  fi
  local web android ios
  web="$(echo "$json" | jq -r '[.result[]? | select(.platform=="WEB")] | length')"
  android="$(echo "$json" | jq -r '[.result[]? | select(.platform=="ANDROID")] | length')"
  ios="$(echo "$json" | jq -r '[.result[]? | select(.platform=="IOS")] | length')"
  if [ "$web" -gt 0 ]; then
    report OK webapp "Firebase apps: web $web, android $android, ios $ios"; STATE=OK
  else
    report MISSING webapp "no Firebase web app (android $android, ios $ios)"; STATE=MISSING
  fi
  if [ "$android" -eq 0 ] || [ "$ios" -eq 0 ]; then
    report MANUAL webapp "Android/iOS apps and SHA fingerprints are registered by hand (README)"
  fi
  return 0
}
apply_webapp() {
  run firebase apps:create WEB "$PROJECT_NAME Web" --project "$PROJECT_ID" --non-interactive
}

AUTH_CONFIG_MISSING=0
AUTH_CONFIG_BODY=""
check_auth() {
  need_project auth || { STATE=SKIP; return; }
  need_gcloud auth || { STATE=ERROR; return; }
  api GET "https://identitytoolkit.googleapis.com/admin/v2/projects/$PROJECT_ID/config"
  AUTH_CONFIG_MISSING=0
  AUTH_CONFIG_BODY="$API_BODY" # apply_auth needs it; check_auth_idps overwrites API_BODY
  if [ "$API_CODE" = "404" ] || echo "$API_BODY" | grep -q CONFIGURATION_NOT_FOUND; then
    report MISSING auth "Firebase Auth is not initialized"; STATE=MISSING; AUTH_CONFIG_MISSING=1; return
  elif [ "$API_CODE" != "200" ]; then
    report ERROR auth "HTTP $API_CODE: $(api_error)"; STATE=ERROR; return
  fi
  local problems="" p enabled domains missing extra
  for p in $AUTH_PROVIDERS; do
    enabled="$(echo "$API_BODY" | jq -r --arg p "$p" '.signIn[$p].enabled // false')"
    [ "$enabled" != "true" ] && problems="$problems; provider $p is disabled"
  done
  if echo " $AUTH_PROVIDERS " | grep -q ' email '; then
    [ "$(echo "$API_BODY" | jq -r '.signIn.email.passwordRequired // false')" != "true" ] && problems="$problems; email provider without password (email link)"
  fi
  domains="$(echo "$API_BODY" | jq -r '.authorizedDomains[]?' | tr '\n' ' ')"
  missing="$(words_minus "$AUTH_DOMAINS" "$domains")"
  extra="$(words_minus "$domains" "$AUTH_DOMAINS")"
  [ -n "$missing" ] && problems="$problems; authorized domains missing: $missing"
  if [ -z "$problems" ]; then
    report OK auth "providers: $AUTH_PROVIDERS; authorized domains: $(echo $domains)"; STATE=OK
  else
    report DIFFERS auth "authorized domains now: $(echo $domains)"
    detail "${problems#; }"
    STATE=DIFFERS
  fi
  [ -n "$extra" ] && report INFO auth "extra authorized domains (kept): $extra"
  check_auth_idps
  return 0
}
# Google / Apple sign-in need an OAuth client (Google) or Apple Developer setup, so they are
# only checked here; enabling them is a manual step (README). Run after check_auth, which
# saves the project config in AUTH_CONFIG_BODY first.
check_auth_idps() {
  [ -z "${AUTH_IDPS:-}" ] && return 0
  local idp enabled_idps missing_idps
  api GET "https://identitytoolkit.googleapis.com/admin/v2/projects/$PROJECT_ID/defaultSupportedIdpConfigs"
  if [ "$API_CODE" != "200" ]; then
    report ERROR auth "sign-in providers (IdP): HTTP $API_CODE: $(api_error)"; return 0
  fi
  enabled_idps="$(echo "$API_BODY" | jq -r '.defaultSupportedIdpConfigs[]? | select(.enabled == true) | .name | split("/") | last' | tr '\n' ' ')"
  missing_idps="$(words_minus "$AUTH_IDPS" "$enabled_idps")"
  if [ -z "$missing_idps" ]; then
    report OK auth "sign-in providers (IdP) enabled: $AUTH_IDPS"
  else
    report MANUAL auth "sign-in providers (IdP) not enabled: $missing_idps — Console -> Authentication -> Sign-in method (see README)"
  fi
}
apply_auth() {
  if [ "$AUTH_CONFIG_MISSING" -eq 1 ]; then
    echo "  Auth is initialized by hand: Firebase Console -> Authentication -> Get started. Then run --apply --only auth again."
    return 1
  fi
  local domains body
  domains="$(echo "$AUTH_CONFIG_BODY" | jq -r '.authorizedDomains[]?' | tr '\n' ' ')"
  domains="$domains $(words_minus "$AUTH_DOMAINS" "$domains")"
  body="$(jq -n --arg d "$domains" --arg p "$AUTH_PROVIDERS" '
    {authorizedDomains: ($d | split(" ") | map(select(length > 0))),
     signIn: (($p | split(" ") | map(select(length > 0))) as $ps
              | {anonymous: {enabled: ($ps | index("anonymous") != null)},
                 email: {enabled: ($ps | index("email") != null), passwordRequired: true}})}')"
  printf '  + PATCH identitytoolkit.googleapis.com/admin/v2/projects/%s/config (providers: %s; domains: %s)\n' "$PROJECT_ID" "$AUTH_PROVIDERS" "$(echo $domains)"
  api PATCH "https://identitytoolkit.googleapis.com/admin/v2/projects/$PROJECT_ID/config?updateMask=authorizedDomains,signIn.anonymous.enabled,signIn.email.enabled,signIn.email.passwordRequired" "$body"
  if [ "$API_CODE" != "200" ]; then echo "  HTTP $API_CODE: $(api_error)"; return 1; fi
}

check_apikey() {
  need_project apikey || { STATE=SKIP; return; }
  need_gcloud apikey || { STATE=ERROR; return; }
  local json
  if ! json="$(gcloud services api-keys list --project "$PROJECT_ID" --format=json 2>"$TMP_DIR/err")"; then
    report ERROR apikey "$(first_line "$(cat "$TMP_DIR/err")")"; STATE=ERROR; return
  fi
  # Never ask for key strings: only names and restrictions are printed.
  echo "$json" | jq -r '.[] |
      (.name | split("/") | last) as $uid
      | (.restrictions // {}) as $r
      | (if $r.browserKeyRestrictions then "browser: " + (($r.browserKeyRestrictions.allowedReferrers // []) | join(" "))
         elif $r.androidKeyRestrictions then "android: " + (($r.androidKeyRestrictions.allowedApplications // []) | map(.packageName) | join(" "))
         elif $r.iosKeyRestrictions then "ios: " + (($r.iosKeyRestrictions.allowedBundleIds // []) | join(" "))
         elif $r.serverKeyRestrictions then "ip: " + (($r.serverKeyRestrictions.allowedIps // []) | join(" "))
         else "NO APPLICATION RESTRICTION" end) as $app
      | (if ($r.apiTargets // []) | length > 0 then "APIs: " + (($r.apiTargets | map(.service)) | join(",")) else "APIs: any" end) as $api
      | "\($uid)\t\(.displayName // "")\t\($app)\t\($api)"' >"$TMP_DIR/keys.tsv"
  local uid name app apis
  while IFS="$(printf '\t')" read -r uid name app apis; do
    if [ "$app" = "NO APPLICATION RESTRICTION" ]; then
      report WARN apikey "key $uid \"$name\": no application restriction; $apis"
    else
      report INFO apikey "key $uid \"$name\": $app; $apis"
    fi
  done <"$TMP_DIR/keys.tsv"
  local web
  web="$(echo "$json" | jq -c --arg n "$WEB_API_KEY_DISPLAY_NAME" '[.[] | select(.displayName == $n)]')"
  if [ "$(echo "$web" | jq 'length')" -eq 0 ]; then
    report MISSING apikey "no key named \"$WEB_API_KEY_DISPLAY_NAME\" (web key is created by hand, see README)"; STATE=MANUAL; return
  fi
  local referrers missing
  referrers="$(echo "$web" | jq -r '.[0].restrictions.browserKeyRestrictions.allowedReferrers[]?' | tr '\n' ' ')"
  missing="$(referrers_minus "$WEB_API_KEY_REFERRERS" "$referrers")"
  if [ -z "$referrers" ]; then
    report DIFFERS apikey "web key \"$WEB_API_KEY_DISPLAY_NAME\" has no HTTP referrer restriction"; STATE=MANUAL
  elif [ -n "$missing" ]; then
    report DIFFERS apikey "web key \"$WEB_API_KEY_DISPLAY_NAME\" lacks referrers: $missing"; STATE=MANUAL
  else
    report OK apikey "web key \"$WEB_API_KEY_DISPLAY_NAME\" allows: $(echo $referrers)"; STATE=OK
  fi
  [ "$STATE" = MANUAL ] && report MANUAL apikey "fix in Console -> APIs & Services -> Credentials (see README)"
  return 0
}

check_organizer() {
  if [ -z "$ORGANIZER_UID" ]; then
    report SKIP organizer "ORGANIZER_UID is not set"; STATE=SKIP; return
  fi
  need_project organizer || { STATE=SKIP; return; }
  need_gcloud organizer || { STATE=ERROR; return; }
  api GET "https://firestore.googleapis.com/v1/projects/$PROJECT_ID/databases/(default)/documents/roles/$ORGANIZER_UID"
  case "$API_CODE" in
    200)
      if [ "$(echo "$API_BODY" | jq -r '.fields.organizer.booleanValue // false')" = "true" ]; then
        report OK organizer "roles/$(mask "$ORGANIZER_UID").organizer = true"; STATE=OK
      else
        report DIFFERS organizer "roles/$(mask "$ORGANIZER_UID") exists, organizer is not true"; STATE=DIFFERS
      fi ;;
    404) report MISSING organizer "roles/$(mask "$ORGANIZER_UID") does not exist"; STATE=MISSING ;;
    *) report ERROR organizer "HTTP $API_CODE: $(api_error)"; STATE=ERROR ;;
  esac
}
apply_organizer() {
  printf '  + PATCH firestore roles/%s {organizer: true}\n' "$(mask "$ORGANIZER_UID")"
  api PATCH "https://firestore.googleapis.com/v1/projects/$PROJECT_ID/databases/(default)/documents/roles/$ORGANIZER_UID?updateMask.fieldPaths=organizer" \
    '{"fields": {"organizer": {"booleanValue": true}}}'
  if [ "$API_CODE" != "200" ]; then echo "  HTTP $API_CODE: $(api_error)"; return 1; fi
}

# ---------------------------------------------------------------------------

selected() {
  [ -z "$ONLY" ] && return 0
  case ",$ONLY," in *",$1,"*) return 0 ;; *) return 1 ;; esac
}

run_section() {
  local s="$1"
  STATE=""
  "check_$s"
  if [ "$MODE" = apply ] && { [ "$STATE" = MISSING ] || [ "$STATE" = DIFFERS ]; } && selected "$s"; then
    if confirm "apply section '$s' to $PROJECT_ID?"; then
      if "apply_$s"; then
        echo "  re-checking $s:"
        "check_$s"
      else
        report ERROR "$s" "apply failed"
      fi
    else
      echo "  skipped"
    fi
  fi
}

echo "HitchlogMP Firebase setup: env=$ENV_NAME project=$PROJECT_ID mode=$MODE"
setup_credentials
echo "Credentials: $AUTH_NOTE; firebase CLI: $([ "$FIREBASE_OK" -eq 1 ] && echo logged in || echo NOT logged in)"
echo

# The project section always runs: other sections need to know that the project exists.
for section in $SECTIONS; do
  if [ "$section" = project ] || selected "$section"; then
    run_section "$section"
  fi
done

echo
echo "Summary: OK $N_OK, MISSING $N_MISSING, DIFFERS $N_DIFFERS, ERROR $N_ERROR"
if [ "$N_ERROR" -gt 0 ]; then exit 2; fi
if [ $((N_MISSING + N_DIFFERS)) -gt 0 ]; then exit 1; fi
exit 0
