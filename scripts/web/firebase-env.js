// Firebase build configuration shared by the web bundles (composeApp, webConsole).
// Each module's webpack.config.d/firebase-env.js calls applyFirebaseEnv(config, require('webpack')):
// webpack is resolved from the build's node_modules (build/js/node_modules), not from here.
//
// Firebase project of a build: "prod" (hitchlogmp, default) or "dev" (hitchlogmp-dev).
// Set FIREBASE_ENV=dev to build against the dev project.
// Public values (projectId, authDomain, storageBucket) are chosen in FirebasePublicConfig.kt
// (module :shared); here we only pick the matching secrets.
const fs = require('fs');
const path = require('path');

const rootDir = path.resolve(__dirname, '../..');

function readFirebaseEnv() {
    const firebaseEnv = (process.env.FIREBASE_ENV || 'prod').trim();
    if (firebaseEnv !== 'prod' && firebaseEnv !== 'dev') {
        throw new Error(`FIREBASE_ENV must be "prod" or "dev", got "${firebaseEnv}"`);
    }
    return firebaseEnv;
}

// Secrets of the chosen project.
// local.properties (local dev): prod - firebase.webApiKey, firebase.gcmSenderId;
//                               dev  - firebase.dev.webApiKey, firebase.dev.gcmSenderId.
// Environment variables FIREBASE_WEB_API_KEY / FIREBASE_GCM_SENDER_ID (CI) override them;
// CI must pass the secrets of the project selected by FIREBASE_ENV.
// Web uses FIREBASE_WEB_API_KEY (Browser key), separate from Android's FIREBASE_API_KEY.
function readFirebaseSecrets(firebaseEnv) {
    const localPropertiesPath = path.join(rootDir, 'local.properties');
    const firebaseConfig = {};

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
                    // firebase.webApiKey -> FIREBASE_WEB_API_KEY
                    const propName = name.substring(prefix.length);
                    if (propName.includes('.')) return; // e.g. firebase.dev.* while building prod
                    const envKey = 'FIREBASE_' + propName.replace(/([A-Z])/g, '_$1').toUpperCase().replace(/^_/, '');
                    firebaseConfig[envKey] = value;
                }
            }
        });
    }

    ['FIREBASE_WEB_API_KEY', 'FIREBASE_GCM_SENDER_ID'].forEach(key => {
        if (process.env[key]) {
            firebaseConfig[key] = process.env[key];
        }
    });
    return firebaseConfig;
}

// Injects process.env.FIREBASE_ENV / FIREBASE_WEB_API_KEY / FIREBASE_GCM_SENDER_ID into the bundle.
function applyFirebaseEnv(config, webpack) {
    const firebaseEnv = readFirebaseEnv();
    const secrets = readFirebaseSecrets(firebaseEnv);
    config.plugins.push(
        new webpack.DefinePlugin({
            'process.env.FIREBASE_ENV': JSON.stringify(firebaseEnv),
            'process.env.FIREBASE_WEB_API_KEY': JSON.stringify(secrets.FIREBASE_WEB_API_KEY || ''),
            'process.env.FIREBASE_GCM_SENDER_ID': JSON.stringify(secrets.FIREBASE_GCM_SENDER_ID || '')
        })
    );
}

module.exports = { applyFirebaseEnv };
