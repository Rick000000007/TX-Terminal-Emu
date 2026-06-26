const fs = require('fs');
const path = require('path');

const srcDir = 'tx-pkg-extracted/tx-pkg-main/src';
const destDir = 'app/src/main/cpp/tx-pkg';

function copyFolderRecursiveSync(source, target) {
    if (!fs.existsSync(target)) {
        fs.mkdirSync(target, { recursive: true });
    }

    const files = fs.readdirSync(source);
    files.forEach((file) => {
        const curSource = path.join(source, file);
        const curTarget = path.join(target, file);

        if (fs.lstatSync(curSource).isDirectory()) {
            copyFolderRecursiveSync(curSource, curTarget);
        } else {
            fs.copyFileSync(curSource, curTarget);
            console.log(`Copied: ${curSource} -> ${curTarget}`);
        }
    });
}

try {
    console.log(`Copying tx-pkg sources from ${srcDir} to ${destDir}...`);
    copyFolderRecursiveSync(srcDir, destDir);
    console.log(`Successfully copied all source files!`);
} catch (e) {
    console.error(`Error copying files:`, e);
}
