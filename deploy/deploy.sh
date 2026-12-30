#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
source deploy/config.sh

: "${CLOCK_OWNER_UID:?Set CLOCK_OWNER_UID to the Firebase UID of the user who may move the demo clock}"
: "${MIN_INSTANCES:?Set MIN_INSTANCES to 1 while the demo is in use (the demo clock resets when the instance stops) or to 0 otherwise}"
image="$registry_host/$project/$repository/$service:$(git rev-parse --short HEAD)"

gcloud auth configure-docker "$registry_host" --quiet
git archive HEAD:backend | docker build --file Containerfile --tag "$image" -
docker push "$image"

gcloud run deploy "$service" --project "$project" --region "$region" \
  --image "$image" \
  --service-account "$service_account" \
  --set-env-vars "ASPNETCORE_ENVIRONMENT=Demo,Demo__ClockOwnerUid=$CLOCK_OWNER_UID" \
  --set-secrets "ConnectionStrings__PitWall=$secret:latest" \
  --cpu 1 --memory 512Mi --no-cpu-throttling \
  --min "$MIN_INSTANCES" --max 1 \
  --no-invoker-iam-check
