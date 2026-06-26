const https = require('https');
const fs = require('fs');
const path = require('path');
const AdmZip = require('adm-zip');

const REPO_ZIP_URL = 'https://github.com/Rick000000007/tx-pkg/archive/refs/heads/main.zip';
const TEMP_ZIP = 'tx-pkg-main.zip';
const EXTRACT_DIR = 'tx-pkg-extracted';

function downloadFile(url, dest) {
    return new Promise((resolve, reject) => {
        const file = fs.createWriteStream(dest);
        const request = (targetUrl) => {
            https.get(targetUrl, (response) => {
                if (response.statusCode === 301 || response.statusCode === 302) {
                    request(response.headers.location);
                    return;
                }
                if (response.statusCode !== 200) {
                    reject(new Error(`Failed to download: ${response.statusCode}`));
                    return;
                }
                response.pipe(file);
                file.on('finish', () => {
                    file.close((err) => {
                        if (err) reject(err);
                        else resolve();
                    });
                });
            }).on('error', (err) => {
                fs.unlink(dest, () => {});
                reject(err);
            });
        };
        request(url);
    });
}

async function main() {
    try {
        console.log(`Downloading ${REPO_ZIP_URL}...`);
        await downloadFile(REPO_ZIP_URL, TEMP_ZIP);
        console.log(`Downloaded. Extracting...`);
        const zip = new AdmZip(TEMP_ZIP);
        zip.extractAllTo(EXTRACT_DIR, true);
        console.log(`Extracted successfully!`);
        
        // List extracted files
        function listFiles(dir) {
            const entries = fs.readdirSync(dir, { withFileTypes: true });
            for (const entry of entries) {
                const fullPath = path.join(dir, entry.name);
                if (entry.isDirectory()) {
                    console.log(`DIR: ${fullPath}`);
                    listFiles(fullPath);
                } else {
                    console.log(`FILE: ${fullPath} (${fs.statSync(fullPath).size} bytes)`);
                }
            }
        }
        listFiles(EXTRACT_DIR);
        
    } catch (e) {
        console.error('Error:', e);
    }
}

main();
