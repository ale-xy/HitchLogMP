#!/bin/bash
# Build the web app against the dev Firebase project (hitchlogmp-dev) and deploy it
# to the dev Hosting site of that project (target "dev", see .firebaserc).
# Needs firebase.dev.webApiKey / firebase.dev.gcmSenderId in local.properties
# (or FIREBASE_WEB_API_KEY / FIREBASE_GCM_SENDER_ID of the dev project in the environment).
set -e

DEV_SITE_URL="https://hitchlogmp-dev.web.app"

echo "🔨 Building development version (Firebase project: hitchlogmp-dev)..."
FIREBASE_ENV=dev ./gradlew :composeApp:jsBrowserDevelopmentExecutableDistribution

echo ""
echo "🚀 Deploying to dev site ($DEV_SITE_URL)..."
firebase deploy --only hosting:dev --project dev

echo ""
echo "✅ Dev deployment complete!"
echo "🌐 Visit: $DEV_SITE_URL"
