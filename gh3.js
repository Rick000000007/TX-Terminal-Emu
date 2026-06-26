const https = require('https');
const fs = require('fs');
const cp = require('child_process');

const url = 'https://github.com/meefik/busybox/releases/download/1.34.1/busybox-v1_34_1.zip';
const file = fs.createWriteStream('busybox2.zip');

const get = (url) => {
  https.get(url, res => {
    if (res.statusCode === 301 || res.statusCode === 302) {
      get(res.headers.location);
    } else {
      res.pipe(file);
      file.on('finish', () => {
        file.close();
        cp.execSync('npx -y -- node -e "require(\'child_process\').execSync(\'npm i adm-zip\'); const AdmZip = require(\'adm-zip\'); new AdmZip(\'busybox2.zip\').getEntries().forEach(e => console.log(e.entryName));"', {stdio: 'inherit'});
      });
    }
  });
};
get(url);
