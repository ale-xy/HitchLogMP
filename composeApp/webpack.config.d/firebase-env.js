// Firebase project of this build (FIREBASE_ENV=prod|dev, default prod) and its secrets
// from local.properties / environment: see scripts/web/firebase-env.js (shared with :webConsole).
// Webpack runs from build/js/packages/HitchLogMP-composeApp, the project root is 4 levels up.
require(require('path').resolve(__dirname, '../../../../scripts/web/firebase-env.js'))
    .applyFirebaseEnv(config, require('webpack'));
