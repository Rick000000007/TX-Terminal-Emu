const fs = require('fs');
const b1 = fs.readFileSync('../app/src/main/assets/bootstrap/busybox/arm64-v8a/busybox');
console.log("arm64: " + b1.slice(0, 24).toString('hex').match(/.{2}/g).join(' '));
const b2 = fs.readFileSync('../app/src/main/assets/bootstrap/busybox/x86_64/busybox');
console.log("x86_64: " + b2.slice(0, 24).toString('hex').match(/.{2}/g).join(' '));
