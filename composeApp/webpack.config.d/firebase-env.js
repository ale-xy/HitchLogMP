const webpack = require('webpack');
const fs = require('fs');
const path = require('path');

// Firebase project of this build: "prod" (hitchlogmp, default) or "dev" (hitchlogmp-dev).
// Set FIREBASE_ENV=dev to build against the dev project (deploy-dev.sh does this).
// Public values (projectId, authDomain, storageBucket) are chosen in FirebasePublicConfig.kt;
// here we only pick the matching secrets.
const firebaseEnv = (process.env.FIREBASE_ENV || 'prod').trim();
if (firebaseEnv !== 'prod' && firebaseEnv !== 'dev') {
    throw new Error(`FIREBASE_ENV must be "prod" or "dev", got "${firebaseEnv}"`);
}

// Webpack runs from build/js/packages/HitchLogMP-composeApp
// We need to go up to the project root
const localPropertiesPath = path.resolve(__dirname, '../../../../local.properties');
const firebaseConfig = {};

// First, try to read from local.properties (for local dev).
// prod: firebase.webApiKey, firebase.gcmSenderId
// dev:  firebase.dev.webApiKey, firebase.dev.gcmSenderId
const prefix = firebaseEnv === 'dev' ? 'firebase.dev.' : 'firebase.';
if (fs.existsSync(localPropertiesPath)) {
    const properties = fs.readFileSync(localPropertiesPath, 'utf8');
    properties.split('\n').forEach(line => {
        const trimmed = line.trim();
        if (trimmed && !trimmed.startsWith('#')) {
            const [key, ...valueParts] = trimmed.split('=');
            const value = valueParts.join('=').trim();
            const name = key.trim();
            if (name.startsWith(prefix)) {
                // Convert firebase.webApiKey -> FIREBASE_WEB_API_KEY
                const propName = name.substring(prefix.length);
                if (propName.includes('.')) return; // e.g. firebase.dev.* while building prod
                // Convert camelCase to SNAKE_CASE
                const envKey = 'FIREBASE_' + propName.replace(/([A-Z])/g, '_$1').toUpperCase().replace(/^_/, '');
                firebaseConfig[envKey] = value;
            }
        }
    });
}

// Then, override with actual environment variables if present (for CI/CD)
// This allows GitHub Actions to inject secrets. CI must pass the secrets of the project
// selected by FIREBASE_ENV.
// Web uses FIREBASE_WEB_API_KEY (Browser key), separate from Android's FIREBASE_API_KEY
const secretKeys = ['FIREBASE_WEB_API_KEY', 'FIREBASE_GCM_SENDER_ID'];
secretKeys.forEach(key => {
    if (process.env[key]) {
        firebaseConfig[key] = process.env[key];
    }
});

config.plugins.push(
    new webpack.DefinePlugin({
        'process.env.FIREBASE_ENV': JSON.stringify(firebaseEnv),
        'process.env.FIREBASE_WEB_API_KEY': JSON.stringify(firebaseConfig.FIREBASE_WEB_API_KEY || ''),
        'process.env.FIREBASE_GCM_SENDER_ID': JSON.stringify(firebaseConfig.FIREBASE_GCM_SENDER_ID || '')
    })
);
