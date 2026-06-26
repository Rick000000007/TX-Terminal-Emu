const https = require('https');
https.get('https://api.github.com/repos/osm0sis/Busybox-NDK/releases/latest', { headers: { 'User-Agent': 'node' } }, res => {
  let data = '';
  res.on('data', chunk => data += chunk);
  res.on('end', () => {
    const json = JSON.parse(data);
    if(json.assets) {
       console.log(json.assets.map(a => a.browser_download_url));
    } else {
       console.log("No assets:", json.message);
    }
  });
});
