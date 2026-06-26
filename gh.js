const https = require('https');
https.get('https://api.github.com/search/repositories?q=busybox+android', { headers: { 'User-Agent': 'node' } }, res => {
  let data = '';
  res.on('data', chunk => data += chunk);
  res.on('end', () => {
    const repos = JSON.parse(data).items.slice(0, 5).map(r => r.full_name);
    console.log(repos);
  });
});
