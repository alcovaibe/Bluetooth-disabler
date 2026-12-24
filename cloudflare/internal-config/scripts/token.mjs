import { createHash, randomBytes } from 'node:crypto';

// Local use only: --new prints a secret for manual entry in the existing APK.
// To preserve an existing token, provide its text on stdin without --new.
let token;
if (process.argv.length === 3 && process.argv[2] === '--new') {
  token = randomBytes(32).toString('base64url');
} else if (process.argv.length === 2) {
  const chunks = [];
  let size = 0;
  for await (const chunk of process.stdin) {
    size += chunk.length;
    if (size > 128) throw new Error('Token input too long.');
    chunks.push(chunk);
  }
  token = Buffer.concat(chunks).toString('utf8').trim();
} else {
  throw new Error('Use no arguments for stdin, or --new to generate a token locally.');
}
if (!/^[A-Za-z0-9_-]{43}$/.test(token)) throw new Error('Expected a 43-character base64url token.');
if (process.argv[2] === '--new') console.log(JSON.stringify({ token }));
console.log(JSON.stringify({ sha256: createHash('sha256').update(token, 'utf8').digest('hex'), enabled: true }, null, 2));
