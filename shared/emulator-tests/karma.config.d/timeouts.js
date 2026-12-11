// Emulator tests (:shared:jsBrowserEmulatorTest): every step is a round trip to the Firestore and
// Auth emulators, and some tests seed and check hundreds of documents (chunked deletes and publishes).
config.set({
    browserNoActivityTimeout: 300000,
    client: Object.assign({}, config.client, {
        mocha: Object.assign({}, (config.client || {}).mocha, { timeout: 120000 }),
    }),
});
