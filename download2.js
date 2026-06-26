const https = require('https');
const fs = require('fs');
const cp = require('child_process');

const url = 'https://busybox.net/downloads/binaries/1.31.0-defconfig-multiarch-musl/busybox-armv8l';
const file = fs.createWriteStream('busybox_armv8l');

https.get(url, (response) => {
    response.pipe(file);
    file.on('finish', () => {
      file.close();
      console.log('Downloaded');
      
      const buf = fs.readFileSync('busybox_armv8l');
      const magic = buf.slice(0, 4).toString('hex');
      const elfClass = buf[4];
      const endian = buf[5];
      const type = buf.readUInt16LE(16);
      const machine = buf.readUInt16LE(18);

      console.log('Magic:', magic === '7f454c46' ? '7F 45 4C 46' : magic);
      console.log('Class:', elfClass === 2 ? 'ELF64' : elfClass === 1 ? 'ELF32' : elfClass);
      console.log('Data:', endian === 1 ? 'Little Endian' : endian);
      console.log('Type:', type === 2 ? 'EXEC' : type === 3 ? 'DYN (PIE)' : type);
      console.log('Machine:', machine === 183 ? 'AArch64' : machine === 40 ? 'ARM' : machine);
    });
}).on('error', (err) => {
  console.error('Error downloading:', err.message);
});
