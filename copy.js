const fs = require('fs');

const buf = fs.readFileSync('busybox');
fs.writeFileSync('app/src/main/jniLibs/arm64-v8a/libbusybox.so', buf);

const buf2 = fs.readFileSync('app/src/main/jniLibs/arm64-v8a/libbusybox.so');
const magic = buf2.slice(0, 4).toString('hex');
const elfClass = buf2[4];
const endian = buf2[5];
const type = buf2.readUInt16LE(16);
const machine = buf2.readUInt16LE(18);

console.log('Magic:', magic === '7f454c46' ? '7F 45 4C 46' : magic);
console.log('Class:', elfClass === 2 ? 'ELF64' : elfClass === 1 ? 'ELF32' : elfClass);
console.log('Data:', endian === 1 ? 'Little Endian' : endian);
console.log('Type:', type === 2 ? 'EXEC' : type === 3 ? 'DYN (PIE)' : type);
console.log('Machine:', machine === 183 ? 'AArch64' : machine === 40 ? 'ARM' : machine);

const crypto = require('crypto');
const hash = crypto.createHash('sha256').update(buf2).digest('hex');
console.log('SHA256:', hash);
