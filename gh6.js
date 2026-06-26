const fs = require('fs');
const cp = require('child_process');

cp.execSync('npx -y -- node -e "require(\'child_process\').execSync(\'npm i tar adm-zip\');"', {stdio: 'inherit'});
const AdmZip = require('adm-zip');

const zip = new AdmZip('tx_busybox_bundle.tar.gz');
zip.extractEntryTo('arm64/bin/busybox', '.', false, true);
