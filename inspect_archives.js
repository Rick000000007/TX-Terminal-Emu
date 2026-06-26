const fs = require('fs');
const cp = require('child_process');

console.log(fs.readdirSync('.'));
if (fs.existsSync('tx_busybox_bundle.tar.gz')) {
  console.log('Found tx_busybox_bundle.tar.gz');
  cp.execSync('npx -y -- tar -tvf tx_busybox_bundle.tar.gz', {stdio: 'inherit'});
}
if (fs.existsSync('BusyBox-AArch64.zip')) {
  console.log('Found BusyBox-AArch64.zip');
  cp.execSync('npx -y -- unzip-bin -l BusyBox-AArch64.zip', {stdio: 'inherit'});
}
