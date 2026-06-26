import fs from 'fs';
import path from 'path';
import https from 'https';

const assetsDir = path.join(process.cwd(), 'src', 'main', 'assets', 'bootstrap');
fs.mkdirSync(assetsDir, { recursive: true });

const map = {
    'arm64-v8a': 'busybox_arm64',
    'armeabi-v7a': 'busybox_arm',
    'x86_64': 'busybox_amd64',
    'x86': 'busybox_x86'
};

Object.entries(map).forEach(([abi, remoteName]) => {
    const dest = path.join(assetsDir, `busybox-${abi}`);
    const file = fs.createWriteStream(dest);
    https.get(`https://raw.githubusercontent.com/EXALAB/Busybox-static/main/${remoteName}`, (response) => {
        response.pipe(file);
        file.on('finish', () => {
            file.close();
            console.log(`Downloaded ${abi}`);
        });
    }).on('error', (err) => {
        fs.unlink(dest);
        console.error(`Error downloading ${abi}: ${err.message}`);
    });
});

const curlMap = {
    'arm64-v8a': 'aarch64',
    'armeabi-v7a': 'armv7',
    'x86_64': 'x86_64',
    'x86': 'i386'
};

Object.entries(curlMap).forEach(([abi, arch]) => {
    const dest = path.join(assetsDir, `curl-${abi}`);
    const file = fs.createWriteStream(dest);
    // moparisthebest/static-curl release v8.6.0
    https.get(`https://github.com/moparisthebest/static-curl/releases/download/v8.6.0/curl-${arch}`, (response) => {
        if (response.statusCode === 302) {
            https.get(response.headers.location, (res2) => {
                res2.pipe(file);
                file.on('finish', () => { file.close(); });
            });
        } else {
            response.pipe(file);
            file.on('finish', () => { file.close(); });
        }
    });
});
