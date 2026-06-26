const crypto = require('crypto');
const fs = require('fs');

const buf = fs.readFileSync('busybox');
const hash = crypto.createHash('sha256').update(buf).digest('hex');
console.log('SHA256:', hash);
