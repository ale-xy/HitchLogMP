#!/usr/bin/env bash
# Administrator only. This role can change IAM on every dev Cloud Run service.
set -euo pipefail
source "$(dirname "$0")/env/dev.conf"
[[ "$PROJECT_ID" == hitchlogmp-dev && "$CI_SA" == github-deploy ]] || exit 1
role=cloudRunPolicyDeploy
name="projects/$PROJECT_ID/roles/$role"
member="serviceAccount:$CI_SA@$PROJECT_ID.iam.gserviceaccount.com"
permissions=run.services.getIamPolicy,run.services.setIamPolicy

case "$*" in
  '--env dev --apply')
    action=create
    if gcloud iam roles describe "$role" --project="$PROJECT_ID" >/dev/null 2>&1; then
      action=update
    fi
    gcloud iam roles "$action" "$role" --project="$PROJECT_ID" --stage=GA \
      --title="Deploy dev Cloud Run service policies" --permissions="$permissions" --format=none
    gcloud projects add-iam-policy-binding "$PROJECT_ID" --member="$member" \
      --role="$name" --condition=None --format=none
    ;;
  '--env dev') ;;
  *) echo "Usage: $0 --env dev [--apply]" >&2; exit 2 ;;
esac

gcloud iam roles describe "$role" --project="$PROJECT_ID" --format=json |
  jq -e --arg permissions "$permissions" \
    '(.includedPermissions | sort) == ($permissions | split(",") | sort) and .stage == "GA" and (.deleted != true)' >/dev/null
gcloud projects get-iam-policy "$PROJECT_ID" --format=json |
  jq -e --arg name "$name" --arg member "$member" \
    'any(.bindings[]; .role == $name and .condition == null and (.members | index($member) != null))' >/dev/null
echo "Verified $name for $member"
