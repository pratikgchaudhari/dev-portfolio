const {readFileSync} = require('node:fs');
const {join} = require('node:path');

const api = readFileSync(join(__dirname, '../../main/resources/static/api.js'), 'utf8');

// Pages load api.js before the other scripts; tests run it first in the same context.
exports.withApi = source => `${api}\n${source}`;
