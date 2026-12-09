#!/bin/bash
# Build the web console (:webConsole) against the dev Firebase project (hitchlogmp-dev) and deploy
# it to the console's dev Hosting site gma-gonki-test (target "console-dev", see .firebaserc).
# Needs firebase.dev.webApiKey / firebase.dev.gcmSenderId in local.properties
# (or FIREBASE_WEB_API_KEY / FIREBASE_GCM_SENDER_ID of the dev project in the environment).
# The production bundle is deployed (minified), the same as prod will get.
set -e

DEV_SITE_URL="https://gma-gonki-test.web.app"

echo "🔨 Building web console (Firebase project: hitchlogmp-dev)..."
FIREBASE_ENV=dev ./gradlew :webConsole:jsBrowserDistribution

echo ""
echo "🚀 Deploying to console dev site ($DEV_SITE_URL)..."
firebase deploy --only hosting:console-dev --project dev

echo ""
echo "✅ Console dev deployment complete!"
echo "🌐 Visit: $DEV_SITE_URL"
