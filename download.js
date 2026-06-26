const https = require('https');
const fs = require('fs');
const cp = require('child_process');

const url = 'https://busybox.net/downloads/binaries/1.35.0-aarch64-linux-musl/busybox';
const file = fs.createWriteStream('busybox_aarch64');

https.get(url, (response) => {
  if (response.statusCode === 301 || response.statusCode === 302) {
    https.get(response.headers.location, (res2) => {
      res2.pipe(file);
      file.on('finish', () => {
        file.close();
        console.log('Downloaded redirected');
      });
    });
  } else {
    response.pipe(file);
    file.on('finish', () => {
      file.close();
      console.log('Downloaded direct');
    });
  }
}).on('error', (err) => {
  console.error('Error downloading:', err.message);
});
