const AdmZip = require('adm-zip');
const zip = new AdmZip('BusyBox-AArch64.zip');
zip.getEntries().forEach(entry => console.log(entry.entryName));
