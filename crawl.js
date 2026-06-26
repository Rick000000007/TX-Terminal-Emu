const https = require('https');

https.get('https://busybox.net/downloads/binaries/1.31.0-defconfig-multiarch-musl/', (res) => {
  let data = '';
  res.on('data', chunk => data += chunk);
  res.on('end', () => {
    const matches = [...data.matchAll(/href="([^"]+)"/g)];
    const files = matches.map(m => m[1]).filter(d => d.includes('armv8l') || d.includes('aarch64') || d.includes('arm64'));
    console.log(files);
  });
});
