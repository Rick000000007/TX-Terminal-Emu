const https = require('https');
const fs = require('fs');
const cp = require('child_process');

const url = 'https://dl-cdn.alpinelinux.org/alpine/v3.18/main/aarch64/busybox-static-1.36.1-r2.apk';
const file = fs.createWriteStream('alpine.apk');

const get = (url) => {
  https.get(url, res => {
    if (res.statusCode === 301 || res.statusCode === 302) {
      get(res.headers.location);
    } else {
      res.pipe(file);
      file.on('finish', () => {
        file.close();
        cp.execSync('npx -y -- node -e "require(\'child_process\').execSync(\'npm i tar\'); require(\'tar\').extract({file:\'alpine.apk\', sync:true});"', {stdio: 'inherit'});
      });
    }
  });
};
get(url);
