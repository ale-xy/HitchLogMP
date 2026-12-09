#!/bin/bash
# Build the web app against the prod Firebase project (hitchlogmp) and deploy it
# to the prod Hosting site (target "prod", see .firebaserc).
set -e

echo "🔨 Building production version (Firebase project: hitchlogmp)..."
FIREBASE_ENV=prod ./gradlew :composeApp:jsBrowserDistribution

echo ""
echo "🚀 Deploying to prod site (hitchlog.web.app)..."
firebase deploy --only hosting:prod --project prod

echo ""
echo "✅ Production deployment complete!"
echo "🌐 Visit: https://hitchlog.web.app"
