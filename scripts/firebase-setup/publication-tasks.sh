#!/usr/bin/env bash
# One-time project provisioning by an administrator. Never run from deploy CI.
set -euo pipefail
if [[ $# != 3 || "$1" != --env || ! "$2" =~ ^(dev|prod)$ || "$3" != --apply ]]; then
  echo 'Usage: publication-tasks.sh --env dev|prod --apply' >&2
  exit 2
fi
source "$(dirname "$0")/env/$2.conf"
account="publish-chronicles@$PROJECT_ID.iam.gserviceaccount.com"
gcloud iam service-accounts describe "$account" --project="$PROJECT_ID" --format='value(email)'
gcloud services enable cloudtasks.googleapis.com eventarc.googleapis.com --project="$PROJECT_ID"

# Cloud Tasks attaches the publisher's own OIDC identity. Firebase CLI binds the
# invoker and enqueuer on the function and its queue when deploying the trigger.
gcloud iam service-accounts add-iam-policy-binding "$account" --project="$PROJECT_ID" \
  --member="serviceAccount:$account" --role=roles/iam.serviceAccountUser --format=none
queue=(publishRaceChroniclesTask --project="$PROJECT_ID" --location="$FUNCTIONS_REGION")
if ! gcloud tasks queues describe "${queue[@]}" --format='value(name)' >/dev/null; then
  gcloud tasks queues create "${queue[@]}"
fi
gcloud tasks queues add-iam-policy-binding "${queue[@]}" \
  --member="serviceAccount:$account" --role=roles/cloudtasks.taskDeleter --format=none

# The Functions v2 Firestore triggers use the default compute identity for Eventarc delivery.
number=$(gcloud projects describe "$PROJECT_ID" --format='value(projectNumber)')
compute="serviceAccount:$number-compute@developer.gserviceaccount.com"
gcloud projects add-iam-policy-binding "$PROJECT_ID" --member="$compute" \
  --role=roles/eventarc.eventReceiver --condition=None --format=none
for service in scheduleracechronicles scheduleparticipantchronicles; do
  gcloud projects add-iam-policy-binding "$PROJECT_ID" --member="$compute" --role=roles/run.invoker \
    --condition="expression=resource.name == 'projects/$PROJECT_ID/locations/$FUNCTIONS_REGION/services/$service',title=invoke-$service" --format=none
done

# Production functions are deployed manually. Only dev uses the CI identity.
if [[ "$2" == dev ]]; then
  role=publicationQueueDeploy
  permissions=cloudtasks.queues.get,cloudtasks.queues.update,cloudtasks.queues.getIamPolicy,cloudtasks.queues.setIamPolicy
  action=create
  if gcloud iam roles describe "$role" --project="$PROJECT_ID" >/dev/null 2>&1; then action=update; fi
  gcloud iam roles "$action" "$role" --project="$PROJECT_ID" --title="Deploy publication queue" \
    --permissions="$permissions" --stage=GA --format=none
  gcloud tasks queues add-iam-policy-binding "${queue[@]}" \
    --member="serviceAccount:$CI_SA@$PROJECT_ID.iam.gserviceaccount.com" \
    --role="projects/$PROJECT_ID/roles/$role" --format=none
fi
