// Serve the engine files that the wasm tests install from, so no test downloads from the CDN.
config.files = config.files || [];
config.files.push({
    pattern: 'kotlin/stockfish-test/**',
    included: false,
    served: true,
    watched: false,
    nocache: false
});
config.proxies = config.proxies || {};
config.proxies['/stockfish-test/'] = '/base/kotlin/stockfish-test/';
