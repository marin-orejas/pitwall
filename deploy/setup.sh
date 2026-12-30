#!/usr/bin/env bash
set -euo pipefail
source "$(dirname "$0")/config.sh"

read -rsp "Neon connection string in the Npgsql format: " connection
echo
if [[ "$connection" != Host=*"SSL Mode=VerifyFull"* ]]; then
  echo "The connection string must start with Host= and contain SSL Mode=VerifyFull." >&2
  exit 1
fi

gcloud services enable run.googleapis.com artifactregistry.googleapis.com secretmanager.googleapis.com iam.googleapis.com \
  --project "$project"

gcloud artifacts repositories describe "$repository" --project "$project" --location "$region" >/dev/null 2>&1 ||
  gcloud artifacts repositories create "$repository" --project "$project" --location "$region" --repository-format docker

gcloud iam service-accounts describe "$service_account" --project "$project" >/dev/null 2>&1 ||
  gcloud iam service-accounts create "$service" --project "$project"

gcloud secrets describe "$secret" --project "$project" >/dev/null 2>&1 ||
  gcloud secrets create "$secret" --project "$project" --replication-policy automatic

printf '%s' "$connection" | gcloud secrets versions add "$secret" --project "$project" --data-file=-

gcloud secrets add-iam-policy-binding "$secret" --project "$project" \
  --member "serviceAccount:$service_account" --role roles/secretmanager.secretAccessor
