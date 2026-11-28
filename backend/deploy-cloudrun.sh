#!/usr/bin/env bash
set -euo pipefail

PROJECT_ID="${FIREBASE_PROJECT_ID:-gen-lang-client-0730921923}"
REGION="${CLOUD_RUN_REGION:-europe-west2}"
SERVICE_NAME="${CLOUD_RUN_SERVICE:-royalmoney-api}"

if ! command -v gcloud >/dev/null 2>&1; then
  echo "Error: Google Cloud SDK (gcloud) is not installed on this machine." >&2
  exit 1
fi

echo "Deploying ${SERVICE_NAME} to Google Cloud Run (project: ${PROJECT_ID}, region: ${REGION})..."
gcloud run deploy "${SERVICE_NAME}" \
  --source . \
  --project "${PROJECT_ID}" \
  --region "${REGION}" \
  --platform managed \
  --port 8080 \
  --min-instances 1 \
  --max-instances 1 \
  --allow-unauthenticated \
  --set-env-vars "NODE_ENV=production,REQUIRE_HTTPS=true,FIREBASE_PROJECT_ID=${PROJECT_ID},FIRESTORE_DATABASE_ID=ai-studio-android-royalmon-2b3e3233-9a35-465e-a5a3-a03366c42bc8,MASTER_PASSWORD_ROTATION_MS=10000"

SERVICE_URL="$(gcloud run services describe "${SERVICE_NAME}" --project "${PROJECT_ID}" --region "${REGION}" --format='value(status.url)')"
echo "Deployed ROYALMONEY Backend API URL: ${SERVICE_URL}"
